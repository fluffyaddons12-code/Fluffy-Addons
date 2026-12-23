package com.fluffyaddons.features.musicdisplay;

import com.fluffyaddons.core.FeatureConfig;
import com.fluffyaddons.core.JsonConfig;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Auto sync by ear (Windows). A helper listens to the PC's sound output and reports how loud the voice range is, every
 * 20 ms. {@link SyncMatcher} compares that with the lyrics' timing over everything heard of the song so far, and once
 * one shift clearly fits best the lyrics move there. When there are several timed copies of a song, or its speed might
 * differ, each way to line them up gets its own matcher and the one that fits what's heard is shown. What was found is
 * remembered, so the next time the song plays it starts out right.
 */
final class AudioSync {
   private static final Logger LOG = LoggerFactory.getLogger("FluffyAddons/AudioSync");
   /** Before anything was ever measured: only a touch ahead, since words that light up early look worse than late ones. */
   private static final long DEFAULT_LEAD = 100L;
   private static final int MAX_SAVED = 300;

   private static Process process;
   private static long nextStart;
   private static int failures;

   /** A fit from here on is as good as certain; weaker ones are not relied on the next time. */
   private static final double STRONG = 0.2;

   /** What was found for a song: which way of lining it up ({@link SyncMatcher.Option#sig}), the shift in ms, how well it fit, in which player, and after how many seconds. */
   private record Found(String sig, long lag, double fit, String app, int after) {
   }

   private static final class Saved {
      LinkedHashMap<String, Found> songs = new LinkedHashMap<>();
   }

   private static Saved saved;
   private static final SyncMatcher.Ear ear = new SyncMatcher.Ear();
   /** The song's options the matchers below were made for. */
   private static List<SyncMatcher.Option> options = List.of();
   private static SyncMatcher[] matchers = new SyncMatcher[0];
   private static int agreeing;
   private static double lastLag;
   private static boolean locked;
   private static double usual = Double.NaN;
   private static int heardSteps;
   /** Whether the log already says that nothing matched this song. */
   private static boolean noted;
   /** Wall time the song would have started at, going by the player; a jump means a seek or a pause. */
   private static long origin;
   private static long steadySince;
   private static long lastStep;

   private static volatile double target = DEFAULT_LEAD;
   private static double shown = DEFAULT_LEAD;
   private static long shownAt;
   /** Set when the lyrics' copy or speed changes: the shift then applies at once instead of easing. */
   private static volatile boolean snap = true;

   private AudioSync() {
   }

   /** Called every tick: runs the helper only while Auto sync has synced lyrics to follow. */
   static synchronized void tick(boolean wanted, NowPlaying.Track t) {
      if (!NowPlaying.WINDOWS) {
         return;
      }
      if (!wanted || t == null) {
         stop();
         return;
      }
      if ((process == null || !process.isAlive()) && System.currentTimeMillis() >= nextStart) {
         start();
      }
   }

   /** The offset (ms) to add on top of the player's position, eased toward the measured one. */
   static long offset() {
      long now = System.nanoTime();
      double dt = shownAt == 0L ? 0.0 : Math.min(0.25, (now - shownAt) / 1.0E9);
      shownAt = now;
      double err = target - shown;
      if (snap || Math.abs(err) > 1500.0) {
         snap = false;
         shown = target;
      } else if (Math.abs(err) > 10.0) {
         // Big gaps close fast, then the steps shrink as it gets close, so it settles without overshooting.
         double speed = Math.abs(err) > 400.0 ? 2.0 : 0.6;
         shown += err * Math.min(1.0, dt * speed);
      }
      return Math.round(shown);
   }

   static synchronized void stop() {
      if (process != null) {
         process.descendants().forEach(ProcessHandle::destroy);
         process.destroy();
         process = null;
      }
   }

   private static void start() {
      nextStart = System.currentTimeMillis() + Math.min(120000L, 10000L * (1L + failures));
      try {
         Path dir = FeatureConfig.dir().resolve("musicdisplay");
         Files.createDirectories(dir);
         Path script = dir.resolve("audiolevel.ps1");
         try (InputStream in = AudioSync.class.getResourceAsStream("/assets/fluffyaddons/musicdisplay/audiolevel.ps1")) {
            if (in == null) {
               return;
            }
            Files.write(script, in.readAllBytes());
         }
         ProcessBuilder pb = new ProcessBuilder(
            "powershell.exe", "-NoLogo", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
            "-File", script.toString(), "-ParentPid", Long.toString(ProcessHandle.current().pid())
         );
         pb.redirectError(dir.resolve("audio.log").toFile());
         pb.redirectInput(ProcessBuilder.Redirect.PIPE);
         Process p = pb.start();
         process = p;
         Thread th = new Thread(() -> read(p), "Fluffy Audio Sync");
         th.setDaemon(true);
         th.start();
      } catch (Exception e) {
         failures++;
         LOG.warn("Audio sync helper failed to start", e);
      }
   }

   private static void read(Process p) {
      try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
         String line;
         while ((line = r.readLine()) != null) {
            line = line.trim();
            if (!line.startsWith("{")) {
               continue;
            }
            failures = 0;
            try {
               JsonObject o = JsonParser.parseString(line).getAsJsonObject();
               JsonArray v = o.getAsJsonArray("v");
               int[] levels = new int[v.size()];
               for (int i = 0; i < levels.length; i++) {
                  levels[i] = v.get(i).getAsInt();
               }
               hear(o.get("t").getAsLong(), levels, NowPlaying.track(), System.currentTimeMillis());
            } catch (Exception ex) {
               LOG.debug("Bad audio line", ex);
            }
         }
      } catch (Exception ignored) {
      }
      synchronized (AudioSync.class) {
         if (process == p) {
            process = null;
            failures++;
         }
      }
   }

   /** Takes in half a second of sound; runs on the helper's reader thread. */
   private static void hear(long t0, int[] levels, NowPlaying.Track t, long now) {
      List<SyncMatcher.Option> opts = Lyrics.options();
      if (t == null || !t.playing() || Lyrics.state() != Lyrics.State.SYNCED || opts.isEmpty()) {
         origin = 0L;
         return;
      }
      if (opts != options) {
         options = opts;
         matchers = opts.stream().map(SyncMatcher::new).toArray(SyncMatcher[]::new);
         usual = usual(t.app(), songKey(t));
         for (SyncMatcher m : matchers) {
            m.usual = usual;
         }
         heardSteps = 0;
         noted = false;
         agreeing = 0;
         locked = false;
      }
      long from = now - t.position();
      if (Math.abs(from - origin) > 400L) {
         steadySince = now;
      }
      origin = from;
      int per = SyncMatcher.BANDS * 2;
      if (Math.abs(t0 - lastStep) > 45L) {
         ear.reset();
      }
      int n = levels.length / per;
      lastStep = t0 + (long)n * SyncMatcher.BIN;
      for (int i = 0; i < n; i++) {
         long at = t0 + (i - 2L) * SyncMatcher.BIN;
         if (ear.step(levels, i * per) && at >= steadySince) {
            for (SyncMatcher m : matchers) {
               m.add(at - from, ear.on, ear.level);
            }
            heardSteps++;
         }
      }
      decide(t);
   }

   private static void decide(NowPlaying.Track t) {
      int cur = opt(Lyrics.shown());
      SyncMatcher.Result best = matchers[cur].best();
      int pick = cur;
      for (int i = 0; i < matchers.length; i++) {
         SyncMatcher.Result r = i == cur ? null : matchers[i].best();
         // Another copy or speed only takes over when it clearly fits better than the one on screen.
         if (r != null && r.sure() && (best == null || !best.sure() || r.score() > best.score() * (pick == cur ? 1.2 : 1.0))) {
            pick = i;
            best = r;
         }
      }
      if (best == null || !best.sure()) {
         agreeing = 0;
         if (!locked && !noted && best != null && heardSteps >= 60000 / SyncMatcher.BIN) {
            noted = true;
            LOG.info("Auto sync: no clear match for \"{}\" after a minute, staying at {} ms (best guess {} ms, fit {} of {} needed, {}, {})", t.title(),
               Math.round(target), Math.round(best.lag()), String.format("%.2f", best.score()), String.format("%.2f", best.need()), kind(options.get(cur)), NowPlaying.report());
         }
         return;
      }
      agreeing = Math.abs(best.lag() - lastLag) <= 80.0 ? agreeing + 1 : 0;
      lastLag = best.lag();
      if (agreeing < 4) {
         return;
      }
      target = best.lag();
      if (pick != cur) {
         snap = true;
         Lyrics.show(options, options.get(pick));
      }
      if (!locked || pick != cur) {
         locked = true;
         LOG.info("Auto sync: matched \"{}\" at {} ms (speed {}, fit {}, after {} s, usually {} ms, {}, {})", t.title(), Math.round(best.lag()),
            String.format("%.3f", options.get(pick).rate()), String.format("%.2f", best.score()), heardSteps * SyncMatcher.BIN / 1000,
            Math.round(usual), kind(options.get(pick)), NowPlaying.report());
      }
      remember(songKey(t), new Found(options.get(pick).sig(), Math.round(best.lag()), best.score(), t.app(), (int)matchers[pick].seconds()));
   }

   private static String kind(SyncMatcher.Option o) {
      return o.lines().stream().anyMatch(l -> l.wordEnd() != null) ? "word times" : "line times";
   }

   private static int opt(SyncMatcher.Option o) {
      return Math.max(0, options.indexOf(o));
   }

   private static String songKey(NowPlaying.Track t) {
      return t.title() + "|" + t.artist() + "|" + Math.round(t.duration() / 1000.0);
   }

   private static Saved saved() {
      if (saved == null) {
         saved = JsonConfig.load("musicdisplay-sync", Saved.class, Saved::new);
         if (saved.songs == null) {
            saved.songs = new LinkedHashMap<>();
         }
      }
      return saved;
   }

   /** Picks what to start a new song with: what was found last time, or else the first option. */
   static synchronized SyncMatcher.Option begin(NowPlaying.Track t, List<SyncMatcher.Option> opts) {
      snap = true;
      Found f = saved().songs.get(songKey(t));
      double u = usual(t.app(), songKey(t));
      if (f != null && t.app().equals(f.app()) && trusted(f, u)) {
         for (SyncMatcher.Option o : opts) {
            if (o.sig().equals(f.sig())) {
               target = f.lag();
               return o;
            }
         }
      }
      target = Double.isNaN(u) ? DEFAULT_LEAD : u;
      return opts.get(0);
   }

   /** Whether a remembered shift is good enough to start with. One far from the player's usual one must have been heard for long. */
   private static boolean trusted(Found f, double usual) {
      boolean longHeard = f.after() >= SyncMatcher.FAR_SECONDS;
      boolean near = Double.isNaN(usual) || Math.abs(f.lag() - usual) <= SyncMatcher.NEAR;
      return near ? f.fit() >= (longHeard ? 0.13 : STRONG) : longHeard && f.fit() >= STRONG;
   }

   /**
    * How far this player's reports usually are off: where the most songs agree. Not the middle of all songs, because
    * single lyric copies can be off by themselves. NaN until a few songs agree.
    */
   private static synchronized double usual(String app, String notThis) {
      double bestVotes = 0.0;
      double best = Double.NaN;
      for (Map.Entry<String, Found> a : saved().songs.entrySet()) {
         double votes = 0.0;
         double sum = 0.0;
         for (Map.Entry<String, Found> b : saved().songs.entrySet()) {
            Found f = b.getValue();
            // Songs from before the player was noted count for any player, but less.
            if (b.getKey().equals(notThis) || f.app() != null && !f.app().equals(app) || Math.abs(f.lag() - a.getValue().lag()) > 350L) {
               continue;
            }
            double w = f.app() == null ? 0.1 : f.fit() >= STRONG ? 2.0 : 1.0;
            votes += w;
            sum += w * f.lag();
         }
         if (votes > bestVotes) {
            bestVotes = votes;
            best = sum / votes;
         }
      }
      return bestVotes >= 2.0 ? best : Double.NaN;
   }

   private static synchronized void remember(String key, Found f) {
      LinkedHashMap<String, Found> songs = saved().songs;
      Found old = songs.get(key);
      if (old != null && old.sig().equals(f.sig()) && Math.abs(old.lag() - f.lag()) < 40L && f.app().equals(old.app()) && f.fit() < old.fit() + 0.03
         && (old.after() >= SyncMatcher.FAR_SECONDS || f.after() < SyncMatcher.FAR_SECONDS)) {
         return;
      }
      songs.remove(key);
      songs.put(key, f);
      while (songs.size() > MAX_SAVED) {
         songs.remove(songs.keySet().iterator().next());
      }
      JsonConfig.save("musicdisplay-sync", saved);
   }
}

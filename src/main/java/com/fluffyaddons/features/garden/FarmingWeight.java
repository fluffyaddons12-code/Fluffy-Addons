package com.fluffyaddons.features.garden;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Http;
import com.fluffyaddons.features.diana.PanelHud;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Farming Weight: your weight from the Elite farming leaderboards, counted on live while you farm. */
public final class FarmingWeight extends Feature {
   public static final FarmingWeight INSTANCE = new FarmingWeight();
   private static final String ID = "farmingweight";
   private static final int ACCENT = 0xFF7BD88F;
   private static final long AGAIN_MS = 10L * 60_000L;
   private static final long RETRY_MS = 2L * 60_000L;

   private static volatile double weight = -1.0;
   private static volatile String error = "";
   private static volatile boolean busy;
   private static volatile long nextAt;
   /** Weight farmed since the last answer. */
   private static double extra;
   private static Crop crop;
   private static long last;

   private FarmingWeight() {
      super(ID, "Farming Weight", "Garden: your farming weight, live while you farm. Asks eliteskyblock.com for it, which sends that site your player id", Category.FARMING, false);
   }

   @Override
   public String icon() {
      return "⚖";
   }

   @Override
   public int iconColor() {
      return ACCENT;
   }

   @Override
   public void init() {
      Garden.use(this);
      Garden.everySecond(() -> {
         if (!this.isEnabled()) return;
         long now = System.currentTimeMillis();
         Crop c = Garden.crop;
         Long have = c == null ? null : Garden.data().crops.get(c);
         if (have != null && c == crop && have > last && have - last < 20_000L) extra += (have - last) / c.weight;
         crop = c;
         last = have == null ? 0L : have;
         if (!busy && now >= nextAt) load();
      });
      PanelHud.register(this, "Farming Weight", ID, 4, 30, ACCENT, () -> Garden.here && (Garden.crop != null || !Opts.b(ID, "tool", true)), preview -> {
         PanelHud.Panel p = new PanelHud.Panel("");
         if (weight < 0.0 && !preview) return p.note("Farming weight: " + (error.isEmpty() ? "loading..." : error), error.isEmpty() ? PanelHud.LABEL : PanelHud.WARN);
         p.row("Farming weight", String.format(Locale.ROOT, "%,.2f", preview ? 1234.56 : weight + extra));
         Crop c = Garden.crop;
         if (c != null && Garden.speed(c) > 0.0 && Opts.b(ID, "hour", true)) p.row("Per hour", String.format(Locale.ROOT, "%.2f", Garden.speed(c) * 3600.0 / c.weight));
         return p;
      });
   }

   private static void load() {
      Minecraft mc = Minecraft.getInstance();
      UUID id = mc.getUser().getProfileId();
      if (id == null) return;
      busy = true;
      double counted = extra;
      CompletableFuture.supplyAsync(() -> {
         try {
            HttpResponse<String> r = Http.CLIENT.send(HttpRequest.newBuilder(URI.create("https://api.eliteskyblock.com/weight/" + id.toString().replace("-", "")))
               .timeout(Duration.ofSeconds(20)).header("User-Agent", "Minecraft Mod").GET().build(), HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() == 404) return -2.0;
            return r.statusCode() == 200 ? read(r.body()) : -1.0;
         } catch (Exception e) {
            return -1.0;
         }
      }).thenAccept(w -> mc.execute(() -> {
         busy = false;
         nextAt = System.currentTimeMillis() + (w >= 0.0 ? AGAIN_MS : RETRY_MS);
         if (w >= 0.0) {
            // The site can be behind; your live number never goes back within a session.
            double shown = weight < 0.0 ? -1.0 : weight + extra;
            weight = Math.max(w, shown);
            extra = weight == shown ? 0.0 : extra - counted;
            error = "";
         } else if (weight < 0.0) {
            error = w == -2.0 ? "Not found on eliteskyblock.com" : "eliteskyblock.com can't be reached";
         }
      }));
   }

   private static double read(String json) {
      JsonObject o = JsonParser.parseString(json).getAsJsonObject();
      String selected = o.has("selectedProfileId") && !o.get("selectedProfileId").isJsonNull() ? o.get("selectedProfileId").getAsString() : "";
      double best = -2.0;
      for (JsonElement e : o.getAsJsonArray("profiles")) {
         JsonObject p = e.getAsJsonObject();
         double w = p.get("totalWeight").getAsDouble();
         if (p.get("profileId").getAsString().equals(selected)) return w;
         best = Math.max(best, w);
      }
      return best;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.toggle("tool", "Only while holding a farming tool", true)
            .toggle("hour", "Weight per hour", true)
            .button("Ask for it again", "Refresh", () -> nextAt = 0L)
            .header("HUD");
         PanelHud.options(s, ID, 0);
      });
   }
}

package com.fluffyaddons.features.mogslayers;

import com.fluffyaddons.core.Api;
import com.fluffyaddons.core.License;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.Http;
import com.fluffyaddons.core.util.Skyblock;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;

/**
 * Your aura and everyone else's. Aura is saved per account, and shared through the Fluffy server so other Fluffy-Addons
 * users see it above your name. Both directions are one small request every two minutes, only while on SkyBlock. With the
 * Aura setting off nothing is earned, lost or shown, and the only request left takes your aura off the server, once.
 */
public final class Aura {
   private static final String ID = "mogslayers";
   private static final long SYNC_MS = 120_000L;
   private static final long MAX = 1_000_000_000L;
   /** Ranks and the aura each one starts at. Only shown, never saved, so they can change freely. */
   static final String[] TITLES = {"NPC", "Bot", "Normie", "Side Character", "Sigma", "Aura Farmer", "Chad", "Main Character", "Gigachad", "Terachad",
      "Mogger", "Mog Lord", "Mog King", "Moggod", "Mogfather", "Final Boss", "Mog Titan", "Universal Mogger", "Aura Incarnate", "Infinite Aura"};
   static final long[] FROM = {0, 100, 500, 1_000, 2_500, 5_000, 10_000, 25_000, 50_000, 100_000,
      150_000, 250_000, 500_000, 1_000_000, 2_500_000, 5_000_000, 10_000_000, 25_000_000, 50_000_000, 100_000_000};
   static final int[] COLORS = {0xAAAAAA, 0xD0D0D0, 0x55FF55, 0x3FD98B, 0x55AAFF, 0x4FE3F0, 0xAA66FF, 0xD17BFF, 0xFFAA00, 0xFFC94D,
      0xFF8A4D, 0xFF5555, 0xFF3D7F, 0xFF77FF, 0xE8B04A, 0xFF2B2B, 0x7CFF5A, 0x66E0FF, 0xFFE066, 0xFFFFFF};

   private static volatile Map<UUID, Component> others = Map.of();
   private static long nextSync;
   private static boolean wasOn = true;
   /** An upload is on its way: the next one waits, so they can't arrive in the wrong order. */
   private static volatile boolean sending;
   /** What the server has for this account; -1 = nothing shared, MIN_VALUE = not known yet. */
   private static volatile long sent = Long.MIN_VALUE;
   private static volatile UUID sentFor;
   private static boolean dirty;
   private static long savedAt;
   private static Component ownTag;
   private static long ownTagFor = -1;

   private Aura() {
   }

   static void init() {
      Guard.endTick(mc -> {
         long now = System.currentTimeMillis();
         if (dirty && now - savedAt > 10_000L) save();
         boolean on = on();
         if (on != wasOn) {
            wasOn = on;
            others = Map.of();
            // Soon, but not at once: someone may be clicking the switch back and forth.
            nextSync = now + 3000L;
         }
         if (mc.player == null || now < nextSync || !License.allowed()) return;
         if (!on) {
            nextSync = now + SYNC_MS;
            hide(mc.player.getUUID());
            return;
         }
         if (!Skyblock.inSkyblock()) return;
         nextSync = now + SYNC_MS;
         fetch(mc.player.getUUID());
      });
      net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
         if (dirty) save();
      });
   }

   /** The Aura switch in Mogblock's settings. */
   static boolean on() {
      return Opts.b(ID, "aura", true);
   }

   private static void save() {
      dirty = false;
      savedAt = System.currentTimeMillis();
      Mogslayers.Cfg.get().save();
   }

   private static String me() {
      return Minecraft.getInstance().getUser().getProfileId().toString();
   }

   static long own() {
      return Mogslayers.Cfg.get().aura.getOrDefault(me(), 0L);
   }

   private static void set(long value) {
      Mogslayers.Cfg.get().aura.put(me(), Math.max(0L, Math.min(MAX, value)));
      dirty = true;
   }

   static void add(long amount) {
      set(own() + amount);
   }

   /** Dying: a twentieth of your aura, at least 50 and at most 25,000. Returns what was lost. */
   static long lose() {
      long have = own();
      long lost = Math.min(have, Math.clamp(have / 20, 50L, 25_000L));
      if (lost > 0) set(have - lost);
      return lost;
   }

   static int rank(long aura) {
      int i = FROM.length - 1;
      while (i > 0 && aura < FROM[i]) i--;
      return i;
   }

   static String title(long aura) {
      return TITLES[rank(aura)];
   }

   static int color(long aura) {
      return COLORS[rank(aura)];
   }

   /** How far from this rank to the next, 0-1. */
   static float toNext(long aura) {
      int i = rank(aura);
      return i == FROM.length - 1 ? 1F : (aura - FROM[i]) / (float) (FROM[i + 1] - FROM[i]);
   }

   static String number(long n) {
      return String.format(Locale.ROOT, "%,d", n);
   }

   private static long lastProgress = -1L;
   private static String progressText = "";

   /** "12,340 / 25,000 aura". The meter asks for the same one every frame. */
   static String progress(long aura) {
      if (aura != lastProgress) {
         int i = rank(aura);
         progressText = number(aura) + (i == FROM.length - 1 ? "" : " / " + number(FROM[i + 1])) + " aura";
         lastProgress = aura;
      }
      return progressText;
   }

   private static Component tag(long aura) {
      return Component.literal(title(aura) + " ").withColor(color(aura)).append(Component.literal(number(aura) + " aura").withColor(0xFFFFFF));
   }

   /** The line above a player's name, or null for none. */
   public static Component above(int entityId) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || mc.level == null || !on()) return null;
      if (entityId == mc.player.getId()) {
         if (!Mogslayers.INSTANCE.isEnabled()) return null;
         long aura = own();
         if (aura != ownTagFor) {
            ownTagFor = aura;
            ownTag = tag(aura);
         }
         return ownTag;
      }
      Map<UUID, Component> all = others;
      if (all.isEmpty() || !Opts.b(ID, "othersAura", true) || !License.allowed()) return null;
      Entity e = mc.level.getEntity(entityId);
      return e == null ? null : all.get(e.getUUID());
   }

   private static void fetch(UUID me) {
      boolean mine = Mogslayers.INSTANCE.isEnabled();
      if (!mine && !Opts.b(ID, "othersAura", true)) {
         others = Map.of();
         return;
      }
      HttpRequest req = HttpRequest.newBuilder(Api.uri("/v1/aura")).timeout(Duration.ofSeconds(10)).GET().build();
      Http.CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> {
         // A failed list is simply tried again next time; the last one stays.
         if (err != null || res.statusCode() != 200) return;
         Map<UUID, Component> map = new HashMap<>();
         long known = -1;
         try {
            JsonObject all = JsonParser.parseString(res.body()).getAsJsonObject().getAsJsonObject("aura");
            for (Map.Entry<String, JsonElement> e : all.entrySet()) {
               UUID id = UUID.fromString(e.getKey());
               long v = e.getValue().getAsLong();
               if (id.equals(me)) known = v;
               else map.put(id, tag(v));
            }
         } catch (Exception e) {
            return;
         }
         // Switched off while the list was on its way.
         if (!on()) return;
         others = map;
         long server = known;
         if (mine) Minecraft.getInstance().execute(() -> share(me, server));
      });
   }

   /** Sends your aura when it changed; on a new PC, takes over what the server remembers first. */
   private static void share(UUID me, long server) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || !me.equals(mc.player.getUUID()) || !me.toString().equals(me()) || !License.canSync() || !on() || sending) return;
      // First time on this PC: add what you earned here to what the server remembers from the last one.
      if (Mogslayers.Cfg.get().auraSynced.add(me())) set(own() + Math.max(0L, server));
      if (!me.equals(sentFor)) {
         sentFor = me;
         sent = server;
      }
      long value = Opts.b(ID, "shareAura", true) && (own() > 0 || sent > 0) ? own() : -1;
      if (value == sent) return;
      if (Mogslayers.Cfg.get().auraHidden.remove(me())) dirty = true;
      post(me, value, () -> sent = value);
   }

   /** Aura is switched off: takes yours off the server's list. Once that worked, no requests are left. */
   private static void hide(UUID me) {
      if (sending) {
         nextSync = System.currentTimeMillis() + 3000L;
         return;
      }
      if (!me.toString().equals(me()) || !License.canSync() || Mogslayers.Cfg.get().auraHidden.contains(me())) return;
      post(me, -1, () -> {
         sentFor = me;
         sent = -1;
         Mogslayers.Cfg.get().auraHidden.add(me.toString());
         dirty = true;
      });
   }

   private static void post(UUID me, long value, Runnable done) {
      sending = true;
      JsonObject body = new JsonObject();
      body.addProperty("key", License.key());
      body.addProperty("uuid", me.toString());
      body.addProperty("aura", value);
      HttpRequest req = HttpRequest.newBuilder(Api.uri("/v1/aura")).timeout(Duration.ofSeconds(10))
         .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
      Http.CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> {
         Minecraft.getInstance().execute(() -> {
            sending = false;
            if (err == null && res.statusCode() == 200) done.run();
         });
      });
   }
}

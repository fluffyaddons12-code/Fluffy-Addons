package com.fluffyaddons.features.fairysouls;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Fairy Soul Waypoints: every fairy soul on your island you haven't collected yet. Collected souls
 * (picked up, or "already found") are remembered per Minecraft account and hidden. Locations from the
 * NEU repo constants/fairy_souls.json.
 */
public final class FairySouls extends Feature {
   public static final FairySouls INSTANCE = new FairySouls();
   private static final String ID = "fairysoulwaypoints";

   /** Tab-list island name -> NEU key. */
   private static final Map<String, String> ISLANDS = Map.ofEntries(
      Map.entry("hub", "hub"), Map.entry("spider's den", "combat_1"), Map.entry("crimson isle", "crimson_isle"),
      Map.entry("the end", "combat_3"), Map.entry("the park", "foraging_1"), Map.entry("galatea", "foraging_2"),
      Map.entry("the farming islands", "farming_1"), Map.entry("gold mine", "mining_1"), Map.entry("deep caverns", "mining_2"),
      Map.entry("dwarven mines", "mining_3"), Map.entry("jerry's workshop", "winter"), Map.entry("dungeon hub", "dungeon_hub"),
      Map.entry("backwater bayou", "fishing_1"), Map.entry("lotus atoll", "lotus_atoll"), Map.entry("safari", "safari"));

   public static final class Found {
      public Map<String, Set<String>> accounts = new HashMap<>();
   }

   private final Map<String, List<Vec3>> souls = new HashMap<>();
   private Found found;

   private FairySouls() {
      super(ID, "Fairy Soul Waypoints", "Shows the fairy souls you haven't collected yet on your island; collected ones are remembered", Category.HELPERS, false);
   }

   @Override
   public String icon() {
      return "✿";
   }

   private Found found() {
      if (this.found == null) {
         this.found = JsonConfig.load("fairysouls", Found.class, Found::new);
         if (this.found.accounts == null) this.found.accounts = new HashMap<>();
      }
      return this.found;
   }

   private Set<String> mine() {
      var p = Minecraft.getInstance().player;
      String id = p == null ? "unknown" : p.getUUID().toString();
      return this.found().accounts.computeIfAbsent(id, k -> new HashSet<>());
   }

   /** Each soul's key is built once, not for every soul every frame. */
   private final Map<Vec3, String> keys = new HashMap<>();

   private String key(Vec3 v) {
      return this.keys.computeIfAbsent(v, k -> (int) k.x + "," + (int) k.y + "," + (int) k.z);
   }

   private List<Vec3> here() {
      String island = Skyblock.island().toLowerCase(Locale.ROOT).trim();
      String k = ISLANDS.get(island);
      if (k == null) for (Map.Entry<String, String> e : ISLANDS.entrySet()) if (island.contains(e.getKey())) k = e.getValue();
      if (k == null) k = island.replace(' ', '_');
      return this.souls.getOrDefault(k, List.of());
   }

   private void markNearest() {
      var mc = Minecraft.getInstance();
      if (mc.player == null) return;
      Vec3 me = mc.player.position();
      Vec3 best = null;
      for (Vec3 v : this.here()) if (best == null || v.distanceToSqr(me) < best.distanceToSqr(me)) best = v;
      if (best != null && best.distanceToSqr(me) < 12 * 12 && this.mine().add(key(best))) JsonConfig.save("fairysouls", this.found());
   }

   @Override
   public void init() {
      try (InputStream in = FairySouls.class.getResourceAsStream("/assets/fluffyaddons/fairysouls/fairy_souls.json")) {
         JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
         for (Map.Entry<String, JsonElement> e : o.entrySet()) {
            if (!e.getValue().isJsonArray()) continue;
            List<Vec3> l = new ArrayList<>();
            for (JsonElement s : e.getValue().getAsJsonArray()) {
               String[] p = s.getAsString().split(",");
               l.add(new Vec3(Double.parseDouble(p[0].trim()), Double.parseDouble(p[1].trim()), Double.parseDouble(p[2].trim())));
            }
            this.souls.put(e.getKey(), l);
         }
      } catch (Throwable ignored) {
      }
      ChatBus.listen((msg, overlay) -> {
         if (overlay || !this.isEnabled()) return;
         String t = PlainText.of(msg);
         if (t.startsWith("SOUL! You found a Fairy Soul!") || t.startsWith("You have already found that Fairy Soul!")) this.markNearest();
      });
      Guard.collectSubmits(ctx -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || mc.player == null || !Skyblock.inSkyblock()) return;
         try {
            List<Vec3> list = this.here();
            if (list.isEmpty()) return;
            Set<String> got = this.mine();
            Vec3 me = mc.player.position();
            int color = Palette.argb(Opts.color(ID, "color", 0xFFFF55FF));
            boolean names = Opts.b(ID, "names", true);
            Vec3 nearest = null;
            for (Vec3 v : list) {
               if (got.contains(key(v))) continue;
               if (nearest == null || v.distanceToSqr(me) < nearest.distanceToSqr(me)) nearest = v;
               WorldBoxes.outline(ctx, new AABB(v.x, v.y, v.z, v.x + 1, v.y + 1, v.z + 1), color, 2.0F, true);
               if (names) WorldBoxes.text(ctx, v.add(0.5, 1.6, 0.5), "§dFairy Soul §7" + (int) Math.sqrt(v.distanceToSqr(me)) + "m", 1.0F, true);
            }
            if (nearest != null && Opts.b(ID, "tracer", true))
               WorldBoxes.line(ctx, mc.player.getEyePosition().add(mc.player.getLookAngle()), nearest.add(0.5, 0.5, 0.5), color, 2.0F, true);
         } catch (Throwable ignored) {
         }
      });
   }

   /** Forget all collected souls for the current account. */
   public void reset() {
      this.mine().clear();
      JsonConfig.save("fairysouls", this.found());
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .toggle("names", "Show label and distance", true)
         .toggle("tracer", "Line to nearest soul", true)
         .color("color", "Waypoint color", 0xFFFF55FF));
   }
}

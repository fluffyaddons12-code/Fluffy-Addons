package com.fluffyaddons.features.foraging;

import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.HudStyle;
import com.fluffyaddons.core.hud.TextHud;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.Skyblock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;

/** What the foraging and hunting modules share: which island you are on, HUD positions, glowing mobs and titles. */
final class Forest {
   private static Huds huds;
   /** Glowing entities per module, and all of them together for the glow mixin. */
   private static final Map<String, Map<Integer, Integer>> GLOW = new HashMap<>();
   private static volatile Map<Integer, Integer> glowing = Map.of();

   private Forest() {
   }

   /** Saved HUD positions (foraging_huds.json). */
   static final class Huds {
      Map<String, HudPos> pos = new HashMap<>();
   }

   static boolean on(String island) {
      return Skyblock.inSkyblock() && Skyblock.area().contains(island);
   }

   static boolean galatea() {
      return on("Galatea");
   }

   /** The islands with trees you cut down as a whole. */
   static boolean trees() {
      return galatea() || on("Torrhus Canyon");
   }

   static boolean safari() {
      return on("Safari");
   }

   private static HudPos pos(String id, float x, float y) {
      if (huds == null) {
         huds = JsonConfig.load("foraging_huds", Huds.class, Huds::new);
         if (huds.pos == null) huds.pos = new HashMap<>();
      }
      return huds.pos.computeIfAbsent(id, k -> new HudPos(x, y));
   }

   /** A movable text box for a module; lines gets true for the Edit GUI preview. */
   static void hud(Feature f, String name, float x, float y, Function<Boolean, List<String>> lines) {
      TextHud.register(name, f.id, () -> pos(f.id, x, y), new HudPos(x, y), f::isEnabled, () -> {
         if (huds != null) JsonConfig.save("foraging_huds", huds);
      }, () -> true, () -> 60, lines);
   }

   /** Replaces the entities (id to RGB) one module makes glow. */
   static void glow(String module, Map<Integer, Integer> mobs) {
      Map<Integer, Integer> old = GLOW.getOrDefault(module, Map.of());
      if (old.equals(mobs)) return;
      GLOW.put(module, mobs);
      Map<Integer, Integer> all = new HashMap<>();
      for (Map<Integer, Integer> m : GLOW.values()) all.putAll(m);
      glowing = all;
   }

   static int glowColor(Entity e) {
      Map<Integer, Integer> m = glowing;
      if (m.isEmpty()) return -1;
      Integer c = m.get(e.getId());
      return c == null ? -1 : c;
   }

   static void title(String text, int ticks) {
      Minecraft mc = Minecraft.getInstance();
      mc.gui.hud.setTimes(0, ticks, 5);
      mc.gui.hud.setSubtitle(Component.empty());
      mc.gui.hud.setTitle(Component.literal(text));
   }

   static void ding(float pitch) {
      Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), pitch));
   }

   /** A box of lines on the left of an open chest menu. */
   static void sidePanel(GuiGraphicsExtractor g, AbstractContainerScreen<?> s, List<String> lines) {
      if (lines.isEmpty()) return;
      Font f = Minecraft.getInstance().font;
      int w = 0;
      for (String l : lines) w = Math.max(w, f.width(l));
      w += HudStyle.padX() * 2;
      int h = lines.size() * 10 - 2 + HudStyle.padY() * 2;
      g.pose().pushMatrix();
      g.pose().translate(Math.max(2, ContainerHooks.left(s) - w - 4), ContainerHooks.top(s));
      HudStyle.box(g, w, h, 80, true);
      int y = HudStyle.padY();
      for (String l : lines) {
         g.text(f, l, HudStyle.padX(), y, 0xFFFFFFFF, HudStyle.shadow(true));
         y += 10;
      }
      g.pose().popMatrix();
   }
}

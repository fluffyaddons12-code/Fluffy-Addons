package com.fluffyaddons.features.garden;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.features.diana.PanelHud;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.Mth;

/** Optimal Angles: the yaw and pitch each crop is farmed with, on a HUD and as a click list on the Squeaky Mousemat's sign. */
public final class OptimalAngles extends Feature {
   public static final OptimalAngles INSTANCE = new OptimalAngles();
   private static final String ID = "optimalangles";
   private static final int ACCENT = 0xFF7BC7FF;

   private OptimalAngles() {
      super(ID, "Optimal Angles", "Garden: the best yaw and pitch for each crop on screen, and a list to click on the Squeaky Mousemat's sign", Category.FARMING, false);
   }

   @Override
   public String icon() {
      return "∠";
   }

   @Override
   public int iconColor() {
      return ACCENT;
   }

   static float yaw(Crop c) {
      return (float)Opts.n(ID, "yaw" + c.name(), c.yaw);
   }

   static float pitch(Crop c) {
      return (float)Opts.n(ID, "pitch" + c.name(), c.pitch);
   }

   private static String num(float v) {
      return v == Math.rint(v) ? String.valueOf((int)v) : String.format(Locale.ROOT, "%.1f", v);
   }

   @Override
   public void init() {
      Garden.use(this);
      CropSign.register(this, "Yaw / Pitch", l -> l[1].trim().startsWith("Set Yaw") && l[2].trim().startsWith("Set Pitch"),
         c -> num(yaw(c)) + " / " + num(pitch(c)), (l, c) -> {
            l[0] = num(yaw(c));
            l[3] = num(pitch(c));
         });
      PanelHud.register(this, "Optimal Angles", ID, 160, 60, ACCENT, () -> Garden.here && Garden.crop != null, preview -> {
         Crop c = preview ? Crop.WHEAT : Garden.crop;
         Minecraft mc = Minecraft.getInstance();
         if (c == null || mc.player == null) return null;
         float y = Mth.wrapDegrees(mc.player.getYRot());
         float p = mc.player.getXRot();
         // Farms are built in every direction, so a quarter turn off is just as good.
         float want = Mth.wrapDegrees(yaw(c) + Math.round((y - yaw(c)) / 90.0F) * 90.0F);
         float offY = Math.abs(Mth.wrapDegrees(y - want));
         float offP = Math.abs(p - pitch(c));
         double ok = Opts.n(ID, "slack", 1.0);
         PanelHud.Panel panel = new PanelHud.Panel("");
         panel.row("Yaw", String.format(Locale.ROOT, "%.1f", y), offY <= ok ? null : "/ " + num(want), offY <= ok ? PanelHud.GOOD : PanelHud.WARN);
         panel.row("Pitch", String.format(Locale.ROOT, "%.1f", p), offP <= ok ? null : "/ " + num(pitch(c)), offP <= ok ? PanelHud.GOOD : PanelHud.WARN);
         return panel;
      });
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.slider("slack", "Green when this close", 0.1, 5.0, 0.1, 1.0, v -> String.format(Locale.ROOT, "%.1f°", v));
         PanelHud.options(s, ID, 0);
         for (Crop c : Crop.ALL) {
            s.header(c.label)
               .slider("yaw" + c.name(), "Yaw", -180, 180, 0.5, c.yaw, v -> String.format(Locale.ROOT, "%.1f", v))
               .slider("pitch" + c.name(), "Pitch", -90, 90, 0.1, c.pitch, v -> String.format(Locale.ROOT, "%.1f", v));
         }
      });
   }
}

package com.fluffyaddons.features.customsky;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * Custom Sky: paints its own sky over the game's sky colour (nebulas, a galaxy, a black hole and more), before the sun
 * and the land are drawn. Only changes your screen. Nothing is made or drawn while it is off.
 */
public final class CustomSky extends Feature {
   static final String ID = "customsky";
   public static final CustomSky INSTANCE = new CustomSky();

   static final int NEBULA = 0;
   static final int GALAXY = 1;
   static final int BLACK_HOLE = 2;
   static final int VOID = 3;
   static final int STARRY = 4;
   static final int AURORA = 5;
   static final int GRADIENT = 6;
   private static final String[] STYLES = {"Nebula", "Galaxy", "Black hole", "Void", "Starry night", "Aurora", "Gradient"};
   /** Per style: first colour, second colour, background. */
   private static final int[][] COLOURS = {
      {0xFFC04CFF, 0xFF2FA8FF, 0xFF0B0620},
      {0xFFFFD9B0, 0xFF6C7CFF, 0xFF05060F},
      {0xFFFF9A3C, 0xFF7A3CFF, 0xFF030208},
      {0xFF6A2BD9, 0xFF1FB8A8, 0xFF000000},
      {0xFF2E3F7F, 0xFF4B2E7A, 0xFF060A1C},
      {0xFF3CFFA0, 0xFF9B5CFF, 0xFF040B18},
      {0xFFFF7EB3, 0xFF6A5CFF, 0xFF0D1440},
   };
   /** Per style: cloud strength and star amount before the player changes them, in %. */
   private static final int[][] AMOUNTS = {{100, 45}, {100, 70}, {50, 50}, {70, 15}, {35, 100}, {100, 45}, {100, 30}};
   private static final String[] QUALITY = {"Low (weak PCs)", "Medium", "High"};
   private static final int[] WIDTHS = {512, 1024, 2048};
   private static final String[] WHEN = {"Always", "Stronger at night", "Only at night"};

   private SkyDraw draw;

   private CustomSky() {
      super(ID, "Custom Sky", "Nebulas, galaxies, a black hole, aurora and more in place of the plain sky. Only changes your screen", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "✦";
   }

   @Override
   public int iconColor() {
      return 0xFFB57BFF;
   }

   @Override
   public void init() {
   }

   @Override
   protected void onToggle(boolean enabled) {
      if (!enabled && this.draw != null) {
         SkyDraw old = this.draw;
         this.draw = null;
         Minecraft.getInstance().execute(old::close);
      }
   }

   static int style() {
      return Math.floorMod(Opts.i(ID, "style", NEBULA), STYLES.length);
   }

   static double num(String key, double def) {
      return Opts.n(ID, key, def);
   }

   static boolean flag(String key, boolean def) {
      return Opts.b(ID, key, def);
   }

   /** 0 = first colour, 1 = second, 2 = background. */
   static int colour(int which) {
      int def = COLOURS[style()][which];
      return flag("own", false) ? Opts.color(ID, "colour" + which, COLOURS[NEBULA][which]) : def;
   }

   static double clouds() {
      return num("clouds", -1) < 0 ? AMOUNTS[style()][0] : num("clouds", 0);
   }

   static double stars() {
      return num("stars", -1) < 0 ? AMOUNTS[style()][1] : num("stars", 0);
   }

   static int width() {
      return WIDTHS[Math.floorMod(Opts.i(ID, "quality", 1), WIDTHS.length)];
   }

   /** Whether the game's own sun and moon are still drawn. */
   public static boolean hidesSun() {
      return INSTANCE.isEnabled() && !flag("sun", true);
   }

   public static boolean hidesStars() {
      return INSTANCE.isEnabled() && !flag("vanillaStars", false);
   }

   public static boolean drawsEnd() {
      return INSTANCE.isEnabled() && flag("end", false);
   }

   /** The drawing, made on first use; it stops for the rest of the game if the graphics card refuses it. */
   static SkyDraw draw() {
      if (INSTANCE.draw == null) {
         INSTANCE.draw = new SkyDraw();
      }
      return INSTANCE.draw;
   }

   static void failed(Throwable t) {
      org.slf4j.LoggerFactory.getLogger("fluffyaddons").error("Custom Sky stopped", t);
      if (INSTANCE.draw != null) {
         INSTANCE.draw.broken = true;
      }
   }

   private static String percent(double v) {
      return Math.round(v) + "%";
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .header("Sky")
         .dropdown("style", "Style", STYLES, NEBULA)
         .dropdown("when", "Show it", WHEN, 0)
         .slider("opacity", "Opacity", 10, 100, 5, 100, CustomSky::percent)
         .slider("brightness", "Brightness", 20, 200, 5, 100, CustomSky::percent)
         .header("Colours")
         .toggle("own", "Use my own colours", false)
         .color("colour0", "First colour", COLOURS[NEBULA][0])
         .color("colour1", "Second colour", COLOURS[NEBULA][1])
         .color("colour2", "Background", COLOURS[NEBULA][2])
         .header("Clouds")
         .slider("Cloud strength", 0, 200, 5, CustomSky::clouds, v -> set("clouds", v), CustomSky::percent)
         .slider("size", "Cloud size", 0.5, 2.5, 0.1, 1, v -> String.format(java.util.Locale.ROOT, "%.1fx", v))
         .slider("seed", "Variation", 1, 50, 1, 1, v -> "#" + Math.round(v))
         .header("Stars")
         .slider("Star amount", 0, 100, 5, CustomSky::stars, v -> set("stars", v), CustomSky::percent)
         .slider("starSize", "Star size", 50, 250, 10, 100, CustomSky::percent)
         .slider("twinkle", "Twinkle", 0, 100, 5, 50, CustomSky::percent)
         .toggle("colourful", "Coloured stars", true)
         .slider("shooting", "Shooting stars", 0, 10, 1, 3, v -> v < 0.5 ? "Off" : Math.round(v) + "")
         .header("Animation")
         .slider("turn", "Sky turning", -100, 100, 5, 10, CustomSky::percent)
         .slider("drift", "Cloud movement", 0, 100, 5, 30, CustomSky::percent)
         .slider("pulse", "Glow pulsing", 0, 100, 5, 0, CustomSky::percent)
         .slider("tilt", "Tilt", -90, 90, 5, 60, v -> Math.round(v) + "°")
         .header("Black hole")
         .slider("holeSize", "Size", 3, 30, 1, 11, v -> Math.round(v) + "")
         .slider("holeTurn", "Direction", 0, 355, 5, 200, v -> Math.round(v) + "°")
         .slider("holeHeight", "Height", -20, 90, 5, 35, v -> Math.round(v) + "°")
         .slider("spin", "Disc spin", 0, 200, 10, 60, CustomSky::percent)
         .header("World")
         .toggle("sun", "Sun, moon and sunset glow", true)
         .toggle("vanillaStars", "Minecraft's own stars too", false)
         .slider("horizon", "Fade out at the horizon", 0, 100, 5, 25, CustomSky::percent)
         .toggle("rain", "Fade in rain", true)
         .toggle("end", "Also in the End", false)
         .header("Performance")
         .dropdown("quality", "Quality", QUALITY, 1));
   }

   private static void set(String key, double value) {
      Opts.set(ID, key, value);
   }
}

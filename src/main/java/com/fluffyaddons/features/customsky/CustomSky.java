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
   private static final String[] STYLES = {"Nebula", "Galaxy", "Black hole", "Void", "Starry", "Aurora", "Gradient"};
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
   private static final String[] MOONS = {"Cratered", "Glowing orb", "Blood moon", "Ringed planet", "Minecraft's"};
   static final int VANILLA_MOON = 4;
   static final int MOON_COLOUR = 0xFFC9B8FF;
   private static final String[] SUNS = {"Blazing star", "Soft glow", "Eclipse", "Retro stripes", "Minecraft's"};
   static final int VANILLA_SUN = 4;
   static final int SUN_COLOUR = 0xFFFFB347;
   private static final String[] WHEN = {"Always", "More at night", "Night"};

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

   static int moon() {
      return Math.floorMod(Opts.i(ID, "moon", 0), MOONS.length);
   }

   static int sun() {
      return Math.floorMod(Opts.i(ID, "sunStyle", 0), SUNS.length);
   }

   static int width() {
      return WIDTHS[Math.floorMod(Opts.i(ID, "quality", 1), WIDTHS.length)];
   }

   /** Whether the game's own sun and moon are still drawn. */
   public static boolean hidesSun() {
      return INSTANCE.isEnabled() && !flag("sun", true);
   }

   public static boolean hidesGlow() {
      return hidesDarkDisc() && flag("followTime", true);
   }

   public static boolean hidesMoon() {
      // Under the horizon the dark floor used to cover it.
      return hidesSun() || hidesDarkDisc() && moon() != VANILLA_MOON;
   }

   /** The game's sun gives way to the module's own, and is hidden under your feet now that nothing covers the lower half. */
   public static boolean hidesLowSun() {
      return hidesDarkDisc() && (sun() != VANILLA_SUN || INSTANCE.draw.sunUp < -0.15F);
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

   private boolean showing() {
      // The sky is not drawn under water, in the Nether or while blind, so those keep the game's own fog.
      return this.isEnabled() && this.draw != null && !this.draw.broken && System.nanoTime() - this.draw.drawn < 250_000_000L;
   }

   /** The game's dark floor under the horizon would cover the lower half of the sky. */
   public static boolean hidesDarkDisc() {
      return INSTANCE.showing() && INSTANCE.draw.alpha > 0.5F;
   }

   /** Distant land fades into the sky's own horizon colour, and the game's clouds are taken out of the way. */
   public static void fog(net.minecraft.client.renderer.fog.FogData data) {
      if (data == null || !INSTANCE.showing()) return;
      float a = INSTANCE.draw.alpha;
      float[] c = INSTANCE.draw.fog;
      if (data.color != null) {
         data.color.x += (c[0] - data.color.x) * a;
         data.color.y += (c[1] - data.color.y) * a;
         data.color.z += (c[2] - data.color.z) * a;
      }
      if (!flag("clouds", false) && a > 0.5F) data.cloudEnd = 0;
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
         .tiles("style", "Style", 3, 0.5F, STYLES, NEBULA, CustomSky::still)
         .dropdown("when", "Show it", WHEN, 0)
         .fold("own", "Use my own colors", false, o -> o
            .color("colour0", "First color", COLOURS[NEBULA][0])
            .color("colour1", "Second color", COLOURS[NEBULA][1])
            .color("colour2", "Background", COLOURS[NEBULA][2]))
         .slider("brightness", "Brightness", 20, 200, 5, 100, CustomSky::percent)
         .slider("Clouds", 0, 200, 5, CustomSky::clouds, v -> set("clouds", v), CustomSky::percent)
         .beside(2)
         .slider("Stars", 0, 100, 5, CustomSky::stars, v -> set("stars", v), CustomSky::percent)
         .slider("drift", "Movement", 0, 100, 5, 30, CustomSky::percent)
         .beside(2)
         .slider("shooting", "Shooting stars", 0, 10, 1, 3, v -> v < 0.5 ? "Off" : Math.round(v) + "")
         .dropdown("quality", "Quality", QUALITY, 1)
         .rest()
         .header("Sky")
         .slider("opacity", "Opacity", 10, 100, 5, 100, CustomSky::percent)
         .slider("horizon", "Fade out at the horizon", 0, 100, 5, 0, CustomSky::percent)
         .toggle("followTime", "Follow the time of day (and Time Changer)", true)
         .header("Clouds")
         .slider("size", "Cloud size", 0.5, 2.5, 0.1, 1, v -> String.format(java.util.Locale.ROOT, "%.1fx", v))
         .slider("seed", "Variation", 1, 50, 1, 1, v -> "#" + Math.round(v))
         .beside(2)
         .toggle("clouds", "Minecraft's clouds in front", false)
         .header("Stars")
         .slider("starSize", "Star size", 50, 250, 10, 100, CustomSky::percent)
         .slider("twinkle", "Twinkle", 0, 100, 5, 50, CustomSky::percent)
         .beside(2)
         .toggle("colourful", "Colored stars", true)
         .toggle("vanillaStars", "Minecraft's own stars too", false)
         .header("Animation")
         .slider("turn", "Sky turning", -100, 100, 5, 10, CustomSky::percent)
         .slider("pulse", "Glow pulsing", 0, 100, 5, 0, CustomSky::percent)
         .beside(2)
         .slider("tilt", "Tilt", -90, 90, 5, 60, v -> Math.round(v) + "°")
         .header("Black hole")
         .slider("holeSize", "Size", 3, 30, 1, 11, v -> Math.round(v) + "")
         .slider("spin", "Disc spin", 0, 200, 10, 60, CustomSky::percent)
         .beside(2)
         .slider("holeTurn", "Direction", 0, 355, 5, 200, v -> Math.round(v) + "°")
         .slider("holeHeight", "Height", -20, 90, 5, 35, v -> Math.round(v) + "°")
         .beside(2)
         .header("Sun")
         .dropdown("sunStyle", "Sun", SUNS, 0)
         .color("sunColour", "Sun color", SUN_COLOUR)
         .slider("sunSize", "Sun size", 2, 15, 0.5, 5, v -> String.format(java.util.Locale.ROOT, "%.1f", v))
         .slider("sunGlow", "Sun glow", 0, 100, 5, 50, CustomSky::percent)
         .beside(2)
         .header("Moon")
         .dropdown("moon", "Moon", MOONS, 0)
         .color("moonColour", "Orb and planet color", MOON_COLOUR)
         .slider("moonSize", "Moon size", 2, 15, 0.5, 5, v -> String.format(java.util.Locale.ROOT, "%.1f", v))
         .slider("moonGlow", "Moon glow", 0, 100, 5, 50, CustomSky::percent)
         .beside(2)
         .toggle("moonPhases", "Moon phases (cratered and blood moon)", true)
         .header("World")
         .toggle("sun", "Sun, moon and sunset glow", true)
         .toggle("rain", "Fade in rain", true)
         .toggle("end", "Also in the End", false))
         .dock("The sky changes as you pick");
   }

   /** The picture of a style, in the player's own colors when those are on. */
   private static void still(net.minecraft.client.gui.GuiGraphicsExtractor g, int i, int x, int y, int w, int h) {
      boolean own = flag("own", false);
      int[] c = new int[3];
      for (int k = 0; k < 3; k++) {
         c[k] = own ? Opts.color(ID, "colour" + k, COLOURS[NEBULA][k]) : COLOURS[i][k];
      }
      com.fluffyaddons.core.ui.Thumbs.draw(g, "sky " + i + " " + java.util.Arrays.toString(c), x, y, w, h, () -> SkyThumb.paint(i, c[0], c[1], c[2]));
   }

   private static void set(String key, double value) {
      Opts.set(ID, key, value);
   }
}

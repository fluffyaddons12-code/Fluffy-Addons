package com.fluffyaddons.features.customweather;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Guard;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.gui.screens.Screen;

/**
 * Custom Weather: your own weather, drawn only on your screen. The server's rain and snow are hidden while it is on.
 * Settings are read once a tick into the fields below, so drawing never looks them up.
 */
public final class CustomWeather extends Feature {
   private static final String ID = "customweather";
   public static final CustomWeather INSTANCE = new CustomWeather();

   static final int CLEAR = 0, CLOUDY = 1, RAIN = 2, STORM = 3, SNOW = 4, BLIZZARD = 5, FOG = 6, PETALS = 7, LEAVES = 8, ASH = 9;
   private static final String[] TYPES = {"Clear", "Cloudy", "Rainy", "Storm", "Snowy", "Blizzard", "Foggy", "Petals", "Leaves", "Ash"};
   private static final String[] QUALITY = {"Low (weak PCs)", "Medium", "High"};
   private static final String[] COMPASS = {"North", "North-east", "East", "South-east", "South", "South-west", "West", "North-west"};

   // How each type looks: sky darkness, thunder darkness, fog, particles.
   private static final float[] SKY = {0f, 0.75f, 0.9f, 1f, 0.8f, 1f, 0.6f, 0f, 0.15f, 0.7f};
   private static final float[] FOGGY = {0f, 0f, 0f, 0f, 0f, 0.65f, 0.8f, 0f, 0f, 0.3f};

   // Read by the mixins and the drawing code.
   static boolean on;
   static int type, quality = 1;
   static float intensity, density, size, speed, wind, windX, windZ, opacity, fog, groundRange, groundDensity, soundVolume, cloudAmount, shine, buildSpeed, fallRange;
   static int snowLayers;
   static boolean ground, splashes, sounds, lightning, snowGround, buildUp, puddles, ripples, clouds;
   static int rainColor, snowColor, puddleColor;
   /** What the sky is drawn with, eased towards the chosen weather. */
   private static float sky, oldSky, thunder, oldThunder;

   private CustomWeather() {
      super(ID, "Custom Weather", "Your own clouds, rain, snow, fog and more, with puddles and snow on the ground. Only changes your screen", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "☂";
   }

   @Override
   public int iconColor() {
      return 0xFF8FC7FF;
   }

   @Override
   public void init() {
      Guard.endTick(this::tick);
      Guard.collectSubmits(WeatherRenderer::draw);
   }

   private void tick(Minecraft mc) {
      boolean now = this.isEnabled() && mc.level != null && mc.player != null;
      if (!now) {
         if (on) {
            on = false;
            sky = oldSky = thunder = oldThunder = 0f;
            WeatherRenderer.clear();
         }
         return;
      }
      read();
      on = true;
      oldSky = sky;
      oldThunder = thunder;
      sky += (Math.min(1f, SKY[type] * (0.5f + 0.5f * intensity)) * Math.min(1f, 0.4f + cloudAmount * 0.6f) - sky) * 0.05f;
      thunder += ((type == STORM ? 1f : type == BLIZZARD ? 0.4f : 0f) - thunder) * 0.05f;
      if (!mc.isPaused()) WeatherRenderer.tick(mc);
   }

   private static void read() {
      type = Math.max(0, Math.min(TYPES.length - 1, Opts.i(ID, "type", RAIN)));
      if (Opts.b(ID, "cycle", false)) {
         long slot = System.currentTimeMillis() / Math.max(1L, Math.round(Opts.n(ID, "cycleMinutes", 5) * 60000.0));
         // Scrambled so it doesn't march through the list in order.
         long mix = slot * 0x9E3779B97F4A7C15L;
         type = (int) Math.floorMod(mix >>> 29, (long) TYPES.length);
      }
      quality = Math.max(0, Math.min(2, Opts.i(ID, "quality", 1)));
      intensity = (float) Opts.n(ID, "intensity", 1);
      density = (float) Opts.n(ID, "density", 1);
      size = (float) Opts.n(ID, "size", 1);
      speed = (float) Opts.n(ID, "speed", 1);
      opacity = (float) Opts.n(ID, "opacity", 0.8);
      wind = (float) Opts.n(ID, "wind", 1);
      // The compass direction the wind comes from: north is -Z, east is +X.
      double from = Math.toRadians(Opts.n(ID, "windDirection", 270));
      windX = (float) -Math.sin(from) * wind;
      windZ = (float) Math.cos(from) * wind;
      fog = Math.min(1f, FOGGY[type] * (float) Opts.n(ID, "fog", 1) * (0.5f + 0.5f * intensity));
      cloudAmount = (float) Opts.n(ID, "cloudAmount", 1);
      clouds = Opts.b(ID, "clouds", true);
      splashes = Opts.b(ID, "splashes", true);
      sounds = Opts.b(ID, "sounds", true);
      soundVolume = (float) Opts.n(ID, "volume", 0.6) * Math.min(1.4f, 0.5f + 0.5f * intensity);
      lightning = Opts.b(ID, "lightning", true);
      ground = Opts.b(ID, "ground", true);
      splashes &= ground;
      snowGround = Opts.b(ID, "snowGround", true);
      buildUp = Opts.b(ID, "buildUp", true);
      buildSpeed = (float) Opts.n(ID, "buildSpeed", 1);
      fallRange = (float) Opts.n(ID, "fallRange", defaultFallRange(quality));
      snowLayers = Math.max(1, Math.min(8, Opts.i(ID, "snowLayers", 3)));
      puddles = Opts.b(ID, "puddles", true);
      groundDensity = (float) Opts.n(ID, "groundDensity", 0.7);
      shine = Opts.b(ID, "puddleShine", true) ? (float) Opts.n(ID, "shineStrength", 1) : 0f;
      ripples = Opts.b(ID, "ripples", true);
      groundRange = (float) Opts.n(ID, "range", quality == 0 ? 16 : quality == 1 ? 24 : 40);
      rainColor = Opts.color(ID, "rainColor", 0xFFA9C8FF);
      snowColor = Opts.color(ID, "snowColor", 0xFFFFFFFF);
      puddleColor = Opts.color(ID, "puddleColor", 0xFF5A7699);
   }

   /** How far around you things fall before you move the slider. */
   static int defaultFallRange(int quality) {
      return quality == 0 ? 10 : quality == 1 ? 14 : 18;
   }

   /** The rain level the sky and light are drawn with, or the server's own when the module is off. */
   public static float rainLevel(float server, float partial) {
      return on ? oldSky + (sky - oldSky) * partial : server;
   }

   public static float thunderLevel(float server, float partial) {
      return on ? oldThunder + (thunder - oldThunder) * partial : server;
   }

   public static boolean hidesVanilla() {
      return on;
   }

   public static void fog(FogData d) {
      if (!on || fog <= 0f || d == null) return;
      float thick = Math.min(1f, fog);
      // From the usual distance down to a few blocks.
      float end = 12f + (1f - thick) * 100f;
      if (d.environmentalEnd > end) {
         d.environmentalEnd = end;
         d.environmentalStart = Math.min(d.environmentalStart, end * 0.05f);
         d.skyEnd = Math.min(d.skyEnd, end * 2f);
         d.cloudEnd = Math.min(d.cloudEnd, end * 2f);
      }
   }

   static boolean wet() {
      return type == RAIN || type == STORM;
   }

   static boolean snowing() {
      return type == SNOW || type == BLIZZARD;
   }

   private static String times(double v) {
      return String.format(Locale.ROOT, "%.1fx", v);
   }

   private static String percent(double v) {
      return Math.round(v * 100) + "%";
   }

   private static String compass(double degrees) {
      return "From " + COMPASS[(int) Math.round(degrees / 45.0) % 8];
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .tiles("type", "Weather", 3, 0.56F, TYPES, RAIN,
            (g, i, x, y, w, h) -> com.fluffyaddons.core.ui.Thumbs.draw(g, "weather " + i, x, y, w, h, () -> WeatherThumb.paint(i)))
         .slider("intensity", "Intensity", 0.25, 2, 0.05, 1, CustomWeather::percent)
         .slider("density", "How much falls", 0.1, 3, 0.1, 1, CustomWeather::percent)
         .slider("wind", "Wind strength", 0, 5, 0.25, 1, CustomWeather::times)
         .compass(3, "windDirection", "Wind comes from", 15, 270, CustomWeather::compass)
         .toggle("cycle", "Change by itself", false)
         .slider("cycleMinutes", "Change every", 1, 30, 1, 5, v -> Math.round(v) + " min")
         .dropdown("quality", "Quality", QUALITY, 1)
         .rest()
         .header("Falling")
         .slider("fallRange", "Falling range", 6, 48, 2, defaultFallRange(Opts.i(ID, "quality", 1)), v -> Math.round(v) + " blocks")
         .slider("size", "Size", 0.5, 3, 0.1, 1, CustomWeather::times)
         .slider("speed", "Fall speed", 0.3, 3, 0.1, 1, CustomWeather::times)
         .beside(2)
         .slider("opacity", "Opacity", 0.2, 1, 0.05, 0.8, CustomWeather::percent)
         .color("rainColor", "Rain color", 0xFFA9C8FF)
         .color("snowColor", "Snow color", 0xFFFFFFFF)
         .header("Ground")
         .toggle("ground", "Ground effects", true)
         .slider("groundDensity", "Ground density", 0.1, 1, 0.05, 0.7, CustomWeather::percent)
         .toggle("snowGround", "Snow on blocks", true)
         .slider("snowLayers", "Snow layers", 1, 8, 1, 3, v -> String.valueOf(Math.round(v)))
         .toggle("puddles", "Rain puddles", true)
         .color("puddleColor", "Puddle color", 0xFF5A7699)
         .toggle("puddleShine", "Puddle shine and glimmer", true)
         .slider("shineStrength", "Shine strength", 0.25, 2, 0.25, 1, CustomWeather::percent)
         .toggle("ripples", "Ripples on puddles", true)
         .toggle("splashes", "Rain splashes", true)
         .toggle("buildUp", "Snow and puddles build up slowly", true)
         .slider("buildSpeed", "Collection speed", 0.25, 10, 0.25, 1, v -> String.format(Locale.ROOT, "%.2fx", v))
         .slider("range", "Ground effect range", 8, 56, 4, Opts.i(ID, "quality", 1) == 0 ? 16 : Opts.i(ID, "quality", 1) == 1 ? 24 : 40, v -> Math.round(v) + " blocks")
         .header("Sky")
         .toggle("clouds", "Cloud layer", true)
         .slider("cloudAmount", "Cloud cover", 0, 1, 0.05, 1, CustomWeather::percent)
         .slider("fog", "Fog thickness (foggy, blizzard, ash)", 0, 1.25, 0.05, 1, CustomWeather::percent)
         .toggle("lightning", "Lightning in thunderstorms", true)
         .header("Sound")
         .toggle("sounds", "Weather sounds", true)
         .slider("volume", "Volume", 0.05, 1, 0.05, 0.6, CustomWeather::percent))
         .dock("The weather changes as you pick");
   }
}

package com.fluffyaddons.features.galaxyhand;

import com.fluffyaddons.core.ui.FluffyScreen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** Galaxy Hand settings: shared Fluffy-Addons layout docked beside the game, where your real hand is the preview. */
public class GalaxyScreen extends FluffyScreen {
   private final GalaxySettings s = GalaxySettings.get();

   public GalaxyScreen(Screen parent) {
      super("Hand Customization", parent);
   }

   @Override
   protected void buildRows() {
      GalaxySettings s = this.s;
      this.rows.add(new Toggle("Enabled", GalaxyHandFeature.INSTANCE::isEnabled, GalaxyHandFeature.INSTANCE::setEnabled));
      int custom = GalaxySettings.STYLE_NAMES.length;
      String[] colours = java.util.Arrays.copyOf(GalaxySettings.STYLE_NAMES, custom + 1);
      colours[custom] = "Custom";
      boolean galaxy = s.design == 0;
      this.rows.add(new Tiles("Design", 3, 0.42F, () -> GalaxySettings.DESIGN_NAMES, () -> s.design, v -> {
         s.design = v;
         this.rebuildSoon();
      }, (g, i, x, y, w, h) -> HandPreview.tile(g, s, i, x, y, w, h)));
      this.rows.add(new Swatches("Color", colours, i -> argb(i, 1), i -> argb(i, 2), () -> s.customColors ? custom : s.style, v -> {
         s.customColors = v == custom;
         if (v < custom) s.style = v;
         this.rebuildSoon();
      }));
      if (s.customColors) {
         this.rows.add(new ColorPicker("Color 1", false, () -> s.color1, v -> s.color1 = v));
         this.rows.add(new ColorPicker("Color 2", false, () -> s.color2, v -> s.color2 = v));
         this.rows.add(new ColorPicker("Glow color", false, () -> s.color3, v -> s.color3 = v));
      }
      this.rows.add(new Toggle("Glowing outline", () -> s.outline, v -> {
         s.outline = v;
         this.rebuildSoon();
      }));
      if (s.outline) {
         this.rows.add(new Slider("Glow brightness", 0.0, 3.0, () -> s.glow, v -> s.glow = (float)v, GalaxyScreen::percent));
         this.rows.add(new Slider("Glow size", 0.3, 2.0, () -> s.glowSize, v -> s.glowSize = (float)v, GalaxyScreen::percent));
         this.rows.add(new Toggle("Glow sparks", () -> s.sparks, v -> s.sparks = v));
      }
      this.rows.add(new Slider("Reacts to movement", 0.0, 2.0, () -> s.reaction, v -> s.reaction = (float)v, GalaxyScreen::percent));
      this.rows.add(new Toggle("Whole body (F5)", () -> s.wholeBody, v -> s.wholeBody = v));
      this.rows.add(new Toggle("Effect on cape", () -> s.galaxyCape, v -> s.galaxyCape = v));
      this.rows.add(new Group(java.util.List.of(
         new Slider("Brightness", 0.2, 3.0, () -> s.brightness, v -> s.brightness = (float)v, GalaxyScreen::percent),
         new Slider("Pattern size", 0.2, 2.0, () -> s.patternSize, v -> s.patternSize = (float)v, GalaxyScreen::percent))));
      this.more();
      this.rows.add(new Header("Outline"));
      this.rows.add(new Toggle("Body outline", () -> s.bodyOutline, v -> s.bodyOutline = v));
      this.rows.add(new Slider("Line brightness", 0.0, 2.0, () -> s.outlineBrightness, v -> s.outlineBrightness = (float)v, GalaxyScreen::percent));
      this.rows.add(new Header("Design"));
      this.rows.add(new Slider("Design opacity", 0.0, 1.0, () -> s.galaxyOpacity, v -> s.galaxyOpacity = (float)v, GalaxyScreen::percent));
      this.rows.add(new Dropdown("Background", GalaxySettings.BACKGROUND_MODES, () -> s.backgroundMode, v -> s.backgroundMode = v));
      this.rows.add(new Slider("Animation speed", 0.0, 3.0, () -> s.vaporSpeed, v -> s.vaporSpeed = (float)v, v -> String.format("%.2fx", v)));
      if (galaxy) {
         this.rows.add(new Slider("Vapor opacity", 0.0, 1.0, () -> s.vaporOpacity, v -> s.vaporOpacity = (float)v, GalaxyScreen::percent));
         this.rows.add(new Dropdown("Vapor direction", GalaxySettings.VAPOR_DIRECTIONS, () -> s.vaporDirection, v -> s.vaporDirection = v));
         this.rows.add(new Header("Stars"));
         this.rows.add(new Toggle("Cosmic effects", () -> s.effects, v -> s.effects = v));
         this.rows.add(new Toggle("Star twinkle", () -> s.twinkle, v -> s.twinkle = v));
         this.rows.add(new Slider("Twinkle brightness", 0.0, 1.0, () -> s.twinkleBrightness, v -> s.twinkleBrightness = (float)v, GalaxyScreen::percent));
         this.rows.add(new Slider("Star density", 0.0, 0.5, () -> s.starDensity, v -> s.starDensity = (float)v, v -> Math.round(v * 200.0) + "%"));
         this.rows.add(new Dropdown("Star drift", GalaxySettings.STAR_DRIFT, () -> s.starDrift, v -> s.starDrift = v));
      }
      this.rows.add(new Header("Other players"));
      this.rows.add(new Toggle("Show other players' hands", () -> s.showOthers, v -> s.showOthers = v));
      this.rows.add(new WhitelistRow());
   }

   private static String percent(double v) {
      return Math.round(v * 100.0) + "%";
   }

   /** One color of a style, or of the player's own colors past the last style. */
   private static int argb(int style, int which) {
      GalaxySettings s = GalaxySettings.get();
      if (style >= GalaxySettings.STYLE_NAMES.length) {
         return 0xFF000000 | com.fluffyaddons.core.ui.Palette.rgb(which == 1 ? s.color2 : s.color3);
      }
      double[] c = GalaxyColors.PAL[style][which];
      return 0xFF000000 | (int)(c[0] * 255) << 16 | (int)(c[1] * 255) << 8 | (int)(c[2] * 255);
   }

   @Override
   protected boolean dockRight() {
      return true;
   }

   /** Your hand is at the right, so the panel leaves that side free. */
   @Override
   protected boolean dockLeft() {
      return true;
   }

   @Override
   protected String chip() {
      return this.minecraft.level == null ? "" : GalaxyHandFeature.INSTANCE.isEnabled() ? "Your hand changes as you pick" : "Turn it on to see it on your hand";
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      this.s.copyFrom(new GalaxySettings());
      return true;
   }

   @Override
   protected void save() {
      this.s.save();
      GalaxySync.share();
   }

   @Override
   protected void drawScreenBackground(GuiGraphicsExtractor g) {
      super.drawScreenBackground(g);
      if (this.minecraft.level == null) {
         // Without a world there is no hand to look at, so a drawn one stands beside the panel.
         int h = Math.min(270, this.height * 3 / 4);
         int w = h * 140 / 180;
         HandPreview.hand(g, this.s, (this.width + this.winX + this.winW - w) / 2, this.height - h, w, h);
      }
   }

   private class WhitelistRow extends Dropdown {
      WhitelistRow() {
         super("Whitelist", () -> GalaxyScreen.this.s.whitelistNames.stream().map(n -> "✕  " + n).toArray(String[]::new), () -> -1, GalaxyWhitelist::remove);
      }

      @Override
      protected String current() {
         return "";
      }

      @Override
      protected String value() {
         this.options = this.optionsSupplier.get();
         int n = this.options.length;
         return n == 0 ? "empty (set key in Controls)" : n + (n == 1 ? " item" : " items") + (GalaxyScreen.this.openDropdown == this ? "  ▴" : "  ▾");
      }
   }
}

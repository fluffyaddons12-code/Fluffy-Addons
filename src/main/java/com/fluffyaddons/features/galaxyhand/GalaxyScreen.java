package com.fluffyaddons.features.galaxyhand;

import com.fluffyaddons.core.ui.FluffyScreen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** Galaxy Hand settings: shared Fluffy-Addons layout docked beside the game, where your real hand is the preview. */
public class GalaxyScreen extends FluffyScreen {
   private static final String[] PARTS = {"Hand", "Items"};
   /** Whitelist, whole body and the like: there is only one of those. */
   private final GalaxySettings all = GalaxySettings.get();
   private boolean items;

   public GalaxyScreen(Screen parent) {
      super("Hand Customization", parent);
   }

   /** The look being edited. */
   private GalaxySettings look() {
      return this.items ? this.all.forItems() : this.all;
   }

   @Override
   protected void buildRows() {
      GalaxySettings all = this.all;
      this.rows.add(new Toggle("Enabled", GalaxyHandFeature.INSTANCE::isEnabled, GalaxyHandFeature.INSTANCE::setEnabled));
      this.rows.add(new Toggle("Separate look for items", () -> all.ownItems, v -> {
         if (v && all.items == null) {
            all.items = GalaxySettings.fresh();
            all.items.copyFrom(all);
         }
         all.ownItems = v;
         this.items = v;
         this.rebuildSoon();
      }));
      if (all.ownItems) {
         this.rows.add(new Dropdown("Editing", PARTS, () -> this.items ? 1 : 0, v -> {
            this.items = v == 1;
            this.rebuildSoon();
         }));
      } else {
         this.items = false;
      }
      GalaxySettings s = this.look();
      int custom = GalaxySettings.STYLE_NAMES.length;
      String[] colours = java.util.Arrays.copyOf(GalaxySettings.STYLE_NAMES, custom + 1);
      colours[custom] = "Custom";
      boolean galaxy = s.design == 0;
      String design = GalaxySettings.DESIGN_NAMES[s.design];
      this.rows.add(new Tiles("Design", 3, 0.42F, () -> GalaxySettings.DESIGN_NAMES, () -> s.design, v -> {
         s.design = v;
         this.rebuildSoon();
      }, (g, i, x, y, w, h) -> HandPreview.tile(g, s, i, x, y, w, h)));
      this.rows.add(new Swatches("Color", colours, i -> argb(s, i, 1), i -> argb(s, i, 2), () -> s.customColors ? custom : s.style, v -> {
         s.customColors = v == custom;
         if (v < custom) s.style = v;
         this.rebuildSoon();
      }));
      if (s.customColors) {
         this.rows.add(new ColorPicker("Color 1", false, () -> s.color1, v -> s.color1 = v));
         this.rows.add(new ColorPicker("Color 2", false, () -> s.color2, v -> s.color2 = v));
         this.rows.add(new ColorPicker("Glow color", false, () -> s.color3, v -> s.color3 = v));
      }

      this.rows.add(new Header(design + " settings"));
      this.rows.add(new Slider("Picture size", 0.1, 4.0, () -> s.patternSize, v -> s.patternSize = (float)v, GalaxyScreen::percent));
      String[] names = GalaxySettings.OPTIONS[s.design];
      for (int i = 0; i < names.length; i++) {
         int which = i;
         this.rows.add(new Slider(names[i], 0.0, 2.0, () -> s.option()[which], v -> s.option()[which] = (float)v, GalaxyScreen::percent));
      }
      if (galaxy) {
         this.rows.add(new Slider("Star density", 0.0, 0.5, () -> s.starDensity, v -> s.starDensity = (float)v, v -> Math.round(v * 200.0) + "%"));
         this.rows.add(new Slider("Vapor opacity", 0.0, 1.0, () -> s.vaporOpacity, v -> s.vaporOpacity = (float)v, GalaxyScreen::percent));
         this.rows.add(new Toggle("Spirals and shooting stars", () -> s.effects, v -> s.effects = v));
      }
      this.rows.add(new Slider("Animation speed", 0.0, 3.0, () -> s.vaporSpeed, v -> s.vaporSpeed = (float)v, v -> String.format("%.2fx", v)));
      this.rows.add(new Slider("Brightness", 0.2, 3.0, () -> s.brightness, v -> s.brightness = (float)v, GalaxyScreen::percent));

      this.rows.add(new Header("Outline"));
      this.rows.add(new Toggle("Outline", () -> s.outline, v -> {
         s.outline = v;
         this.rebuildSoon();
      }));
      if (s.outline) {
         this.rows.add(new Slider("Outline width", 1.0, 6.0, () -> s.outlineWidth, v -> s.outlineWidth = (float)v, v -> String.format("%.1f", v)));
         this.rows.add(new Slider("Outline brightness", 0.0, 2.0, () -> s.outlineBrightness, v -> s.outlineBrightness = (float)v, GalaxyScreen::percent));
      }
      this.rows.add(new Toggle("Glow", () -> s.glowOn, v -> {
         s.glowOn = v;
         this.rebuildSoon();
      }));
      if (s.glowOn) {
         this.rows.add(new Slider("Glow brightness", 0.0, 3.0, () -> s.glow, v -> s.glow = (float)v, GalaxyScreen::percent));
         this.rows.add(new Slider("Glow size", 0.3, 2.0, () -> s.glowSize, v -> s.glowSize = (float)v, GalaxyScreen::percent));
         this.rows.add(new Toggle("Glow sparks", () -> s.sparks, v -> s.sparks = v));
      }

      this.more();
      this.rows.add(new Header("Movement"));
      this.rows.add(new Slider("Reacts to movement", 0.0, 2.0, () -> s.reaction, v -> s.reaction = (float)v, GalaxyScreen::percent));
      this.rows.add(new Dropdown("Background", GalaxySettings.BACKGROUND_MODES, () -> s.backgroundMode, v -> s.backgroundMode = v));
      this.rows.add(new Slider("Design opacity", 0.0, 1.0, () -> s.galaxyOpacity, v -> s.galaxyOpacity = (float)v, GalaxyScreen::percent));
      if (galaxy) {
         this.rows.add(new Header("Galaxy details"));
         this.rows.add(new Dropdown("Vapor direction", GalaxySettings.VAPOR_DIRECTIONS, () -> s.vaporDirection, v -> s.vaporDirection = v));
         this.rows.add(new Toggle("Star twinkle", () -> s.twinkle, v -> s.twinkle = v));
         this.rows.add(new Slider("Twinkle brightness", 0.0, 1.0, () -> s.twinkleBrightness, v -> s.twinkleBrightness = (float)v, GalaxyScreen::percent));
         this.rows.add(new Dropdown("Star drift", GalaxySettings.STAR_DRIFT, () -> s.starDrift, v -> s.starDrift = v));
      }
      this.rows.add(new Header("Body and other players"));
      this.rows.add(new Toggle("Whole body (F5)", () -> all.wholeBody, v -> all.wholeBody = v));
      this.rows.add(new Toggle("Body outline", () -> all.bodyOutline, v -> all.bodyOutline = v));
      this.rows.add(new Toggle("Effect on cape", () -> all.galaxyCape, v -> all.galaxyCape = v));
      this.rows.add(new Toggle("Show other players' hands", () -> all.showOthers, v -> all.showOthers = v));
      this.rows.add(new WhitelistRow());
   }

   private static String percent(double v) {
      return Math.round(v * 100.0) + "%";
   }

   /** One color of a style, or of the player's own colors past the last style. */
   private static int argb(GalaxySettings s, int style, int which) {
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
      if (this.minecraft.level == null) return "";
      if (!GalaxyHandFeature.INSTANCE.isEnabled()) return "Turn it on to see it on your hand";
      if (this.all.ownItems && this.minecraft.player != null && this.items == this.minecraft.player.getMainHandItem().isEmpty()) {
         return this.items ? "Hold an item to see its look" : "Empty your hand to see its look";
      }
      return this.items ? "Your item changes as you pick" : "Your hand changes as you pick";
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      this.look().copyFrom(GalaxySettings.fresh());
      return true;
   }

   @Override
   protected void save() {
      this.all.save();
      GalaxySync.share();
   }

   @Override
   protected void drawScreenBackground(GuiGraphicsExtractor g) {
      super.drawScreenBackground(g);
      if (this.minecraft.level == null) {
         // Without a world there is no hand to look at, so a drawn one stands beside the panel.
         int h = Math.min(270, this.height * 3 / 4);
         int w = h * 140 / 180;
         HandPreview.hand(g, this.look(), (this.width + this.winX + this.winW - w) / 2, this.height - h, w, h);
      }
   }

   private class WhitelistRow extends Dropdown {
      WhitelistRow() {
         super("Whitelist", () -> GalaxyScreen.this.all.whitelistNames.stream().map(n -> "✕  " + n).toArray(String[]::new), () -> -1, GalaxyWhitelist::remove);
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

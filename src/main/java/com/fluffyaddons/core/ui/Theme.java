package com.fluffyaddons.core.ui;

import com.fluffyaddons.core.JsonConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Menu look, set in the menu's Settings tab. Saved as config/fluffyaddons/menu.json. */
public final class Theme {
   public static final String[] BACKGROUNDS = {"Glass", "Gradient", "Galaxy"};
   public static final int GLASS = 0;
   public static final int GRADIENT = 1;
   public static final int GALAXY = 2;
   public static final int MODERN = 0;
   public static final int BUBBLE = 1;
   public static final int PIXEL = 2;

   /**
    * How a style draws module cards. Colours are ARGB; "on" mixes the body toward the accent (at onAlpha) by onMix.
    * radius and smooth are what picking the style sets; the Corner roundness slider and Smooth edges switch can change them after.
    * outline 0 = none.
    */
   public record StyleDef(String name, int font, int radius, boolean smooth, int body, int bodyHover, float onAlpha, float onMix,
                          int outline, int outlineHover, float outlineOn, boolean glow, boolean bar) {
   }

   public static final StyleDef[] STYLE_DEFS = {
      new StyleDef("Modern", Fonts.SLEEK, 6, true, 0x08E4DCFF, 0x1CE4DCFF, 0.12F, 1.0F, 0, 0, 0.0F, false, false),
      new StyleDef("Bubble", Fonts.SLEEK, 6, true, 0xA0101014, 0xB01A1A22, 0.35F, 0.25F, 0x30FFFFFF, 0x60FFFFFF, 0.85F, true, true),
      new StyleDef("Pixel", Fonts.MINECRAFT, 0, false, 0x66000000, 0x1CE4DCFF, 0.30F, 0.70F, 0x14FFFFFF, 0x30FFFFFF, 0.55F, false, false),
      new StyleDef("Soft", Fonts.SLEEK, 10, true, 0x12FFFFFF, 0x26FFFFFF, 0.24F, 0.80F, 0, 0, 0.0F, false, false)
   };
   public static final String[] STYLES = java.util.Arrays.stream(STYLE_DEFS).map(StyleDef::name).toArray(String[]::new);

   /** Saved fields. */
   public static final class Config {
      public int accent = 17;
      public int style = MODERN;
      /** Settings version for the style list: 0 = saved while there were eight styles. */
      public int styleVersion = 0;
      /** Main menu size, set by dragging its edges (0 = default). */
      public int menuW = 0;
      public int menuH = 0;
      /** Settings panel size, set by dragging its edges (0 = default). */
      public int settingsW = 0;
      public int settingsH = 0;
      /** Settings version for the corner roundness fix: 0 = saved while styles ignored the slider. */
      public int radiusVersion = 0;
      /** Menu font (Fonts index; 0 = match the style). The Minecraft font by default. */
      public int font = Fonts.MINECRAFT;
      /** HUD font (Fonts index; 0 = same as the menu font). */
      public int hudFont = 0;
      /** Settings version for the font defaults: 0 = saved before the Minecraft font became the default, 1 = before the 1.0.04 font list, 2 = before the 1.10.05 font list. */
      public int fontsVersion = 0;
      /** Use the menu font for all game text (chat, HUD, everything). */
      public boolean fontEverywhere = false;
      /** HudStyle index for overlay HUD boxes. */
      public int hudStyle = 0;
      /** When on, every HUD box and bubble uses hudOpacity instead of its own opacity setting. */
      public boolean globalHudOpacity = false;
      public int hudOpacity = 60;
      public int background = GLASS;
      /** Gradient background colours (Palette values). */
      public int gradientTop = 17;
      public int gradientBottom = 0;
      public int opacity = 96;
      public int radius = 6;
      public int dim = 45;
      public boolean animations = true;
      public boolean smooth = true;
      public boolean descriptions = true;
      public boolean categoryCounts = true;
      /** The little symbols next to each category / tab name. */
      public boolean categoryIcons = true;
      /** Where the mod menu was when it closed: it opens there again. */
      public String lastCategory = "";
      public boolean lastOnlyOn = false;
      public int lastScroll = 0;
      /** Id of the module whose settings were open, or "". */
      public String lastModule = "";
      public int lastModuleScroll = 0;
   }

   private static Config config;

   private Theme() {
   }

   public static Config get() {
      if (config == null) {
         config = JsonConfig.load("menu", Config.class, Config::new);
         if (config.fontsVersion < 1) {
            // The Minecraft font is the default now; menus saved on "Match style" (Inter) switch to it once.
            if (config.font == Fonts.MATCH) {
               config.font = Fonts.MINECRAFT;
            }
            config.fontsVersion = 1;
            save();
         }
         if (config.fontsVersion < 2) {
            // 1.0.04 replaced the font list; move saved picks to the same font in the new list, or Minecraft if it was removed.
            config.font = Fonts.migrateV1(config.font);
            config.hudFont = Fonts.migrateV1(config.hudFont);
            config.fontsVersion = 2;
            save();
         }
         if (config.fontsVersion < 3) {
            // 1.10.05 trimmed the font list to the fonts Akame kept.
            config.font = Fonts.migrateV2(config.font);
            config.hudFont = Fonts.migrateV2(config.hudFont);
            config.fontsVersion = 3;
            save();
         }
         if (config.styleVersion < 1) {
            // Neon, Terminal, Minimal and Midnight looked nearly the same as other styles and were removed.
            int[] kept = {0, 1, 2, 1, 2, 3, 0, 1};
            config.style = kept[Math.max(0, Math.min(kept.length - 1, config.style))];
            if (config.style == PIXEL) {
               config.smooth = false; // Pixel used to ignore the Smooth edges switch.
            }
            config.styleVersion = 1;
            save();
         }
         if (config.radiusVersion < 1) {
            // Styles used to override the slider; start from what the style looked like so nothing jumps.
            if (style() >= PIXEL) {
               config.radius = STYLE_DEFS[style()].radius();
            }
            config.radiusVersion = 1;
            save();
         }
      }
      return config;
   }

   public static void save() {
      JsonConfig.save("menu", get());
   }

   public static void reset() {
      Config c = new Config();
      // A reset menu is already up to date: without these the next start would "upgrade" it again.
      c.fontsVersion = 3;
      c.radiusVersion = 1;
      c.styleVersion = 1;
      JsonConfig.assign(get(), c);
   }

   public static int accent() {
      return Palette.argb(get().accent);
   }

   public static int accent(float alpha) {
      return Palette.argb(get().accent, 0.0F, alpha);
   }

   /** Accent mixed toward white, for highlighted text. */
   public static int accentLight() {
      return mix(accent(), 0xFFFFFFFF, 0.55F);
   }

   public static int style() {
      return Math.max(0, Math.min(STYLE_DEFS.length - 1, get().style));
   }

   public static StyleDef styleDef() {
      return STYLE_DEFS[style()];
   }

   /** Corner roundness from the slider in Menu Settings (0 = square corners). */
   public static int radius() {
      return Math.max(0, Math.min(MAX_RADIUS, get().radius));
   }

   public static final int MAX_RADIUS = 14;

   /** Picks a style and moves the roundness slider to that style's own corners. */
   public static void setStyle(int style) {
      Config c = get();
      c.style = style;
      c.radius = STYLE_DEFS[style()].radius();
      c.smooth = STYLE_DEFS[style()].smooth();
   }

   /** Smoothing factor for hover/fade animations this frame (instant when animations are off). */
   public static float lerp(float dt, float speed) {
      return get().animations ? Math.min(1.0F, dt * speed) : 1.0F;
   }

   public static int mix(int a, int b, float t) {
      int r = 0;
      for (int s = 0; s <= 24; s += 8) {
         int ca = a >>> s & 0xFF;
         int cb = b >>> s & 0xFF;
         r |= Math.round(ca + (cb - ca) * t) << s;
      }
      return r;
   }

   private static int withAlpha(int rgb, float a) {
      return Math.round(Math.max(0.0F, Math.min(1.0F, a)) * 255.0F) << 24 | rgb & 0xFFFFFF;
   }

   // ---- Shared surfaces. All of them carry a little of the accent, so every panel in the mod belongs to one family.

   /** Window background, opaque. */
   public static int bg() {
      return mix(0xFF0E0C12, accent(), 0.07F);
   }

   /** Sunken areas (sidebar, text boxes), opaque. */
   public static int sunken() {
      return mix(0xFF0A080D, accent(), 0.05F);
   }

   /** Raised cards and boxes on top of {@link #bg()}, opaque. */
   public static int card() {
      return mix(0xFF17151D, accent(), 0.10F);
   }

   /** A raised card under the mouse, opaque. */
   public static int cardHover() {
      return mix(0xFF1F1C28, accent(), 0.15F);
   }

   /** A side panel inside a window, between {@link #bg()} and {@link #card()}, opaque. */
   public static int side() {
      return mix(bg(), card(), 0.5F);
   }

   /** Hairlines and borders, opaque. */
   public static int line() {
      return mix(0xFF29263A, accent(), 0.12F);
   }

   /** The same colour with this much opacity (0-1). */
   public static int fade(int argb, float a) {
      return withAlpha(argb, a);
   }

   /** Readable text on top of a solid accent fill: white, or near-black on light accents. */
   public static int onAccent() {
      int c = accent();
      float lum = ((c >> 16 & 0xFF) * 0.299F + (c >> 8 & 0xFF) * 0.587F + (c & 0xFF) * 0.114F) / 255.0F;
      return lum > 0.68F ? 0xFF17131F : 0xFFFFFFFF;
   }

   /** A floating box over the game or an inventory: tooltips, side panels, search bars. */
   public static void popup(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      popup(g, x, y, w, h, line());
   }

   public static void popup(GuiGraphicsExtractor g, int x, int y, int w, int h, int border) {
      int r = Math.min(radius(), 8);
      Draw.roundFill(g, x, y, w, h, r, withAlpha(bg(), 0.95F));
      Draw.roundOutline(g, x, y, w, h, r, border);
   }

   /** A button: a quiet tone that brightens under the mouse, solid accent when it's the main one. */
   public static void button(GuiGraphicsExtractor g, int x, int y, int w, int h, float hover, boolean primary) {
      int r = Math.min(radius(), h / 2);
      Draw.roundFill(g, x, y, w, h, r, primary ? mix(accent(), 0xFFFFFFFF, 0.14F * hover) : mix(cardHover(), raised(), hover));
   }

   /** The brightest quiet tone: a button under the mouse. */
   public static int raised() {
      return mix(0xFF2C2838, accent(), 0.18F);
   }

   /** The groove of a switch that's off, a slider or a progress bar. */
   public static int groove() {
      return mix(0xFF332F42, accent(), 0.10F);
   }

   public static final int SWITCH_W = 20;
   public static final int SWITCH_H = 11;

   /** On/off switch; t runs from 0 (off) to 1 (on). The knob is grey while off, so only what's on stands out. */
   public static void toggle(GuiGraphicsExtractor g, int x, int y, float t) {
      int r = Math.min(radius(), 5);
      Draw.roundFill(g, x, y, SWITCH_W, SWITCH_H, r, mix(mix(groove(), 0xFFFFFFFF, 0.08F), accent(), t));
      Draw.roundFill(g, x + 2 + Math.round((SWITCH_W - 11) * FluffyScreen.ease(t)), y + 2, 7, 7, Math.min(r, 3), mix(FluffyScreen.TEXT_DIM, onAccent(), t));
   }

   /** A slider's groove, filled part and knob; frac runs from 0 to 1. */
   public static void slider(GuiGraphicsExtractor g, int x, int y, int w, double frac, float hover) {
      int r = Math.min(radius(), 1);
      int at = (int)Math.round((w - 7) * Math.max(0.0, Math.min(1.0, frac)));
      Draw.roundFill(g, x, y + 2, w, 3, r, groove());
      Draw.roundFill(g, x, y + 2, at + 3, 3, r, accent());
      Draw.roundFill(g, x + at, y, 7, 7, Math.min(radius(), 3), mix(0xFFFFFFFF, accentLight(), hover));
   }

   /** Progress bar, full at frac 1. */
   public static void bar(GuiGraphicsExtractor g, int x, int y, int w, int h, double frac, int color) {
      int r = Math.min(radius(), h / 2);
      Draw.roundFill(g, x, y, w, h, r, groove());
      int fw = (int)Math.round(w * Math.max(0.0, Math.min(1.0, frac)));
      if (fw > 0) {
         Draw.roundFill(g, x, y, Math.max(Math.min(w, h), fw), h, r, color);
      }
   }

   /** Soft shadow around a window: a few fading outlines, so nothing big is drawn twice. */
   public static void shadow(GuiGraphicsExtractor g, int x, int y, int w, int h, int r) {
      for (int i = 1; i <= 4; i++) {
         Draw.roundOutline(g, x - i, y - i + 1, w + 2 * i, h + 2 * i, r + i, (56 - i * 12) << 24);
      }
   }

   /** Fills a window/panel with the chosen background, rounded. */
   public static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      Config c = get();
      int r = radius() + 2;
      float a = c.opacity / 100.0F;
      int base = bg();
      shadow(g, x, y, w, h, r);
      switch (c.background) {
         case GALAXY -> AnimatedBackground.drawIn(g, x, y, w, h, withAlpha(0x000000, Math.min(0.92F, a * 0.85F)));
         case GRADIENT -> Draw.roundGradient(g, x, y, w, h, r, withAlpha(mix(base, Palette.argb(c.gradientTop), 0.55F), a), withAlpha(mix(base, Palette.argb(c.gradientBottom), 0.55F), a));
         default -> Draw.roundFill(g, x, y, w, h, r, withAlpha(base, a));
      }
      Draw.roundOutline(g, x, y, w, h, r, line());
   }

   /** Dims the game behind a menu. */
   public static void dim(GuiGraphicsExtractor g, int w, int h) {
      g.fill(0, 0, w, h, withAlpha(0, get().dim / 100.0F));
   }

   /** Pushes the theme into the shared FluffyScreen colours. Call once per frame. */
   public static void refresh() {
      FluffyScreen.ACCENT = accentLight();
      FluffyScreen.HOVER = accent(0.22F);
      FluffyScreen.ENABLED = accent(0.18F);
   }
}

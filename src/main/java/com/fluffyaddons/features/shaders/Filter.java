package com.fluffyaddons.features.shaders;

/**
 * The filters that can be stacked. The number of each one is its place in this list and is what fx.fsh switches on.
 * A filter that "reads around" looks at pixels beside its own, so it starts a new full-screen pass; the others are
 * only maths on one colour and share a pass.
 */
enum Filter {
   COLOR("Color", false, p("Brightness", -100, 100, 0), p("Contrast", -100, 100, 15), p("Saturation", -100, 100, 20), p("Vibrance", -100, 100, 20)),
   TONE("Exposure and Tone", false, p("Exposure", -100, 100, 10), p("Highlights", -100, 100, 0), p("Shadows", -100, 100, 20), p("Gamma", -100, 100, 0)),
   TEMPERATURE("Temperature", false, p("Warmth", -100, 100, 30), p("Tint", -100, 100, 0)),
   FILMIC("Filmic Curve", false, p("Punch", 0, 100, 60), p("Black level", 0, 100, 10)),
   SPLIT("Split Toning", false, p("Shadow hue", 0, 360, 210), p("Highlight hue", 0, 360, 35), p("Amount", 0, 100, 40)),
   TINT("Color Filter", false, p("Hue", 0, 360, 35), p("Density", 0, 100, 30)),
   MONO("Black and White", false, p("Sepia", 0, 100, 0), p("Contrast", 0, 100, 20)),
   COLORBLIND("Color Blind Help", false, choice("Type", "Protanopia", "Deuteranopia", "Tritanopia")),
   VIGNETTE("Vignette", false, p("Darkness", 0, 100, 50), p("Size", 0, 100, 50), p("Softness", 5, 100, 50)),
   GRAIN("Film Grain", false, p("Amount", 0, 100, 25), p("Grain size", 1, 4, 1)),
   SCANLINES("Scanlines", false, p("Darkness", 0, 100, 30), p("Spacing", 2, 8, 3)),
   POSTERIZE("Posterize", false, p("Color steps", 3, 24, 8)),
   LETTERBOX("Cinema Bars", false, p("Bar height", 1, 25, 10)),
   SHARPEN("Sharpen", true, p("Sharpness", 0, 100, 50), p("Radius", 1, 3, 1)),
   BLOOM("Bloom", true, p("Intensity", 0, 100, 45), p("Only brighter than", 20, 95, 70), p("Spread", 1, 100, 45)),
   SMOOTH("Smooth Edges", true, p("Smoothing", 0, 100, 70)),
   ABERRATION("Chromatic Aberration", true, p("Amount", 0, 100, 30)),
   TILTSHIFT("Tilt Shift", true, p("Focus height", 0, 100, 50), p("Focus size", 5, 80, 30), p("Blur", 1, 100, 50)),
   PIXELATE("Pixelate", true, p("Pixel size", 2, 16, 4));

   /** choices != null: a list to pick from, saved as its index. */
   record Param(String name, int min, int max, int def, String[] choices) {
   }

   final String label;
   final boolean readsAround;
   final Param[] params;

   Filter(String label, boolean readsAround, Param... params) {
      this.label = label;
      this.readsAround = readsAround;
      this.params = params;
   }

   private static Param p(String name, int min, int max, int def) {
      return new Param(name, min, max, def, null);
   }

   private static Param choice(String name, String... choices) {
      return new Param(name, 0, choices.length - 1, 0, choices);
   }

   static Filter byName(String name) {
      for (Filter f : values()) {
         if (f.name().equals(name)) return f;
      }
      return null;
   }
}

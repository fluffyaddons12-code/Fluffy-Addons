package com.fluffyaddons.features.shaders;

import com.fluffyaddons.features.shaders.ShaderConfig.Layer;
import java.util.List;

/** Ready-made stacks to start from. */
final class Looks {
   static final String[] NAMES = {"Vivid", "Cinematic", "Golden Hour", "Cold Night", "Fantasy Glow", "Old Film", "Noir", "Retro"};

   static List<Layer> get(int i) {
      List<Layer> look = switch (i) {
         case 0 -> List.of(new Layer(Filter.COLOR, 2, 12, 20, 35), new Layer(Filter.SHARPEN, 40, 1));
         case 1 -> List.of(new Layer(Filter.FILMIC, 60, 8), new Layer(Filter.SPLIT, 200, 35, 35),
            new Layer(Filter.VIGNETTE, 45, 55, 60), new Layer(Filter.LETTERBOX, 9));
         case 2 -> List.of(new Layer(Filter.BLOOM, 40, 65, 55), new Layer(Filter.TEMPERATURE, 45, 8), new Layer(Filter.COLOR, 0, 8, 10, 25));
         case 3 -> List.of(new Layer(Filter.TEMPERATURE, -45, 0), new Layer(Filter.TONE, -10, 0, 15, 0), new Layer(Filter.VIGNETTE, 45, 45, 65));
         case 4 -> List.of(new Layer(Filter.BLOOM, 50, 68, 70), new Layer(Filter.COLOR, 3, 0, 25, 30));
         case 5 -> List.of(new Layer(Filter.MONO, 75, 25), new Layer(Filter.GRAIN, 40, 2), new Layer(Filter.VIGNETTE, 60, 45, 50));
         case 6 -> List.of(new Layer(Filter.MONO, 0, 55), new Layer(Filter.VIGNETTE, 70, 40, 45), new Layer(Filter.SHARPEN, 35, 1));
         default -> List.of(new Layer(Filter.PIXELATE, 3), new Layer(Filter.POSTERIZE, 8), new Layer(Filter.SCANLINES, 30, 3));
      };
      return ShaderConfig.clean(look);
   }
}

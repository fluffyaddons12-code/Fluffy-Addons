package com.fluffyaddons.features.shaders;

import com.fluffyaddons.core.JsonConfig;
import java.util.ArrayList;
import java.util.List;

/** The filter stack and the saved looks (config/fluffyaddons/shaders.json). */
final class ShaderConfig {
   static final int MAX_LAYERS = 16;
   static final int SLOTS = 3;

   static final class Layer {
      String type;
      boolean on = true;
      /** Whether its sliders are shown in the menu. */
      boolean open = true;
      float strength = 100;
      float[] values;

      Layer() {
      }

      Layer(Filter filter, float... values) {
         this.type = filter.name();
         this.values = new float[filter.params.length];
         for (int i = 0; i < this.values.length; i++) {
            this.values[i] = i < values.length ? values[i] : filter.params[i].def();
         }
      }

      Layer copy() {
         Layer l = new Layer();
         l.type = this.type;
         l.on = this.on;
         l.open = this.open;
         l.strength = this.strength;
         l.values = this.values.clone();
         return l;
      }

      transient Filter filter;
   }

   List<Layer> layers = new ArrayList<>();
   List<List<Layer>> slots = new ArrayList<>();
   int slot;
   int minFps;

   private static ShaderConfig instance;

   static ShaderConfig get() {
      if (instance == null) {
         instance = JsonConfig.load("shaders", ShaderConfig.class, ShaderConfig::new);
         instance.layers = clean(instance.layers);
         if (instance.slots == null) instance.slots = new ArrayList<>();
         while (instance.slots.size() < SLOTS) instance.slots.add(new ArrayList<>());
         instance.slots.replaceAll(ShaderConfig::clean);
      }
      return instance;
   }

   static void save() {
      JsonConfig.save("shaders", get());
   }

   /** Drops filters this version doesn't know and fills in missing values, so a hand-edited file can't break anything. */
   static List<Layer> clean(List<Layer> in) {
      List<Layer> out = new ArrayList<>();
      if (in == null) return out;
      for (Layer l : in) {
         Filter f = l == null ? null : Filter.byName(l.type);
         if (f == null || out.size() >= MAX_LAYERS) continue;
         Layer copy = new Layer(f, l.values == null ? new float[0] : l.values);
         copy.on = l.on;
         copy.open = l.open;
         copy.strength = Math.max(0, Math.min(100, l.strength));
         copy.filter = f;
         out.add(copy);
      }
      return out;
   }
}

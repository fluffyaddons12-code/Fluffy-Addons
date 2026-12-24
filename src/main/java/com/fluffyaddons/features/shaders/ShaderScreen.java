package com.fluffyaddons.features.shaders;

import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.features.shaders.ShaderConfig.Layer;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;

/** The Fluffy Shaders menu: a panel on the right, with the game left clear beside it as a live preview. */
public final class ShaderScreen extends FluffyScreen {
   public ShaderScreen(Screen parent) {
      super("Fluffy Shaders", parent);
   }

   @Override
   protected boolean dockRight() {
      return true;
   }

   @Override
   protected String soundModule() {
      return null;
   }

   @Override
   protected void buildRows() {
      ShaderConfig config = ShaderConfig.get();
      this.rows.add(new Toggle("Enabled", Shaders.INSTANCE::isEnabled, Shaders.INSTANCE::setEnabled));
      this.rows.add(new Note(Shaders.INSTANCE.broken() ? "Your graphics card refused the shader. Restart the game."
         : this.minecraft != null && this.minecraft.level == null ? "Join a world to see the filters."
         : "Hold Space to see the game without filters."));

      this.rows.add(new Header("Add"));
      String[] filters = new String[Filter.values().length + 1];
      filters[0] = config.layers.size() >= ShaderConfig.MAX_LAYERS ? "Stack is full" : "Choose...";
      for (Filter f : Filter.values()) {
         filters[f.ordinal() + 1] = f.label;
      }
      this.rows.add(new Dropdown("Add filter", filters, () -> 0, i -> {
         if (i < 1 || config.layers.size() >= ShaderConfig.MAX_LAYERS) return;
         Layer layer = new Layer(Filter.values()[i - 1]);
         layer.filter = Filter.values()[i - 1];
         config.layers.add(layer);
         Shaders.INSTANCE.setEnabled(true);
         this.later();
      }));
      String[] looks = new String[Looks.NAMES.length + 1];
      looks[0] = "Choose...";
      System.arraycopy(Looks.NAMES, 0, looks, 1, Looks.NAMES.length);
      this.rows.add(new Dropdown("Ready-made look", looks, () -> 0, i -> {
         if (i < 1) return;
         this.use(Looks.get(i - 1));
      }));

      this.rows.add(new Header(config.layers.isEmpty() ? "No filters yet" : "Filters, applied top to bottom"));
      for (Layer layer : config.layers) {
         this.rows.add(new LayerRow(layer));
         if (!layer.open) continue;
         this.rows.add(new Slider("   Strength", 0, 100, 1, () -> layer.strength, v -> layer.strength = (float)v, v -> Math.round(v) + "%"));
         for (int i = 0; i < layer.values.length; i++) {
            Filter.Param p = layer.filter.params[i];
            int at = i;
            if (p.choices() != null) {
               this.rows.add(new Dropdown("   " + p.name(), p.choices(), () -> Math.max(0, Math.min(p.max(), (int)layer.values[at])),
                  v -> layer.values[at] = v));
            } else {
               this.rows.add(new Slider("   " + p.name(), p.min(), p.max(), 1, () -> layer.values[at], v -> layer.values[at] = (float)v,
                  v -> String.valueOf(Math.round(v))));
            }
         }
      }

      this.rows.add(new Header("My looks"));
      this.rows.add(new Dropdown("Slot", new String[] {"Slot 1", "Slot 2", "Slot 3"}, () -> config.slot, i -> config.slot = i));
      this.button("Save this stack to the slot", "Save", () -> {
         config.slots.set(config.slot, copy(config.layers));
         ShaderConfig.save();
      });
      this.button("Load the slot", "Load", () -> {
         List<Layer> saved = config.slots.get(config.slot);
         if (!saved.isEmpty()) this.use(saved);
      });

      this.rows.add(new Header("Performance"));
      this.rows.add(new Slider("Off below this FPS", 0, 120, 5, () -> config.minFps, v -> config.minFps = (int)v,
         v -> v < 1 ? "Never" : Math.round(v) + " FPS"));
   }

   private void button(String label, String value, Runnable run) {
      this.rows.add(new Action(label, run) {
         @Override
         protected String value() {
            return value;
         }
      });
   }

   private void use(List<Layer> look) {
      ShaderConfig config = ShaderConfig.get();
      config.layers.clear();
      config.layers.addAll(copy(look));
      Shaders.INSTANCE.setEnabled(true);
      this.later();
   }

   private static List<Layer> copy(List<Layer> layers) {
      List<Layer> out = new ArrayList<>();
      for (Layer l : layers) {
         Layer c = l.copy();
         c.filter = l.filter;
         out.add(c);
      }
      return out;
   }

   /** The rows can't be rebuilt while one of them is still handling the click. */
   private void later() {
      this.dirty = true;
   }

   private boolean dirty;

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
      if (this.dirty) {
         this.dirty = false;
         this.rebuild();
      }
      super.extractRenderState(g, mx, my, partialTick);
   }

   @Override
   protected void drawScreenBackground(GuiGraphicsExtractor g) {
      // Nothing over the game, so the colours you see are the real ones. Without a world there is only the menu.
      if (this.minecraft.level == null) Theme.dim(g, this.width, this.height);
   }

   @Override
   public boolean keyPressed(KeyEvent e) {
      if (e.key() == InputConstants.KEY_SPACE && this.listening == null) {
         Shaders.INSTANCE.compare = true;
         return true;
      }
      return super.keyPressed(e);
   }

   @Override
   public boolean keyReleased(KeyEvent e) {
      if (e.key() == InputConstants.KEY_SPACE) Shaders.INSTANCE.compare = false;
      return super.keyReleased(e);
   }

   @Override
   public void removed() {
      Shaders.INSTANCE.compare = false;
      ShaderConfig.save();
      super.removed();
   }

   @Override
   protected void save() {
      ShaderConfig.save();
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      ShaderConfig config = ShaderConfig.get();
      config.layers.clear();
      config.minFps = 0;
      return true;
   }

   /** A filter's name with its on switch and the buttons that move or remove it. */
   private final class LayerRow extends Row {
      private static final int BUTTON = 16;
      private final Layer layer;

      LayerRow(Layer layer) {
         super(layer.filter.label);
         this.layer = layer;
      }

      @Override
      protected String value() {
         return "";
      }

      @Override
      protected boolean enabled() {
         return this.layer.on;
      }

      @Override
      protected void draw(GuiGraphicsExtractor g) {
         this.drawBack(g);
         var font = ShaderScreen.this.font;
         int ty = this.textY();
         Theme.toggle(g, this.x + 7, this.y + (this.h - Theme.SWITCH_H) / 2, this.layer.on ? 1 : 0);
         String name = (this.layer.open ? "▾ " : "▸ ") + this.label;
         int left = this.x + 7 + Theme.SWITCH_W + 6;
         Fonts.text(g, font, fit(font, name, this.x + this.w - 3 * BUTTON - 8 - left), left, ty, this.layer.on ? TEXT : TEXT_MUTED, false);
         String[] buttons = {"↑", "↓", "✕"};
         for (int i = 0; i < 3; i++) {
            int bx = this.x + this.w - 4 - (3 - i) * BUTTON;
            Fonts.text(g, font, buttons[i], bx + (BUTTON - Fonts.width(font, buttons[i])) / 2, ty, TEXT_DIM, false);
         }
      }

      @Override
      protected void click(double mx, double my) {
         List<Layer> layers = ShaderConfig.get().layers;
         int at = layers.indexOf(this.layer);
         int fromRight = this.x + this.w - 4 - (int)mx;
         if (mx < this.x + 7 + Theme.SWITCH_W + 3) {
            this.layer.on = !this.layer.on;
         } else if (fromRight >= 3 * BUTTON) {
            this.layer.open = !this.layer.open;
            ShaderScreen.this.later();
         } else if (fromRight < BUTTON) {
            layers.remove(at);
            ShaderScreen.this.later();
         } else {
            int to = at + (fromRight < 2 * BUTTON ? 1 : -1);
            if (to >= 0 && to < layers.size()) {
               layers.set(at, layers.get(to));
               layers.set(to, this.layer);
               ShaderScreen.this.later();
            }
         }
      }
   }

   private final class Note extends Row {
      Note(String text) {
         super(text);
         this.h = 14;
      }

      @Override
      protected String value() {
         return "";
      }

      @Override
      protected boolean grouped() {
         return false;
      }

      @Override
      protected void tickHover(boolean hover) {
      }

      @Override
      protected void draw(GuiGraphicsExtractor g) {
         var font = ShaderScreen.this.font;
         Fonts.text(g, font, fit(font, this.label, this.w - 4), this.x + 2, this.textY(), TEXT_MUTED, false);
      }
   }
}

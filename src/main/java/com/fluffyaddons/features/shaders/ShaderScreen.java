package com.fluffyaddons.features.shaders;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.PixelIcons;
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
      if (Shaders.INSTANCE.broken()) {
         this.rows.add(new Note("Your graphics card refused the shader. Restart the game."));
      }
      this.rows.add(new Tiles("Ready looks", 4, 0.56F, () -> Looks.NAMES, () -> this.look, i -> {
         this.use(Looks.get(i));
         this.look = i;
      }, (g, i, x, y, w, h) -> com.fluffyaddons.core.ui.Thumbs.draw(g, "look " + i, x, y, w, h, () -> LookThumb.paint(i))));

      this.rows.add(new Header(config.layers.isEmpty() ? "Your filters (none yet)" : "Your filters, top to bottom"));
      for (Layer layer : config.layers) {
         this.rows.add(new LayerRow(layer));
         if (!layer.open) continue;
         List<Row> params = new ArrayList<>();
         params.add(new Slider("Strength", 0, 100, 1, () -> layer.strength, v -> layer.strength = (float)v, v -> Math.round(v) + "%"));
         for (int i = 0; i < layer.values.length; i++) {
            Filter.Param p = layer.filter.params[i];
            int at = i;
            if (p.choices() != null) {
               this.rows.add(new Dropdown(p.name(), p.choices(), () -> Math.max(0, Math.min(p.max(), (int)layer.values[at])),
                  v -> layer.values[at] = v));
            } else {
               params.add(new Slider(p.name(), p.min(), p.max(), 1, () -> layer.values[at], v -> layer.values[at] = (float)v,
                  v -> String.valueOf(Math.round(v))));
            }
         }
         for (int i = 0; i < params.size(); i += 2) {
            this.rows.add(i + 1 < params.size() ? new Group(List.of(params.get(i), params.get(i + 1))) : params.get(i));
         }
      }
      String[] filters = new String[Filter.values().length];
      for (Filter f : Filter.values()) {
         filters[f.ordinal()] = f.label;
      }
      boolean full = config.layers.size() >= ShaderConfig.MAX_LAYERS;
      this.rows.add(new Dropdown("Add a filter", filters, () -> -1, i -> {
         if (config.layers.size() >= ShaderConfig.MAX_LAYERS) return;
         Layer layer = new Layer(Filter.values()[i]);
         layer.filter = Filter.values()[i];
         config.layers.add(layer);
         Shaders.INSTANCE.setEnabled(true);
         this.look = -1;
         this.rebuildSoon();
      }) {
         @Override
         protected String current() {
            return full ? "No room for more" : "Pick one";
         }
      });

      this.rows.add(new Header("My looks"));
      this.rows.add(new Dropdown("Slot", new String[] {"Slot 1", "Slot 2", "Slot 3"}, () -> config.slot, i -> {
         config.slot = i;
         this.rebuildSoon();
      }));
      this.button("Save these filters as slot " + (config.slot + 1), "Save", () -> {
         config.slots.set(config.slot, copy(config.layers));
         ShaderConfig.save();
         this.rebuildSoon();
      });
      if (!config.slots.get(config.slot).isEmpty()) {
         this.button("Use slot " + (config.slot + 1), "Load", () -> this.use(config.slots.get(config.slot)));
      }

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
      this.look = -1;
      this.rebuildSoon();
   }

   /** The ready look picked last, while nothing else changed the filters. */
   private int look = -1;

   @Override
   protected String chip() {
      return this.minecraft.level == null ? "Join a world to see the filters" : "Hold Space to see the game without filters";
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
      private static final int BUTTON = 14;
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
      protected void draw(GuiGraphicsExtractor g) {
         var font = ShaderScreen.this.font;
         int r = Math.min(Theme.radius(), 6);
         Draw.roundFill(g, this.x + 4, this.y + 1, this.w - 8, this.h - 2, r, Theme.mix(Theme.card(), Theme.cardHover(), this.layer.open ? 1.0F : this.hoverAnim));
         int right = this.x + this.w - 10;
         Theme.toggle(g, right - Theme.SWITCH_W, this.y + (this.h - Theme.SWITCH_H) / 2, this.layer.on ? 1 : 0);
         PixelIcons[] icons = {PixelIcons.UP, PixelIcons.DOWN, PixelIcons.X};
         for (int i = 0; i < 3; i++) {
            icons[i].centered(g, this.buttonX(i), this.y, BUTTON, this.h, TEXT_DIM);
         }
         (this.layer.open ? PixelIcons.DOWN : PixelIcons.NEXT).centered(g, this.x + 8, this.y, 10, this.h, TEXT_DIM);
         int left = this.x + 21;
         Fonts.text(g, font, fit(font, this.label, this.buttonX(0) - 2 - left), left, this.textY(), this.layer.on ? TEXT : TEXT_MUTED, false);
      }

      private int buttonX(int i) {
         return this.x + this.w - 10 - Theme.SWITCH_W - 4 - (3 - i) * BUTTON;
      }

      @Override
      protected void click(double mx, double my) {
         List<Layer> layers = ShaderConfig.get().layers;
         int at = layers.indexOf(this.layer);
         int button = mx < this.buttonX(0) ? -1 : (int)(mx - this.buttonX(0)) / BUTTON;
         if (button >= 3) {
            this.layer.on = !this.layer.on;
         } else if (button < 0) {
            this.layer.open = !this.layer.open;
         } else if (button == 2) {
            layers.remove(at);
         } else {
            int to = at + (button == 0 ? -1 : 1);
            if (to >= 0 && to < layers.size()) {
               layers.set(at, layers.get(to));
               layers.set(to, this.layer);
            }
         }
         ShaderScreen.this.look = button < 0 ? ShaderScreen.this.look : -1;
         ShaderScreen.this.rebuildSoon();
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

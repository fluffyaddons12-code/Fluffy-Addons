package com.fluffyaddons.features.pictures;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.HudEditorScreen;
import com.fluffyaddons.core.hud.HudLayout;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.PosElement;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Guard;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** GIF HUD: up to five of your own pictures or GIFs, anywhere on screen. */
public final class GifHud extends Feature {
   public static final GifHud INSTANCE = new GifHud();
   private static final int SLOTS = 5;
   private static final String[] NAMES = {"Picture 1", "Picture 2", "Picture 3", "Picture 4", "Picture 5"};
   private int editing;
   private final PosElement[] elements = new PosElement[SLOTS];

   private GifHud() {
      super("gifhud", "GIF HUD", "Your own pictures and GIFs anywhere on screen; move and resize them in Edit GUI", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "◩";
   }

   public static final class Item {
      public String file = "";
      public HudPos pos = new HudPos(0.5F, 0.5F);
      /** Width on screen before the Edit GUI's scale. */
      public int size = 64;
      public int opacity = 100;
      public int speed = 100;
      public boolean mirror = false;
      public boolean border = false;
   }

   public static final class Cfg {
      private static Cfg instance;
      public Item[] items = defaults();

      private static Item[] defaults() {
         Item[] out = new Item[SLOTS];
         for (int i = 0; i < SLOTS; i++) {
            out[i] = new Item();
            out[i].pos = home(i);
         }
         return out;
      }

      static Cfg get() {
         if (instance == null) {
            instance = JsonConfig.load("gifhud", Cfg.class, Cfg::new);
         }
         return instance;
      }

      void save() {
         JsonConfig.save("gifhud", this);
      }
   }

   private static HudPos home(int i) {
      return new HudPos(0.08F + i * 0.18F, 0.45F);
   }

   @Override
   public void init() {
      Pictures.start();
      for (int i = 0; i < SLOTS; i++) {
         int n = i;
         this.elements[i] = new PosElement("GIF HUD " + (i + 1), () -> Cfg.get().items[n].pos, home(i),
            () -> Cfg.get().items[n].size, () -> height(Cfg.get().items[n]), g -> draw(g, Cfg.get().items[n]),
            () -> Cfg.get().save(), () -> this.isEnabled() && !Cfg.get().items[n].file.isEmpty());
         HudLayout.register(this.elements[i]);
      }
      Guard.hudAfter(VanillaHudElements.OVERLAY_MESSAGE, FluffyAddons.id("gifhud"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || mc.player == null || mc.gui.screen() instanceof HudEditorScreen) {
            return;
         }
         int w = mc.getWindow().getGuiScaledWidth();
         int h = mc.getWindow().getGuiScaledHeight();
         for (int i = 0; i < SLOTS; i++) {
            Item item = Cfg.get().items[i];
            if (item.file.isEmpty()) {
               continue;
            }
            g.pose().pushMatrix();
            g.pose().translate(this.elements[i].x(w, h), this.elements[i].y(w, h));
            g.pose().scale(item.pos.scale, item.pos.scale);
            draw(g, item);
            g.pose().popMatrix();
         }
      });
   }

   private static int height(Item item) {
      Pictures.Picture p = Pictures.get(item.file, 0);
      return p == null || !p.ready() ? item.size : Math.max(1, Math.round(item.size * (float)p.height() / p.width()));
   }

   private static void draw(GuiGraphicsExtractor g, Item item) {
      Look l = new Look();
      l.fit = 1;
      l.opacity = item.opacity;
      l.speed = item.speed;
      l.flipX = item.mirror;
      int h = height(item);
      if (l.draw(g, item.file, 0, 0, item.size, h, 1.0F) && item.border) {
         g.outline(-1, -1, item.size + 2, h + 2, 0xFF000000);
      }
   }

   private Item item() {
      return Cfg.get().items[this.editing];
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      this.editing = 0;
      return new OptsScreen(parent, this, s -> {
         s.dropdown("Editing", () -> NAMES, () -> this.editing, v -> this.editing = v)
            .dropdown("Picture", Pictures::choices, () -> Pictures.choiceOf(this.item().file), v -> this.item().file = Pictures.choice(v))
            .button("Add a picture or GIF", "Browse", () -> {
               Item target = this.item();
               Pictures.add(f -> target.file = f);
            })
            .button("Your pictures folder", "Open folder", Pictures::openFolder)
            .slider("Size", 16, 320, 4, () -> this.item().size, v -> this.item().size = (int)Math.round(v), v -> Math.round(v) + " px")
            .slider("Opacity", 10, 100, 5, () -> this.item().opacity, v -> this.item().opacity = (int)Math.round(v), Look::percent)
            .slider("GIF speed", 0, 300, 10, () -> this.item().speed, v -> this.item().speed = (int)Math.round(v), v -> v <= 0 ? "Paused" : Look.percent(v))
            .toggle("Mirror", () -> this.item().mirror, v -> this.item().mirror = v)
            .toggle("Border", () -> this.item().border, v -> this.item().border = v);
         Look.quality(s);
      }).onSave(() -> Cfg.get().save()).onReset(() -> JsonConfig.assign(Cfg.get(), new Cfg()));
   }
}

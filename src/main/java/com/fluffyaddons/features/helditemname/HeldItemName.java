package com.fluffyaddons.features.helditemname;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.HudEditorScreen;
import com.fluffyaddons.core.hud.HudLayout;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.PosElement;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Held Item Name: the item name Minecraft shows above the hotbar, as a HUD you can move and resize. The game still
 * decides the text and the fade; only the place where it is drawn changes (see HeldItemNameMixin).
 */
public final class HeldItemName extends Feature {
   public static final HeldItemName INSTANCE = new HeldItemName();
   /** Box in Edit GUI. Fixed, so names of any length line up with the same spot. */
   private static final int WIDTH = 100;
   private static final int HEIGHT = 9;
   private static final Component SAMPLE = Component.literal("§6Aspect of the End");

   private HeldItemName() {
      super("held_item_name", "Held Item Name", "Move and resize the item name that shows above your hotbar when you switch items", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "✎";
   }

   /** Saved HUD position. */
   public static final class Cfg {
      private static Cfg instance;
      public HudPos pos = defaults();

      static Cfg get() {
         if (instance == null) instance = JsonConfig.load("held_item_name", Cfg.class, Cfg::new);
         return instance;
      }

      void save() {
         JsonConfig.save("held_item_name", this);
      }
   }

   /** Minecraft's own spot: centred, 59 pixels above the bottom. */
   private static HudPos defaults() {
      HudPos p = new HudPos(0.4F, 0.8F);
      p.ax = 1;
      p.ox = -WIDTH / 2.0F;
      p.ay = 2;
      p.oy = 59 - HEIGHT;
      p.ew = WIDTH;
      p.eh = HEIGHT;
      return p;
   }

   @Override
   public void init() {
      HudLayout.register(new PosElement("Held Item Name", () -> Cfg.get().pos, defaults(), () -> WIDTH, () -> HEIGHT, g -> {
         Font f = Minecraft.getInstance().font;
         g.text(f, SAMPLE, Math.round(offset(Cfg.get().pos, f.width(SAMPLE))), 0, 0xFFFFFFFF, true);
      }, () -> Cfg.get().save(), this::isEnabled));
   }

   /** Where a name starts inside the box: at the left or right edge when the HUD sits on that side, else centred. */
   private static float offset(HudPos p, int width) {
      return p.ax == 0 ? 0.0F : p.ax == 2 ? WIDTH - width : (WIDTH - width) / 2.0F;
   }

   public static boolean alwaysShow() {
      return INSTANCE.isEnabled() && Opts.b("held_item_name", "always", false);
   }

   /** Moves the drawing to the HUD's place, for a name drawn at (0, 0). False while Edit GUI shows its sample instead. */
   public static boolean place(GuiGraphicsExtractor g, int width) {
      if (Minecraft.getInstance().gui.screen() instanceof HudEditorScreen) {
         return false;
      }
      HudPos p = Cfg.get().pos;
      int w = g.guiWidth();
      float x = p.x(w) + offset(p, width) * p.scale;
      x = Math.max(0.0F, Math.min(x, w - width * p.scale));
      g.pose().translate((float)Math.floor(x), p.y(g.guiHeight()));
      g.pose().scale(p.scale, p.scale);
      return true;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("always", "Keep showing while you hold the item", false));
   }
}

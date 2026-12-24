package com.fluffyaddons.features.pictures;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.features.custominventory.CustomInventory;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.inventory.Slot;

/** Inventory Backgrounds: your own picture or GIF as the panel of your inventory and other menus. */
public final class InventoryBackgrounds extends Feature {
   public static final InventoryBackgrounds INSTANCE = new InventoryBackgrounds();
   private int editing;

   private InventoryBackgrounds() {
      super("inventorybackgrounds", "Inventory Backgrounds", "Your own picture or GIF behind your inventory, chests and SkyBlock menus", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "▤";
   }

   public static final class Cfg {
      private static Cfg instance;
      public Look inventory = new Look();
      public Look menus = new Look();
      public boolean menusOn = true;
      public boolean menusSame = true;
      public int slotShade = 45;
      public boolean outline = true;

      static Cfg get() {
         if (instance == null) {
            instance = JsonConfig.load("inventorybackgrounds", Cfg.class, Cfg::new);
         }
         return instance;
      }

      void save() {
         JsonConfig.save("inventorybackgrounds", this);
      }
   }

   @Override
   public void init() {
      Pictures.start();
   }

   private static Look look(Screen s) {
      Cfg c = Cfg.get();
      if (s instanceof InventoryScreen) {
         return c.inventory;
      }
      return !c.menusOn ? null : c.menusSame ? c.inventory : c.menus;
   }

   /** True when this screen's vanilla panel is replaced. Not while the picture is still loading. */
   public boolean active(Screen s) {
      if (!this.isEnabled() || !(s instanceof AbstractContainerScreen<?>) || s instanceof CreativeModeInventoryScreen) {
         return false;
      }
      Look l = look(s);
      if (l == null) {
         return false;
      }
      Pictures.Picture p = Pictures.get(l.file, l.blur);
      return p != null && p.ready();
   }

   public void draw(AbstractContainerScreen<?> s, GuiGraphicsExtractor g) {
      Cfg c = Cfg.get();
      Look l = look(s);
      int x = s.leftPos;
      int y = s.topPos;
      int w = s.imageWidth;
      int h = s.imageHeight;
      l.draw(g, l.file, x, y, w, h, 1.0F);
      if (c.outline) {
         Draw.roundOutline(g, x - 1, y - 1, w + 2, h + 2, 2, 0xC0000000);
      }
      int shade = Math.round(c.slotShade * 2.55F) << 24;
      if (s instanceof InventoryScreen) {
         // Behind your character, where vanilla's black box is.
         g.fill(x + 26, y + 8, x + 75, y + 78, shade);
      }
      for (Slot slot : s.getMenu().slots) {
         if (slot.isActive()) {
            int sx = x + slot.x - 1;
            int sy = y + slot.y - 1;
            g.fill(sx, sy, sx + 18, sy + 18, shade);
            g.outline(sx, sy, 18, 18, 0x30FFFFFF);
         }
      }
   }

   /** Vanilla's dark grey titles can't be read on a picture. */
   public static boolean lightLabels() {
      net.minecraft.client.gui.screens.Screen s = net.minecraft.client.Minecraft.getInstance().gui.screen();
      return INSTANCE.active(s) && !CustomInventory.takenOver(s);
   }

   private Look editing() {
      return this.editing == 0 ? Cfg.get().inventory : Cfg.get().menus;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return this.settings(parent, 0);
   }

   Screen settings(Screen parent, int which) {
      this.editing = which;
      return new BackgroundScreen(parent, this, 4 + which, () -> which == 1 && Cfg.get().menusSame ? Cfg.get().inventory : this.editing(), () -> {
         if (which == 1) {
            Cfg.get().menusSame = false;
         }
      }, s -> {
         if (which == 1) {
            s.toggle("Show it in chests and menus", () -> Cfg.get().menusOn, v -> Cfg.get().menusOn = v)
               .toggle("Same picture as my inventory", () -> Cfg.get().menusSame, v -> Cfg.get().menusSame = v);
         }
         s.slider("Slot darkness", 0, 90, 5, () -> Cfg.get().slotShade, v -> Cfg.get().slotShade = (int)Math.round(v), Look::percent)
            .toggle("Outline", () -> Cfg.get().outline, v -> Cfg.get().outline = v);
         Look.rows(s, this::editing);
         Look.quality(s);
      }).onSave(() -> Cfg.get().save()).onReset(() -> JsonConfig.assign(Cfg.get(), new Cfg()));
   }
}

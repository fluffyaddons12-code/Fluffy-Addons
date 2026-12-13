package com.fluffyaddons.features.commissionhighlight;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.render.Gui2D;
import com.fluffyaddons.core.ui.Colors;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Skyblock;
import java.util.Locale;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;

/**
 * Highlights commissions that are ready to claim in the Royal Pigeon / Commissions menu and the Emissaries' menus:
 * any commission item whose lore says COMPLETED or "Click to claim".
 */
public final class CommissionHighlight extends Feature {
   public static final CommissionHighlight INSTANCE = new CommissionHighlight();
   static final String[] STYLES = {"Filled", "Outline", "Filled + Outline"};

   private CommissionHighlight() {
      super("commissionhighlight", "Completed Commissions", "Highlights finished commissions in the Royal Pigeon and Emissary menus", Category.MINING, false);
   }

   @Override
   public String icon() {
      return "✔";
   }

   @Override
   public int iconColor() {
      return 0xFF55FF55;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   @Override
   public void init() {
      Config.get();
      ContainerHooks.SLOT_PRE.add((screen, g, slot) -> {
         if (!this.isEnabled() || slot.container == net.minecraft.client.Minecraft.getInstance().player.getInventory()) {
            return;
         }
         ItemStack stack = slot.getItem();
         if (stack.isEmpty() || !commissionMenu(screen) || !completed(stack)) {
            return;
         }
         Config c = Config.get();
         int rgb = Colors.argb(c.color) & 0xFFFFFF;
         int a = Math.round(Math.max(0, Math.min(100, c.opacity)) * 2.55F);
         int x = slot.x;
         int y = slot.y;
         if (c.style != 1) {
            g.fill(x, y, x + 16, y + 16, a << 24 | rgb);
         }
         if (c.style != 0) {
            Gui2D.border(g, x, y, 16, 16, 0xFF000000 | rgb);
         }
      });
   }

   /** The Royal Pigeon "Commissions" menu, or an Emissary's menu. */
   private static boolean commissionMenu(AbstractContainerScreen<?> screen) {
      String title = Skyblock.strip(screen.getTitle().getString()).toLowerCase(Locale.ROOT);
      return title.contains("commission") || title.contains("emissary");
   }

   private static boolean completed(ItemStack stack) {
      String name = Skyblock.strip(stack.getHoverName().getString()).toLowerCase(Locale.ROOT);
      if (name.contains("milestone") || name.contains("filter") || name.contains("close") || name.contains("go back")) {
         return false;
      }
      for (String line : ItemData.lore(stack)) {
         String l = Skyblock.strip(line).toLowerCase(Locale.ROOT).trim();
         if (l.equals("completed") || l.startsWith("completed!") || l.contains("click to claim")) {
            return true;
         }
      }
      return false;
   }

   public static final class Config {
      private static Config instance;
      public int color = Colors.GREEN;
      public int opacity = 45;
      public int style = 2;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("commissionhighlight", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("commissionhighlight", this);
      }
   }

   static final class SettingsScreen extends FluffyScreen {
      SettingsScreen(Screen parent) {
         super("Completed Commissions", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("Highlight"));
         this.rows.add(new Dropdown("Style", STYLES, () -> c.style, v -> c.style = v));
         this.rows.add(new ColorPicker("Colour", () -> c.color, v -> c.color = v));
         this.rows.add(new Slider("Opacity", 0.0, 100.0, 5.0, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         JsonConfig.assign(Config.get(), new Config());
         this.rebuild();
         return true;
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}

package com.fluffyaddons.features.equipment;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.Theme;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Equipment Display: shows your SkyBlock equipment (necklace, cloak, belt, gloves) beside your inventory. */
public final class EquipmentDisplay extends Feature {
   public static final EquipmentDisplay INSTANCE = new EquipmentDisplay();
   private final ItemStack[] items = {ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY};
   private boolean loaded;

   public static final class Cfg {
      public List<String> items = new ArrayList<>();
   }

   private EquipmentDisplay() {
      super("equipmentdisplay", "Equipment Display", "Shows your equipped necklace, cloak, belt and gloves next to your inventory (click them to open your stats menu)", Category.INVENTORY, false);
   }

   @Override
   public String icon() {
      return "⛨";
   }

   /** The equipment seen last (four stacks, empty when unknown). */
   public ItemStack[] worn() {
      this.load();
      return items;
   }

   private void load() {
      if (loaded) return;
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null) return;
      loaded = true;
      try {
         Cfg c = JsonConfig.load("equipmentdisplay", Cfg.class, Cfg::new);
         var ops = mc.level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
         for (int i = 0; i < 4 && i < c.items.size(); i++) {
            items[i] = ItemStack.OPTIONAL_CODEC.parse(ops, JsonParser.parseString(c.items.get(i))).result().orElse(ItemStack.EMPTY);
         }
      } catch (Throwable ignored) {
      }
   }

   private void save() {
      try {
         Minecraft mc = Minecraft.getInstance();
         var ops = mc.level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
         Cfg c = new Cfg();
         for (ItemStack st : items) {
            c.items.add(ItemStack.OPTIONAL_CODEC.encodeStart(ops, st).result().map(Object::toString).orElse("{}"));
         }
         JsonConfig.save("equipmentdisplay", c);
      } catch (Throwable ignored) {
      }
   }

   private static final String[][] TYPES = {{"NECKLACE"}, {"CLOAK"}, {"BELT"}, {"GLOVES", "BRACELET"}};

   private static int typeOf(ItemStack st) {
      var lore = st.get(net.minecraft.core.component.DataComponents.LORE);
      if (lore == null) return -1;
      var lines = lore.lines();
      for (int k = lines.size() - 1; k >= Math.max(0, lines.size() - 3); k--) {
         String l = lines.get(k).getString().toUpperCase();
         for (int t = 0; t < 4; t++) for (String w : TYPES[t]) if (l.endsWith(w) || l.contains(" " + w + " ")) return t;
      }
      return -1;
   }

   @Override
   public void init() {
      com.fluffyaddons.core.util.ScreenLayer.LAYERS.add((screen, g, mx, my) -> {
         if (!(screen instanceof InventoryScreen inv) || !this.isEnabled()) return;
         load();
         int x = inv.leftPos - 24;
         int y = inv.topPos + 6;
         Theme.panel(g, x, y, 22, 4 * 18 + 4);
         ItemStack hover = null;
         for (int i = 0; i < 4; i++) {
            int sx = x + 3, sy = y + 2 + i * 18;
            g.fill(sx, sy, sx + 16, sy + 16, 0x55000000);
            if (!items[i].isEmpty()) {
               g.item(items[i], sx, sy);
               if (mx >= sx && mx < sx + 16 && my >= sy && my < sy + 16) hover = items[i];
            }
         }
         if (hover != null) {
            List<ClientTooltipComponent> lines = new ArrayList<>();
            for (Component line : net.minecraft.client.gui.screens.Screen.getTooltipFromItem(Minecraft.getInstance(), hover)) {
               lines.add(ClientTooltipComponent.create(line.getVisualOrderText()));
            }
            g.nextStratum();
            g.tooltip(Minecraft.getInstance().font, lines, mx, my, DefaultTooltipPositioner.INSTANCE, null, true);
         }
      });
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (!(screen instanceof AbstractContainerScreen<?> cs)) return;
         if (screen instanceof InventoryScreen inv) {
            net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseClick(screen).register((s, e) -> {
               if (!this.isEnabled() || com.fluffyaddons.core.util.Keys.button(e) != 0) return true;
               int x = inv.leftPos - 24, y = inv.topPos + 6;
               if (e.x() < x || e.x() >= x + 22 || e.y() < y || e.y() >= y + 76) return true;
               if (mc.getConnection() != null) mc.getConnection().sendCommand("equipment");
               return false;
            });
            return;
         }
         // Learn the equipment from Hypixel's "Your Equipment and Stats" menu.
         ScreenEvents.afterExtract(screen).register((s, g, mx, my, d) -> {
            if (!this.isEnabled() || !cs.getTitle().getString().contains("Your Equipment")) return;
            var slots = cs.getMenu().slots;
            if (slots.size() <= 37) return;
            load();
            // Find each piece by its type line (NECKLACE/CLOAK/BELT/GLOVES or BRACELET) instead of trusting fixed
            // slots: Hypixel puts toggles (dyes) and glass panes in that column too.
            ItemStack[] found = {ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY};
            int limit = Math.min(54, slots.size() - 36); // chest part only, not the player inventory
            for (int idx = 0; idx < limit; idx++) {
               ItemStack st = slots.get(idx).getItem();
               if (st.isEmpty()) continue;
               int t = typeOf(st);
               if (t >= 0 && found[t].isEmpty()) found[t] = st;
            }
            if (slots.get(limit - 1).getItem().isEmpty()) return; // Hypixel hasn't filled the menu yet
            boolean changed = false;
            for (int i = 0; i < 4; i++) {
               ItemStack st = found[i];
               if (!ItemStack.matches(st, items[i])) {
                  items[i] = st.copy();
                  changed = true;
               }
            }
            if (changed) save();
         });
      });
   }
}

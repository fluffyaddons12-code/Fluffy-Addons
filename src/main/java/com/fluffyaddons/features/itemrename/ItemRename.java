package com.fluffyaddons.features.itemrename;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ItemData;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;

/** Item Rename + Custom Dyes: client-side names and leather colours for your items, by item UUID. Only you see them. */
public final class ItemRename extends Feature {
   public static final ItemRename INSTANCE = new ItemRename();
   private int tick;

   private ItemRename() {
      super("itemrename", "Item Rename & Dyes", "Rename items and dye leather armour, only on your screen. Hold the item: /itemrename <name> (& colour codes), /itemrename reset, /itemdye <#hex>, /itemdye reset", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "✎";
   }

   /** Saved names and colours by SkyBlock item UUID. */
   public static final class Cfg {
      private static Cfg instance;
      public Map<String, String> names = new HashMap<>();
      public Map<String, Integer> dyes = new HashMap<>();

      static Cfg get() {
         if (instance == null) instance = JsonConfig.load("itemrename", Cfg.class, Cfg::new);
         return instance;
      }

      void save() {
         JsonConfig.save("itemrename", this);
      }
   }

   private static String heldUuid() {
      var p = Minecraft.getInstance().player;
      if (p == null) return null;
      String u = ItemData.uuid(p.getMainHandItem());
      if (u == null || u.isBlank()) {
         Chat.mod("§cHold a SkyBlock item that has a UUID (most gear does).");
         return null;
      }
      return u;
   }

   private static void apply(ItemStack st) {
      if (st.isEmpty()) return;
      String u = ItemData.uuid(st);
      if (u == null || u.isBlank()) return;
      Cfg c = Cfg.get();
      String n = c.names.get(u);
      if (n != null) {
         Component want = Component.literal("§r" + n.replace('&', '§'));
         Component has = st.get(DataComponents.CUSTOM_NAME);
         if (has == null || !has.getString().equals(want.getString())) st.set(DataComponents.CUSTOM_NAME, want);
      }
      Integer d = c.dyes.get(u);
      if (d != null) {
         DyedItemColor has = st.get(DataComponents.DYED_COLOR);
         if (has == null || has.rgb() != d) st.set(DataComponents.DYED_COLOR, new DyedItemColor(d));
      }
   }

   @Override
   public void init() {
      ClientCommandRegistrationCallback.EVENT.register((disp, c) -> {
         disp.register(ClientCommands.literal("itemrename")
            .then(ClientCommands.literal("reset").executes(ctx -> {
               String u = heldUuid();
               if (u == null) return 0;
               Cfg.get().names.remove(u);
               Cfg.get().save();
               Chat.mod("§aName reset. §7The real name comes back when the item updates (reopen a menu or swap world).");
               return 1;
            }))
            .then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(ctx -> {
               String u = heldUuid();
               if (u == null) return 0;
               String n = StringArgumentType.getString(ctx, "name");
               Cfg.get().names.put(u, n);
               Cfg.get().save();
               Chat.mod("§aRenamed to §r" + n.replace('&', '§') + (this.isEnabled() ? "" : " §7(turn on Item Rename & Dyes to see it)"));
               return 1;
            })));
         disp.register(ClientCommands.literal("itemdye")
            .then(ClientCommands.literal("reset").executes(ctx -> {
               String u = heldUuid();
               if (u == null) return 0;
               Cfg.get().dyes.remove(u);
               Cfg.get().save();
               Chat.mod("§aDye reset. §7The real colour comes back when the item updates.");
               return 1;
            }))
            .then(ClientCommands.argument("hex", StringArgumentType.word()).executes(ctx -> {
               String u = heldUuid();
               if (u == null) return 0;
               String h = StringArgumentType.getString(ctx, "hex").replace("#", "");
               int rgb;
               try {
                  rgb = Integer.parseInt(h, 16) & 0xFFFFFF;
               } catch (NumberFormatException ex) {
                  Chat.mod("§cUse a hex colour, like §f/itemdye #ff66cc");
                  return 0;
               }
               Cfg.get().dyes.put(u, rgb);
               Cfg.get().save();
               Chat.mod("§aDyed §7#" + String.format("%06x", rgb) + " §7(leather items only)");
               return 1;
            })));
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (!this.isEnabled() || mc.player == null || ++this.tick % 5 != 0) return;
         Cfg c = Cfg.get();
         if (c.names.isEmpty() && c.dyes.isEmpty()) return;
         try {
            var inv = mc.player.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) apply(inv.getItem(i));
            if (mc.gui.screen() instanceof AbstractContainerScreen<?> cs) {
               for (Slot s : cs.getMenu().slots) apply(s.getItem());
            }
         } catch (Throwable ignored) {
         }
      });
   }
}

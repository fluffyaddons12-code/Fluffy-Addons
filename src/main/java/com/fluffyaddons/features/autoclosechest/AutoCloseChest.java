package com.fluffyaddons.features.autoclosechest;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.PacketHooks;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.inventory.MenuType;

/**
 * Auto Close Chest: while clearing a dungeon, a secret chest is answered with "closed" before its menu is ever shown.
 * The server has already counted the secret by then.
 */
public final class AutoCloseChest extends Feature {
   public static final AutoCloseChest INSTANCE = new AutoCloseChest();
   private static final List<MenuType<?>> CHEST_ROWS = List.of(MenuType.GENERIC_9x1, MenuType.GENERIC_9x2, MenuType.GENERIC_9x3,
      MenuType.GENERIC_9x4, MenuType.GENERIC_9x5, MenuType.GENERIC_9x6);

   private AutoCloseChest() {
      super("autoclosechest", "Auto Close Chest", "Closes dungeon secret chests as soon as they open", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "▣";
   }

   @Override
   public int iconColor() {
      return 0xFFC8A165;
   }

   @Override
   public void init() {
      PacketHooks.register(this::dropped);
   }

   private boolean dropped(Packet<?> packet) {
      if (packet instanceof ClientboundOpenScreenPacket menu && this.isEnabled() && Dungeon.inClear() && isPlainChest(menu)) {
         ClientPacketListener server = Minecraft.getInstance().getConnection();
         if (server != null) {
            server.send(new ServerboundContainerClosePacket(menu.getContainerId()));
            return true;
         }
      }
      return false;
   }

   /** SkyBlock's own menus use the same chest types, but only a block's menu has one of the game's names. */
   private static boolean isPlainChest(ClientboundOpenScreenPacket menu) {
      return switch (menu.getTitle().getString().trim()) {
         case "Chest", "Large Chest", "Trapped Chest" -> CHEST_ROWS.contains(menu.getType());
         default -> false;
      };
   }
}

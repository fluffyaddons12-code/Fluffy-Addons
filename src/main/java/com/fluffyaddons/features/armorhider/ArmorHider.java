package com.fluffyaddons.features.armorhider;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.item.ItemStack;

/** Hides armor on your own player and/or other players. Client-side only. */
public final class ArmorHider extends Feature {
   public static final ArmorHider INSTANCE = new ArmorHider();

   private ArmorHider() {
      super("armor_hider", "Armor Hider", "Hide your armor, specific pieces, or other players' armor", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "⛨";
   }

   @Override
   public int iconColor() {
      return 0xFFB8C4D6;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new ArmorHiderScreen(parent);
   }

   @Override
   public void init() {
      ArmorHiderConfig.get();
   }

   /** Called after a player's render state is filled in: blanks the hidden armor slots. */
   public static void apply(Avatar avatar, AvatarRenderState state) {
      if (!INSTANCE.isEnabled()) {
         return;
      }
      ArmorHiderConfig c = ArmorHiderConfig.get();
      boolean self = avatar == Minecraft.getInstance().player;
      if (self ? !c.self : !c.others || avatar.getUUID().version() != 4) {
         return;
      }
      if (c.helmet) {
         state.headEquipment = ItemStack.EMPTY;
         state.headItem.clear();
         state.wornHeadType = null;
      }
      if (c.chestplate) {
         state.chestEquipment = ItemStack.EMPTY;
      }
      if (c.leggings) {
         state.legsEquipment = ItemStack.EMPTY;
      }
      if (c.boots) {
         state.feetEquipment = ItemStack.EMPTY;
      }
   }
}

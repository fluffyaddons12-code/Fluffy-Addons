package com.fluffyaddons.features.wardrobekeys;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.util.ContainerHooks;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.ContainerInput;
import org.lwjgl.glfw.GLFW;

/** Wardrobe Keys: in the Wardrobe, keys 1 to 9 equip that wardrobe slot. Opening keys live in Command Keybinds. */
public final class WardrobeKeys extends Feature {
   public static final WardrobeKeys INSTANCE = new WardrobeKeys();

   private WardrobeKeys() {
      super("wardrobekeys", "Wardrobe Keys", "In the Wardrobe, press 1-9 to equip that slot", Category.INVENTORY, false);
   }

   @Override
   public String icon() {
      return "⚙";
   }

   @Override
   public void init() {
      ContainerHooks.KEYS.add((screen, e) -> {
         if (!this.isEnabled() || !screen.getTitle().getString().startsWith("Wardrobe")) return false;
         int k = e.key();
         if (k < GLFW.GLFW_KEY_1 || k > GLFW.GLFW_KEY_9) return false; // keys 1..9
         Minecraft mc = Minecraft.getInstance();
         int slot = 36 + (k - GLFW.GLFW_KEY_1);
         if (mc.gameMode == null || mc.player == null || screen.getMenu().slots.size() <= slot) return false;
         mc.gameMode.handleContainerInput(screen.getMenu().containerId, slot, 0, ContainerInput.PICKUP, mc.player);
         return true;
      });
   }
}

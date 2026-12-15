package com.fluffyaddons.features.fullinv;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.util.Skyblock;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/** Full Inventory Warning: a big "Inventory Full!" and a sound when your last free slot fills up. */
public final class FullInventory extends Feature {
   public static final FullInventory INSTANCE = new FullInventory();
   private boolean full;
   private long shownAt;

   private FullInventory() {
      super("fullinventory", "Full Inventory Warning", "Warns you with a title and a sound when your inventory fills up", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "▣";
   }

   @Override
   public int iconColor() {
      return 0xFFFF5555;
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (!this.isEnabled() || mc.player == null || mc.player.tickCount % 10 != 0 || !Skyblock.inSkyblock()) return;
         var inv = mc.player.getInventory();
         boolean nowFull = true;
         for (int i = 0; i < 36; i++) {
            if (inv.getItem(i).isEmpty()) {
               nowFull = false;
               break;
            }
         }
         if (nowFull && !this.full) {
            this.shownAt = System.currentTimeMillis();
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 0.5F, 1.0F));
         }
         this.full = nowFull;
      });
      HudElementRegistry.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, FluffyAddons.id("fullinventory"), (g, d) -> {
         if (!this.isEnabled() || !this.full || System.currentTimeMillis() - this.shownAt > 3000L) return;
         Minecraft mc = Minecraft.getInstance();
         String s = "§c§lInventory Full!";
         int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
         g.pose().pushMatrix();
         g.pose().translate(w / 2.0F, h / 3.0F);
         g.pose().scale(2.5F, 2.5F);
         g.text(mc.font, s, -mc.font.width(s) / 2, 0, 0xFFFFFFFF, true);
         g.pose().popMatrix();
      });
   }
}

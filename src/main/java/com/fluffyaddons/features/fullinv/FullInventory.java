package com.fluffyaddons.features.fullinv;

import com.fluffyaddons.core.util.ModSounds;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Guard;
import net.minecraft.client.gui.screens.Screen;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.util.Skyblock;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;

/** Full Inventory Warning: a big "Inventory Full!" and a sound when your last free slot fills up. */
public final class FullInventory extends Feature {
   public static final FullInventory INSTANCE = new FullInventory();
   private boolean full;
   private long shownAt;

   private FullInventory() {
      super("fullinventory", "Full Inventory Warning", "Warns you with a title and a sound when your inventory fills up", Category.ALERTS, false);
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
      Guard.endTick(mc -> {
         if (!this.isEnabled() || mc.player == null || mc.player.tickCount % 10 != 0 || (Opts.b("fullinventory", "sbonly", true) && !Skyblock.inSkyblock())) return;
         var inv = mc.player.getInventory();
         boolean nowFull = true;
         for (int i = 0; i < 36; i++) {
            if (inv.getItem(i).isEmpty()) {
               nowFull = false;
               break;
            }
         }
         // The inventory arrives a moment after a warp, so an already full one must not warn again.
         if (mc.player.tickCount < 60) {
            if (nowFull) this.full = true;
            return;
         }
         if (nowFull && !this.full) {
            this.shownAt = System.currentTimeMillis();
            if (Opts.b("fullinventory", "sound", true)) ModSounds.play("fullinventory", SoundEvents.NOTE_BLOCK_PLING.value(), 0.5F, 1.0F);
         }
         this.full = nowFull;
      });
      Guard.hudAfter(VanillaHudElements.OVERLAY_MESSAGE, FluffyAddons.id("fullinventory"), (g, d) -> {
         if (!this.isEnabled() || !this.full || System.currentTimeMillis() - this.shownAt > (long)(Opts.n("fullinventory", "secs", 3) * 1000)) return;
         Minecraft mc = Minecraft.getInstance();
         String s = "§c§lInventory Full!";
         int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
         g.pose().pushMatrix();
         g.pose().translate(w / 2.0F, h / 3.0F);
         float sc = (float)Opts.n("fullinventory", "scale", 2.5);
         g.pose().scale(sc, sc);
         g.text(mc.font, s, -mc.font.width(s) / 2, 0, 0xFFFFFFFF, true);
         g.pose().popMatrix();
      });
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("sound", "Play sound", true).slider("secs", "Show for", 1, 10, 0.5, 3, v -> v + "s").slider("scale", "Text size", 1, 4, 0.1, 2.5, v -> String.format(java.util.Locale.ROOT, "%.1fx", v)).toggle("sbonly", "SkyBlock only", true));
   }
}

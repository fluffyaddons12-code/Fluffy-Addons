package com.fluffyaddons.features.mirrorverse;

import com.fluffyaddons.core.util.ModSounds;
import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.PacketHooks;
import com.fluffyaddons.core.util.Skyblock;
import java.util.Locale;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.sounds.SoundEvents;

/**
 * Mirrorverse helper (Rift): in the Dance Room, shows the current move (Move / Stand / Sneak / Jump / Punch) big in
 * the middle of the screen in its own colour with a tick sound, so you can react on time.
 */
public final class Mirrorverse extends Feature {
   public static final Mirrorverse INSTANCE = new Mirrorverse();
   private static final String[] MOVES = {"move", "stand", "sneak", "jump", "punch"};
   private static final String[] COLORS = {"§a", "§e", "§b", "§d", "§c"};
   private String move = "";
   private long at;

   private Mirrorverse() {
      super("mirrorverse", "Mirrorverse Helper", "Shows the Dance Room moves big and clear in the Rift's Mirrorverse", Category.RIFT, false);
   }

   @Override
   public net.minecraft.client.gui.screens.Screen createSettingsScreen(net.minecraft.client.gui.screens.Screen parent) {
      return new com.fluffyaddons.core.opts.OptsScreen(parent, this, s -> {
      });
   }

   @Override
   public String icon() {
      return "♫";
   }

   @Override
   public int iconColor() {
      return 0xFFFF77FF;
   }

   private void onTitle(String raw) {
      if (!Skyblock.area().contains("Mirrorverse") && !Skyblock.area().contains("Dance")) return;
      String t = Skyblock.strip(raw).trim().toLowerCase(Locale.ROOT);
      StringBuilder out = new StringBuilder();
      for (int i = 0; i < MOVES.length; i++) {
         if (t.contains(MOVES[i])) {
            if (out.length() > 0) out.append(" §7+ ");
            out.append(COLORS[i]).append("§l").append(MOVES[i].toUpperCase(Locale.ROOT));
         }
      }
      if (out.length() == 0) return;
      this.move = out.toString();
      this.at = System.currentTimeMillis();
      ModSounds.play("mirrorverse", SoundEvents.NOTE_BLOCK_HAT.value(), 1.2F, 0.8F);
   }

   @Override
   public void init() {
      PacketHooks.register(packet -> {
         if (!this.isEnabled()) return false;
         if (packet instanceof ClientboundSetTitleTextPacket p) this.onTitle(p.text().getString());
         else if (packet instanceof ClientboundSetSubtitleTextPacket p) this.onTitle(p.text().getString());
         return false;
      });
      Guard.hudAfter(VanillaHudElements.OVERLAY_MESSAGE, FluffyAddons.id("mirrorverse"), (g, d) -> {
         if (!this.isEnabled() || this.move.isEmpty() || System.currentTimeMillis() - this.at > 2000L) return;
         Minecraft mc = Minecraft.getInstance();
         int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
         g.pose().pushMatrix();
         g.pose().translate(w / 2.0F, h / 2.0F + 20);
         g.pose().scale(3.0F, 3.0F);
         g.text(mc.font, this.move, -mc.font.width(this.move) / 2, 0, 0xFFFFFFFF, true);
         g.pose().popMatrix();
      });
   }
}

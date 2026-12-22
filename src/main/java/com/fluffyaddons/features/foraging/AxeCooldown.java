package com.fluffyaddons.features.foraging;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Skyblock;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;

/** Axe Cooldown: when you can throw your Treecapitator (or any other Throwing Axe) again. */
public final class AxeCooldown extends Feature {
   public static final AxeCooldown INSTANCE = new AxeCooldown();
   private static final String ID = "axecooldown";
   private static final Pattern COOLDOWN = Pattern.compile("Cooldown: ([\\d.]+)s");
   private ItemStack read = ItemStack.EMPTY;
   /** Cooldown of the held axe in ms, 0 when it can't be thrown. */
   private long cooldown;
   private long readyAt;
   private boolean dinged = true;

   private AxeCooldown() {
      super(ID, "Axe Cooldown", "Shows when you can throw your Treecapitator or other throwing axe again", Category.FORAGING, false);
   }

   @Override
   public String icon() {
      return "⛏";
   }

   @Override
   public void init() {
      UseItemCallback.EVENT.register((player, level, hand) -> {
         this.used();
         return InteractionResult.PASS;
      });
      UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
         this.used();
         return InteractionResult.PASS;
      });
      Forest.hud(this, "Axe Cooldown", 0.52F, 0.53F, preview -> {
         if (preview) return List.of("§2Axe: §e0.6s");
         if (this.held() == 0L || !(Forest.trees() || Forest.on("Park"))) return List.of();
         long left = this.readyAt - System.currentTimeMillis();
         if (left <= 0L) {
            if (!this.dinged) {
               this.dinged = true;
               if (Opts.b(ID, "sound", false)) Forest.ding(ID, 1.6F);
            }
            return Opts.b(ID, "ready", true) ? List.of("§2Axe: §aReady") : List.of();
         }
         return List.of(String.format(Locale.ROOT, "§2Axe: §e%.1fs", left / 1000.0));
      });
   }

   /** Cooldown from the held item's lore; the lore is only read again when the item changes. */
   private long held() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null) return 0L;
      ItemStack s = mc.player.getMainHandItem();
      if (s == this.read) return this.cooldown;
      this.read = s;
      this.cooldown = 0L;
      boolean axe = false;
      for (String raw : ItemData.lore(s)) {
         String l = Skyblock.strip(raw);
         if (l.contains("Ability: Throwing Axe")) axe = true;
         Matcher m = axe ? COOLDOWN.matcher(l) : null;
         if (m != null && m.find()) {
            this.cooldown = Math.round(Double.parseDouble(m.group(1)) * 1000.0);
            break;
         }
      }
      return this.cooldown;
   }

   private void used() {
      if (!this.isEnabled() || !Minecraft.getInstance().isSameThread()) return;
      long now = System.currentTimeMillis();
      if (now < this.readyAt || !(Forest.trees() || Forest.on("Park"))) return;
      long cd = this.held();
      if (cd == 0L) return;
      this.readyAt = now + Math.round(cd * (1.0 - Opts.n(ID, "attribute", 0) / 100.0));
      this.dinged = false;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("ready", "Show when it's ready", true)
         .toggle("sound", "Sound when it's ready", false)
         .slider("attribute", "Your Axe Cooldown attribute", 0, 10, 1, 0, v -> v == 0 ? "None" : "Level " + Math.round(v)));
   }
}

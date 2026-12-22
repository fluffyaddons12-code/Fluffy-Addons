package com.fluffyaddons.features.foraging;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.ui.HudMessage;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Skyblock;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Huntaxe Lock: a single right click no longer opens the Huntaxe's weapon menu; double click or hold to open it. */
public final class HuntaxeLock extends Feature {
   public static final HuntaxeLock INSTANCE = new HuntaxeLock();
   private static final String ID = "huntaxelock";
   private ItemStack read = ItemStack.EMPTY;
   private boolean huntaxe;
   private long openUntil;

   private HuntaxeLock() {
      super(ID, "Huntaxe Lock", "Stops a stray right click from opening your Huntaxe's menu: double click or hold to open it", Category.FORAGING, false);
   }

   @Override
   public String icon() {
      return "⚔";
   }

   @Override
   public void init() {
      UseItemCallback.EVENT.register((player, level, hand) -> level.isClientSide() ? this.use(player) : InteractionResult.PASS);
      UseBlockCallback.EVENT.register((player, level, hand, hit) -> level.isClientSide() ? this.use(player) : InteractionResult.PASS);
   }

   private InteractionResult use(Player player) {
      if (player != Minecraft.getInstance().player || !this.isEnabled() || !this.holding(player)) return InteractionResult.PASS;
      long now = System.currentTimeMillis();
      boolean blocked = now > this.openUntil;
      this.openUntil = now + Math.round(Opts.n(ID, "window", 0.5) * 1000.0);
      if (!blocked) return InteractionResult.PASS;
      if (Opts.b(ID, "message", true)) HudMessage.show("§eRight click again to open the Huntaxe", 1000L);
      return InteractionResult.FAIL;
   }

   private boolean holding(Player player) {
      ItemStack s = player.getMainHandItem();
      if (s != this.read) {
         this.read = s;
         this.huntaxe = false;
         if (s.is(Items.GOLDEN_AXE)) {
            for (String l : ItemData.lore(s)) this.huntaxe |= Skyblock.strip(l).contains("Ability: Absorptio");
         }
      }
      return this.huntaxe;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.slider("window", "Time for the second click", 0.3, 1.5, 0.1, 0.5, v -> String.format(java.util.Locale.ROOT, "%.1fs", v))
         .toggle("message", "Say when a click was blocked", true));
   }
}

package com.fluffyaddons.features.tunnelmaps;

import com.mojang.blaze3d.platform.InputConstants;
import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.hud.HudLayout;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.ItemData;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tunnel Maps: Glacite Tunnels navigation. Open your inventory to pick a destination and follow the path.
 */
public final class TunnelMapsFeature extends Feature {
   public static final TunnelMapsFeature INSTANCE = new TunnelMapsFeature();
   public static final Logger LOGGER = LoggerFactory.getLogger("Fluffy-Addons/Tunnel Maps");

   private final TunnelList list = new TunnelList();
   private KeyMapping campfire, nextSpot, menu;
   private boolean attackWasDown, openMenu;

   private TunnelMapsFeature() {
      super("tunnelmaps", "Tunnel Maps", "Glacite Tunnels paths: pick a destination in your inventory", Category.MINING, true);
   }

   private static KeyMapping key(String name) {
      return KeyMappingHelper.registerKeyMapping(
         new KeyMapping("key.fluffyaddons.tunnelmaps." + name, InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), FluffyAddons.KEY_CATEGORY));
   }

   @Override
   public void init() {
      TunnelMapsConfig.get();
      TunnelGuide.load();
      this.list.register();
      HudLayout.register(this.list);
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         this.list.watch(screen);
         CommissionLinks.watch(screen);
      });
      this.campfire = key("campfire");
      this.nextSpot = key("next_spot");
      this.menu = key("menu");
      Guard.endTick(this::tick);
      Guard.collectSubmits(RouteDraw::draw);
      ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
         if (this.isEnabled()) CommissionLinks.tooltip(stack, lines);
      });
      ClientCommandRegistrationCallback.EVENT.register((d, ctx) -> d.register(ClientCommands.literal("tunnelmaps").executes(c -> {
         this.openMenu = true;
         return 1;
      })));
   }

   private void tick(Minecraft mc) {
      TunnelGuide.tick(mc);
      boolean playing = mc.gui.screen() == null;
      boolean usable = playing && TunnelGuide.active();
      while (this.campfire.consumeClick()) {
         if (usable) TunnelGuide.campfireKey();
      }
      while (this.nextSpot.consumeClick()) {
         if (usable) TunnelGuide.nextSpot();
      }
      boolean attack = mc.options.keyAttack.isDown();
      if (attack && !this.attackWasDown && usable && TunnelMapsConfig.get().leftClickPigeon
         && ItemData.id(mc.player.getMainHandItem()).equals("ROYAL_PIGEON")) TunnelGuide.nextSpot();
      this.attackWasDown = attack;
      while (this.menu.consumeClick()) this.openMenu = true;
      if (this.openMenu && playing) {
         this.openMenu = false;
         mc.gui.setScreen(new TunnelMapsScreen(null));
      }
   }

   @Override
   public String icon() {
      return "⛏";
   }

   @Override
   public int iconColor() {
      return 0xFF7FE3F0;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new TunnelMapsScreen(parent);
   }
}

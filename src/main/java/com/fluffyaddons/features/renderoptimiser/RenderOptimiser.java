package com.fluffyaddons.features.renderoptimiser;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.util.PacketHooks;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.features.bobber.HideBobbers;
import com.fluffyaddons.features.tunnelmaps.Area;
import com.mojang.authlib.properties.Property;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;

/**
 * Render Optimiser: switches for things the game draws that you may not want to see, from text shadows and fog to
 * lightning, particles and the extra heads that follow dungeon healers. The mixins of the same name ask here.
 */
public final class RenderOptimiser extends Feature {
   public static final RenderOptimiser INSTANCE = new RenderOptimiser();

   private enum Clutter {
      NONE, SOUL_WEAVER, FAIRY, ORB
   }

   /** Skins (the last part of their textures.minecraft.net address) of the heads that belong to a healer. */
   private static final Map<String, Clutter> SKINS = Map.of(
      "2f24ed6875304fa4a1f0c785b2cb6a6a72563e9f3e24ea55e18178452119aa66", Clutter.SOUL_WEAVER,
      "2eedcffc6a11a3834a28849cc316af7a2752a376d536cf84039cf79108b167ae", Clutter.FAIRY,
      "5ee4bb4821d0f5ed865c21090a80b5ee7d52268476ee25d389710f7cc9f110d6", Clutter.ORB,
      "1578b4af3fdd9151b850b13c67c4580224c7f60052713f2d151f7c15dc0d7b34", Clutter.ORB,
      "ab86da2e243c05dc0898b0cc5d3e64877173177e0a2394425cec100259cb4526", Clutter.ORB);
   /** Encoded skin to what it is, so that each skin is only decoded once. */
   private static final Map<String, Clutter> KNOWN = new HashMap<>();

   private RenderOptimiser() {
      super("renderoptimiser", "Render Optimiser", "Text shadow, fog, full bright, and hide particles, fire, blindness, inventory potion effects and dungeon clutter", Category.VISUAL, false);
   }

   @Override
   public void init() {
      RenderOptimiserConfig.get();
      PacketHooks.register(packet -> this.isEnabled() && drops(packet));
   }

   @Override
   public String icon() {
      return "⚡";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD866;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new RenderOptimiserScreen(parent);
   }

   public static RenderOptimiserConfig c() {
      return RenderOptimiserConfig.get();
   }

   /** Whether an option counts: it is on, and so is the module. */
   public static boolean should(boolean option) {
      return option && INSTANCE.isEnabled();
   }

   // ---------------------------------------------------------------- where you are, by the sidebar

   private enum Place {
      ELSEWHERE, GARDEN, DUNGEON;

      private static Place now = ELSEWHERE;
      private static long readAt;

      static Place get() {
         long time = System.currentTimeMillis();
         if (time - readAt >= 1000L) {
            readAt = time;
            now = read();
         }
         return now;
      }

      private static Place read() {
         Place found = ELSEWHERE;
         try {
            for (String raw : Area.sidebarLines()) {
               String line = Area.plain(raw);
               if (line.contains("The Garden") || line.contains("Plot -")) return GARDEN;
               if (line.contains("The Catacombs")) found = DUNGEON;
            }
         } catch (RuntimeException e) {
            return ELSEWHERE;
         }
         return found;
      }
   }

   // ---------------------------------------------------------------- what to leave out

   public static boolean hides(ParticleOptions particle) {
      if (!INSTANCE.isEnabled()) return false;
      RenderOptimiserConfig c = c();
      if (c.hidePotionBubbles && particle.getType() == ParticleTypes.ENTITY_EFFECT) return true;
      // In the Garden they lead you to pests.
      return c.hideParticles && Place.get() != Place.GARDEN;
   }

   /** Whether text gets its shadow. {@code asked} is what the game wanted. */
   public static boolean textShadow(boolean asked) {
      if (!INSTANCE.isEnabled()) return asked;
      RenderOptimiserConfig c = c();
      boolean always = c.containerTextShadow && Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen;
      return always || asked && !c.disableTextShadow;
   }

   private static boolean drops(Packet<?> packet) {
      RenderOptimiserConfig c = c();
      return switch (packet) {
         case ClientboundAddEntityPacket spawn when c.hideFallingBlocks || c.hideLightning -> switch (EntityType.getKey(spawn.getType()).getPath()) {
            case "falling_block" -> c.hideFallingBlocks;
            case "lightning_bolt" -> c.hideLightning;
            default -> false;
         };
         case ClientboundUpdateMobEffectPacket effect when c.hideBlindness -> {
            LocalPlayer me = Minecraft.getInstance().player;
            yield me != null && me.getId() == effect.getEntityId() && effect.getEffect().equals(MobEffects.BLINDNESS);
         }
         //#if MC >= 26.3
         //$$ case ClientboundLevelParticlesPacket cloud -> hides(cloud.particle());
         //#else
         case ClientboundLevelParticlesPacket cloud -> hides(cloud.getParticle());
         //#endif
         default -> false;
      };
   }

   /** Whether an entity isn't drawn. Asked for every entity in every frame, so the cheap questions come first. */
   public static boolean hides(Entity entity) {
      if (HideBobbers.hide(entity)) return true;
      if (!(entity instanceof ArmorStand stand) || !INSTANCE.isEnabled()) return false;
      RenderOptimiserConfig c = c();
      if (!(c.hideHealerOrbs || c.hideHealerFairy || c.hideSoulWeaver)) return false;
      if (Place.get() != Place.DUNGEON) return false;
      if (c.hideHealerFairy && clutter(stand.getItemBySlot(EquipmentSlot.MAINHAND)) == Clutter.FAIRY) return true;
      return switch (clutter(stand.getItemBySlot(EquipmentSlot.HEAD))) {
         case ORB -> c.hideHealerOrbs;
         case SOUL_WEAVER -> c.hideSoulWeaver;
         default -> false;
      } || c.hideHealerOrbs && isOrbName(PlainText.of(stand.getName()));
   }

   private static boolean isOrbName(String name) {
      return name.startsWith("DAMAGE") || name.startsWith("DEFENSE") || name.startsWith("ABILITY DAMAGE");
   }

   private static Clutter clutter(ItemStack head) {
      ResolvableProfile owner = head.get(DataComponents.PROFILE);
      if (owner == null) return Clutter.NONE;
      for (Property skin : owner.partialProfile().properties().get("textures")) return KNOWN.computeIfAbsent(skin.value(), RenderOptimiser::recognise);
      return Clutter.NONE;
   }

   private static Clutter recognise(String encoded) {
      try {
         String skin = new String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8);
         for (Map.Entry<String, Clutter> known : SKINS.entrySet()) {
            if (skin.contains(known.getKey())) return known.getValue();
         }
      } catch (IllegalArgumentException e) {
         // not a skin
      }
      return Clutter.NONE;
   }
}

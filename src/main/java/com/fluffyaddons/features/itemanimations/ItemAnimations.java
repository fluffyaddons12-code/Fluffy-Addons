package com.fluffyaddons.features.itemanimations;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.util.Guard;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.EmptyMapItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.phys.Vec3;

/**
 * Item Animations: puts the held item somewhere else, turns and sizes it, and plays swings at another speed. Only what
 * you see changes. Maps are always left alone, since they have to stay readable.
 * The game's own swing can't be slowed, so this keeps a second one next to it: one for you, counted in ticks, and one
 * for each other player whose swing was seen to start.
 */
public final class ItemAnimations extends Feature {
   public static final ItemAnimations INSTANCE = new ItemAnimations();

   private ItemAnimations() {
      super("itemanimations", "Item Animations", "Move, rotate and scale your held item and change the swing", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "⚔";
   }

   @Override
   public int iconColor() {
      return 0xFF9AD0FF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new ItemAnimationsScreen(parent);
   }

   @Override
   public void init() {
      ItemAnimationsConfig.get();
      Guard.endTick(mc -> {
         if (mc.player != null) mine.tick();
      });
   }

   @Override
   protected void onToggle(boolean enabled) {
      mine.age = Swing.NONE;
      others.clear();
   }

   private static ItemAnimationsConfig c() {
      return ItemAnimationsConfig.get();
   }

   private static LocalPlayer player() {
      return Minecraft.getInstance().player;
   }

   public static boolean active() {
      return INSTANCE.isEnabled() && player() != null;
   }

   public static boolean isMap(ItemStack stack) {
      return stack.has(DataComponents.MAP_ID) || stack.getItem() instanceof MapItem || stack.getItem() instanceof EmptyMapItem;
   }

   // ---------------------------------------------------------------- your own swing

   /** Your swing. It is {@code age} ticks old, and drawn between where it was last tick and where it is now. */
   private static final class Swing {
      static final int NONE = -2;
      /** Begun, but not a tick old. */
      static final int NEW = -1;
      int age = NONE;
      float last;
      float now;

      void tick() {
         int length = swingTicks();
         if (this.age != NONE && ++this.age * speed() >= length) this.age = NONE;
         this.last = this.now;
         this.now = this.age == NONE ? 0.0F : (float)(this.age * speed()) / length;
      }

      /** From one swing into the next the count falls back to 0, but the arm keeps going forward. */
      float at(float partialTick) {
         float step = this.now - this.last;
         return this.last + (step < 0.0F ? step + 1.0F : step) * partialTick;
      }
   }

   private static final Swing mine = new Swing();

   /** Slider steps double or halve the speed. */
   private static double speed() {
      return Math.pow(2.0, c().swingSpeed);
   }

   /** How long the game would let a swing take: 6 ticks, less with Haste, more with Mining Fatigue. */
   private static int swingTicks() {
      LocalPlayer me = player();
      if (me == null || c().ignoreEffects) return 6;
      // Haste VI and up would leave nothing.
      if (MobEffectUtil.hasDigSpeed(me)) return Math.max(1, 5 - MobEffectUtil.getDigSpeedAmplification(me));
      MobEffectInstance fatigue = me.getEffect(MobEffects.MINING_FATIGUE);
      return fatigue == null ? 6 : 8 + 2 * fatigue.getAmplifier();
   }

   /** You swung. False when the module is off, or the swing on screen isn't half done: the game doesn't restart those either. */
   public static boolean startSwing() {
      if (!active() || mine.age >= 0 && mine.age * speed() < swingTicks() / 2) return false;
      mine.age = Swing.NEW;
      return true;
   }

   /** Whether your swing is still to be drawn, the tick that eases it back included. */
   public static boolean isSwinging() {
      return active() && !c().noSwing && (mine.age != Swing.NONE || mine.last > 0.0F);
   }

   public static float firstPersonSwing(float vanilla, InteractionHand hand, float partialTick) {
      if (!active() || isMap(player().getItemInHand(hand == null ? InteractionHand.MAIN_HAND : hand))) return vanilla;
      return c().noSwing ? 0.0F : mine.at(partialTick);
   }

   // ---------------------------------------------------------------- swings of others

   /** Another player's swing, played at our speed from the moment it was seen. */
   private static final class Slowed {
      final double since;
      /** Where the game had it in the last frame. */
      float vanilla;

      Slowed(double since) {
         this.since = since;
      }

      float at(double time) {
         return (float)((time - this.since) * speed() / swingTicks());
      }
   }

   private static final Map<Integer, Slowed> others = new HashMap<>();

   private static boolean changes(int playerId) {
      return active() && (player().getId() == playerId ? c().thirdPerson : c().otherPlayers);
   }

   public static boolean isSlowed(int playerId) {
      return others.containsKey(playerId) && changes(playerId);
   }

   public static float thirdPersonSwing(float vanilla, int playerId) {
      if (!changes(playerId)) return vanilla;
      if (c().noSwing) return 0.0F;
      Minecraft mc = Minecraft.getInstance();
      float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      if (player().getId() == playerId) return mine.at(partialTick);
      if (c().swingSpeed == 0.0F) {
         others.remove(playerId);
         return vanilla;
      }
      double time = mc.level.getGameTime() + partialTick;
      Slowed swing = others.get(playerId);
      boolean began = vanilla > 0.0F && (swing == null || swing.vanilla <= 0.0F || vanilla < swing.vanilla);
      if (began && (swing == null || swing.at(time) >= 0.5F)) others.put(playerId, swing = new Slowed(time));
      if (swing == null) return vanilla;
      swing.vanilla = vanilla;
      float at = swing.at(time);
      if (at < 1.0F) return Math.max(0.0F, at);
      others.remove(playerId);
      return 0.0F;
   }

   // ---------------------------------------------------------------- how the item is held

   public static boolean steadyHands() {
      return c().noHandMovement && active();
   }

   /** Whether this hand's item is never lowered. */
   public static boolean staysUp(HumanoidArm arm) {
      return c().noReequipReset && active() && !isMap(player().getItemHeldByArm(arm));
   }

   public static boolean swapsAtOnce(ItemStack before, ItemStack after) {
      return c().noReequipReset && active() && !isMap(before) && !isMap(after);
   }

   /** Whether the dip after an attack is left out: it doesn't fit a swing that is still, gone or at another speed. */
   public static boolean ignoresCharge(LocalPlayer me) {
      ItemAnimationsConfig c = c();
      return (c.noReequipReset || c.swingInPlace || c.noSwing || c.swingSpeed != 0.0F) && active() && !isMap(me.getMainHandItem());
   }

   public static boolean swingsInPlace(HumanoidArm arm) {
      return c().swingInPlace && active() && !isMap(player().getItemHeldByArm(arm));
   }

   /** Turns the item, then moves it along its own sides. */
   public static void place(PoseStack pose, ItemStack held) {
      if (!active() || isMap(held)) return;
      ItemAnimationsConfig c = c();
      if (c.pitch != 0.0F) pose.mulPose(Axis.XP.rotationDegrees(c.pitch));
      if (c.yaw != 0.0F) pose.mulPose(Axis.YP.rotationDegrees(c.yaw));
      if (c.roll != 0.0F) pose.mulPose(Axis.ZP.rotationDegrees(c.roll));
      pose.translate(c.x, c.y, c.z);
   }

   public static void size(PoseStack pose, ItemStack held) {
      if (!held.isEmpty() && active() && !isMap(held)) size(pose);
   }

   /** Slider steps double or halve the size. */
   private static void size(PoseStack pose) {
      if (c().scale == 0.0F) return;
      float size = (float)Math.pow(2.0, c().scale);
      pose.scale(size, size, size);
   }

   public static void placeThirdPerson(PoseStack pose, int playerId, ItemStack held) {
      if (!changes(playerId) || isMap(held)) return;
      place(pose, held);
      size(pose);
   }

   /** How far the tip of your rod moved, for the line of this bobber. Nothing for other bobbers and outside first person. */
   public static Vec3 rodMoved(FishingHook bobber) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer me = mc.player;
      if (!active() || bobber.getPlayerOwner() != me || !mc.options.getCameraType().isFirstPerson()) return Vec3.ZERO;
      if (!(me.getMainHandItem().getItem() instanceof FishingRodItem || me.getOffhandItem().getItem() instanceof FishingRodItem)) return Vec3.ZERO;
      ItemAnimationsConfig c = c();
      Camera view = mc.gameRenderer.mainCamera();
      Vec3 right = new Vec3(view.leftVector()).scale(-c.x);
      Vec3 up = new Vec3(view.upVector()).scale(c.y);
      return right.add(up).add(me.getLookAngle().scale(c.z));
   }

   // ---------------------------------------------------------------- 1.8 sword block

   /** Only real vanilla sword items (wooden, stone, iron, golden, diamond, netherite...), by the #swords item tag. */
   public static boolean isSword(ItemStack stack) {
      return stack != null && !stack.isEmpty() && stack.is(ItemTags.SWORDS);
   }

   /** True while the local player holds right-click with a sword in the main hand (visual only). */
   public static boolean swordBlocking() {
      if (!active() || !c().swordBlock) {
         return false;
      }
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer p = mc.player;
      if (p == null || mc.gui.screen() != null || p.isUsingItem()) {
         return false;
      }
      return useHeld(mc) && isSword(p.getMainHandItem());
   }

   /**
    * A click shorter than a frame or two would never be drawn, so every press shows for at least this long.
    * Short enough that spam clicking shows each click separately instead of one held block.
    */
   private static final long MIN_SHOW_MS = 35L;

   private static long pressedAt;

   /** Read every frame straight from the key state: blocks exactly while right-click is down, like 1.8. */
   private static boolean useHeld(Minecraft mc) {
      return mc.options.keyUse.isDown() || System.currentTimeMillis() - pressedAt < MIN_SHOW_MS;
   }

   /** The use key went down (from the input event, not the game tick). */
   public static void onUsePressed() {
      pressedAt = System.currentTimeMillis();
   }

   public static boolean swordBlocking(InteractionHand hand) {
      return hand == InteractionHand.MAIN_HAND && swordBlocking();
   }

   public static boolean swordBlockingThirdPerson() {
      return c().swordBlockThirdPerson && swordBlocking();
   }

   /** The 1.8 block pose, converted to the modern first-person item transform. */
   public static void applySwordBlock(PoseStack pose, HumanoidArm arm) {
      int i = arm == HumanoidArm.RIGHT ? 1 : -1;
      pose.translate(i * -0.14142136F, 0.08F, 0.14142136F);
      pose.mulPose(Axis.XP.rotationDegrees(-102.25F));
      pose.mulPose(Axis.YP.rotationDegrees(i * 13.365F));
      pose.mulPose(Axis.ZP.rotationDegrees(i * 78.05F));
   }
}

package com.fluffyaddons.features.fun;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Skyblock;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.DyeColor;
import org.slf4j.LoggerFactory;

/**
 * Draws you, other players or everyone as an animal. Nothing is added to the world: a player's finished render state is
 * swapped for an animal's with the same place, movement and name tag, so an animal costs less to draw than the player did.
 */
public final class PlayerAnimals extends Feature {
   public static final PlayerAnimals INSTANCE = new PlayerAnimals();
   private static final String ID = "playeranimals";
   private static final AnimalLook[] ANIMALS = AnimalLook.values();
   private static final String[] MINE = names("Off", "A different one per account");
   private static final String[] OTHERS = names("Off", "Different for everyone");
   private static final String[] COLLARS = {"None", "White", "Orange", "Magenta", "Light blue", "Yellow", "Lime", "Pink", "Gray", "Light gray", "Cyan", "Purple", "Blue", "Brown", "Green", "Red", "Black"};
   private static final String[] ONE = {"Only one"};
   private boolean failed;

   private PlayerAnimals() {
      super(ID, "Player Animals", "Turns you, other players or everyone into cats, dogs, foxes, axolotls, frogs, pandas and more. Only you see it", Category.FUN, false);
   }

   private static String[] names(String... first) {
      String[] out = new String[first.length + ANIMALS.length];
      System.arraycopy(first, 0, out, 0, first.length);
      for (int i = 0; i < ANIMALS.length; i++) out[first.length + i] = ANIMALS[i].title;
      return out;
   }

   @Override
   public String icon() {
      return "🐾";
   }

   @Override
   public int iconColor() {
      return 0xFFFFB46B;
   }

   @Override
   protected void onToggle(boolean enabled) {
      this.failed = false;
   }

   @Override
   public void init() {
   }

   /** Called with every entity's finished render state; returns the one to draw. */
   public EntityRenderState swap(Entity entity, EntityRenderState state) {
      if (!(state instanceof AvatarRenderState p) || !(entity instanceof AbstractClientPlayer player) || this.failed || !this.isEnabled()) return state;
      try {
         LivingEntityRenderState animal = this.animal(player, p);
         return animal == null ? state : animal;
      } catch (Throwable t) {
         this.failed = true;
         LoggerFactory.getLogger("fluffyaddons").error("Player Animals stopped after an error", t);
         return state;
      }
   }

   private LivingEntityRenderState animal(AbstractClientPlayer player, AvatarRenderState p) {
      boolean me = player == Minecraft.getInstance().player;
      String who = me ? "my" : "other";
      int pick = Opts.i(ID, who + "Animal", me ? 2 : 0);
      UUID id = player.getUUID();
      // Real players have a version 4 UUID; SkyBlock's NPCs and player-shaped mobs don't.
      if (pick <= 0 || p.isSpectator || !me && id.version() != 4 || Opts.b(ID, "skyblockOnly", false) && !Skyblock.inSkyblock()) return null;
      int luck = id.hashCode() & 0x7FFFFFFF;
      AnimalLook animal = pick == 1 ? ANIMALS[luck % ANIMALS.length] : ANIMALS[Math.min(pick - 2, ANIMALS.length - 1)];
      int looks = Math.max(1, animal.looks.size());
      // Look 0 = picked by the player's id, the rest are the animal's own looks.
      int look = pick == 1 ? 0 : Opts.i(ID, who + "Look", 0);
      look = look <= 0 ? luck / ANIMALS.length % looks : Math.min(look, looks) - 1;
      boolean baby = Opts.b(ID, who + "Baby", false);
      int collar = animal.collar() ? Opts.i(ID, "collar", 0) : 0;
      boolean moving = p.walkAnimationSpeed > 0.05F;
      LivingEntityRenderState s = animal.create(p, look, baby, collar <= 0 ? null : DyeColor.byId(collar - 1), player.onGround(), p.isDiscrete && !moving, player.isSprinting());
      if (s == null) return null;
      copy(p, s);
      s.entityType = animal.type;
      s.isBaby = baby;
      s.scale = p.scale * animal.size * (float) Opts.n(ID, "size", 1);
      if (animal == AnimalLook.FOX && p.hasPose(Pose.SLEEPING)) {
         // It has its own curled-up pose, so it doesn't lie on its side like a player.
         s.pose = Pose.STANDING;
         s.bedOrientation = null;
      }
      return s;
   }

   /** Everything about where and how the player is. */
   private static void copy(AvatarRenderState p, LivingEntityRenderState s) {
      s.x = p.x;
      s.y = p.y;
      s.z = p.z;
      s.ageInTicks = p.ageInTicks;
      s.boundingBoxWidth = p.boundingBoxWidth;
      s.boundingBoxHeight = p.boundingBoxHeight;
      s.eyeHeight = p.eyeHeight;
      s.distanceToCameraSq = p.distanceToCameraSq;
      s.isInvisible = p.isInvisible;
      s.isDiscrete = p.isDiscrete;
      s.displayFireAnimation = p.displayFireAnimation;
      s.lightCoords = p.lightCoords;
      s.outlineColor = p.outlineColor;
      s.passengerOffset = p.passengerOffset;
      s.nameTag = p.nameTag;
      s.scoreText = p.scoreText;
      s.nameTagAttachment = p.nameTagAttachment;
      s.leashStates = p.leashStates;
      s.shadowRadius = p.shadowRadius;
      s.shadowPieces.addAll(p.shadowPieces);
      s.bodyRot = p.bodyRot;
      s.yRot = p.yRot;
      s.xRot = p.xRot;
      s.deathTime = p.deathTime;
      s.walkAnimationPos = p.walkAnimationPos;
      s.walkAnimationSpeed = p.walkAnimationSpeed;
      s.ageScale = 1F;
      s.ticksSinceKineticHitFeedback = p.ticksSinceKineticHitFeedback;
      s.isUpsideDown = p.isUpsideDown;
      s.isFullyFrozen = p.isFullyFrozen;
      s.isInWater = p.isInWater;
      s.hasRedOverlay = p.hasRedOverlay;
      s.isInvisibleToPlayer = p.isInvisibleToPlayer;
      s.bedOrientation = p.bedOrientation;
      s.pose = p.pose;
   }

   private static String[] looks(String who, int def) {
      int pick = Opts.i(ID, who + "Animal", def);
      if (pick < 2 || pick - 2 >= ANIMALS.length || ANIMALS[pick - 2].looks.isEmpty()) return ONE;
      String[] out = new String[ANIMALS[pick - 2].looks.size() + 1];
      out[0] = who.equals("my") ? "Surprise me" : "Different for everyone";
      for (int i = 1; i < out.length; i++) out[i] = ANIMALS[pick - 2].looks.get(i - 1);
      return out;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .header("You (seen in F5)")
         .dropdown("myAnimal", "Your animal", MINE, 2)
         .dropdown("myLook", "Your look", () -> looks("my", 2), 0)
         .toggle("myBaby", "You're a baby", false)
         .header("Other players")
         .dropdown("otherAnimal", "Their animal", OTHERS, 0)
         .dropdown("otherLook", "Their look", () -> looks("other", 0), 0)
         .toggle("otherBaby", "They're babies", false)
         .header("Everyone")
         .slider("size", "Size", 0.5, 3, 0.1, 1, v -> String.format(java.util.Locale.ROOT, "%.1fx", v))
         .dropdown("collar", "Cat and dog collar", COLLARS, 0)
         .toggle("skyblockOnly", "Only in SkyBlock", false));
   }
}

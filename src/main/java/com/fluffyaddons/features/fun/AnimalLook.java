package com.fluffyaddons.features.fun;

import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.animal.parrot.ParrotModel;
import net.minecraft.client.renderer.entity.state.ArmadilloRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.AxolotlRenderState;
import net.minecraft.client.renderer.entity.state.BeeRenderState;
import net.minecraft.client.renderer.entity.state.CatRenderState;
import net.minecraft.client.renderer.entity.state.ChickenRenderState;
import net.minecraft.client.renderer.entity.state.CopperGolemRenderState;
import net.minecraft.client.renderer.entity.state.CowRenderState;
import net.minecraft.client.renderer.entity.state.FoxRenderState;
import net.minecraft.client.renderer.entity.state.FrogRenderState;
import net.minecraft.client.renderer.entity.state.GoatRenderState;
import net.minecraft.client.renderer.entity.state.HappyGhastRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.PandaRenderState;
import net.minecraft.client.renderer.entity.state.ParrotRenderState;
import net.minecraft.client.renderer.entity.state.PigRenderState;
import net.minecraft.client.renderer.entity.state.PolarBearRenderState;
import net.minecraft.client.renderer.entity.state.RabbitRenderState;
import net.minecraft.client.renderer.entity.state.SheepRenderState;
import net.minecraft.client.renderer.entity.state.TurtleRenderState;
import net.minecraft.client.renderer.entity.state.WolfRenderState;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.animal.chicken.ChickenVariants;
import net.minecraft.world.entity.animal.cow.CowVariants;
import net.minecraft.world.entity.animal.fox.Fox;
import net.minecraft.world.entity.animal.panda.Panda;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.animal.pig.PigVariants;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.WeatheringCopper;

/** The animals Player Animals knows, their looks, and how a player's movement drives each one. Saved by position: only add at the end. */
enum AnimalLook {
   CAT("Cat", EntityTypes.CAT, 1F, "Tabby", "Black", "Orange", "Siamese", "British Shorthair", "Calico", "Persian", "Ragdoll", "White", "Jellie", "All black"),
   DOG("Dog", EntityTypes.WOLF, 1F, "Pale", "Spotted", "Snowy", "Black", "Ashen", "Rusty", "Woods", "Chestnut", "Striped"),
   FOX("Fox", EntityTypes.FOX, 1F, "Red", "Snow"),
   AXOLOTL("Axolotl", EntityTypes.AXOLOTL, 1F, "Pink", "Brown", "Gold", "Cyan", "Blue"),
   FROG("Frog", EntityTypes.FROG, 1F, "Orange", "White", "Green"),
   PANDA("Panda", EntityTypes.PANDA, 0.9F, "Normal", "Lazy", "Worried", "Playful", "Brown", "Weak", "Aggressive"),
   HAPPY_GHAST("Happy Ghast", EntityTypes.HAPPY_GHAST, 0.3F),
   COPPER_GOLEM("Copper Golem", EntityTypes.COPPER_GOLEM, 1F, "Copper", "Exposed", "Weathered", "Oxidized"),
   RABBIT("Rabbit", EntityTypes.RABBIT, 1F, "Brown", "White", "Black", "Black and white", "Gold", "Salt and pepper", "Killer"),
   CHICKEN("Chicken", EntityTypes.CHICKEN, 1F, "Temperate", "Warm", "Cold"),
   COW("Cow", EntityTypes.COW, 1F, "Temperate", "Warm", "Cold"),
   PIG("Pig", EntityTypes.PIG, 1F, "Temperate", "Warm", "Cold"),
   SHEEP("Sheep", EntityTypes.SHEEP, 1F, "White", "Orange", "Magenta", "Light blue", "Yellow", "Lime", "Pink", "Gray", "Light gray", "Cyan", "Purple", "Blue", "Brown", "Green", "Red", "Black", "Rainbow"),
   PARROT("Parrot", EntityTypes.PARROT, 1F, "Red", "Blue", "Green", "Cyan", "Gray"),
   GOAT("Goat", EntityTypes.GOAT, 1F),
   ARMADILLO("Armadillo", EntityTypes.ARMADILLO, 1F),
   TURTLE("Turtle", EntityTypes.TURTLE, 1F),
   BEE("Bee", EntityTypes.BEE, 1F),
   POLAR_BEAR("Polar Bear", EntityTypes.POLAR_BEAR, 0.9F);

   private static final String[] CAT_FILES = {"tabby", "black", "red", "siamese", "british_shorthair", "calico", "persian", "ragdoll", "white", "jellie", "all_black"};
   private static final String[] DOG_FILES = {"", "spotted_", "snowy_", "black_", "ashen_", "rusty_", "woods_", "chestnut_", "striped_"};
   private static final String[] FROG_FILES = {"temperate", "warm", "cold"};
   private static final Identifier[][] CATS = new Identifier[CAT_FILES.length][2], DOGS = new Identifier[DOG_FILES.length][2];
   private static final Identifier[] FROGS = new Identifier[FROG_FILES.length];

   static {
      for (int baby = 0; baby < 2; baby++) {
         String end = baby == 1 ? "_baby.png" : ".png";
         for (int i = 0; i < CATS.length; i++) CATS[i][baby] = Identifier.withDefaultNamespace("textures/entity/cat/cat_" + CAT_FILES[i] + end);
         for (int i = 0; i < DOGS.length; i++) DOGS[i][baby] = Identifier.withDefaultNamespace("textures/entity/wolf/wolf_" + DOG_FILES[i] + "tame" + end);
      }
      for (int i = 0; i < FROGS.length; i++) FROGS[i] = Identifier.withDefaultNamespace("textures/entity/frog/frog_" + FROG_FILES[i] + ".png");
   }

   final String title;
   final EntityType<?> type;
   final float size;
   /** Names of its looks; empty = it has only one. */
   final List<String> looks;

   AnimalLook(String title, EntityType<?> type, float size, String... looks) {
      this.title = title;
      this.type = type;
      this.size = size;
      this.looks = List.of(looks);
   }

   boolean collar() {
      return this == CAT || this == DOG;
   }

   /** One of a data-driven animal's three climates; null if this server doesn't know it. */
   private static <T> T climate(ResourceKey<Registry<T>> registry, ResourceKey<T> temperate, ResourceKey<T> warm, ResourceKey<T> cold, int look) {
      var level = Minecraft.getInstance().level;
      if (level == null) return null;
      Optional<? extends Registry<T>> all = level.registryAccess().lookup(registry);
      if (all.isEmpty()) return null;
      Optional<Holder.Reference<T>> v = all.get().get(look == 1 ? warm : look == 2 ? cold : temperate);
      return v.map(Holder::value).orElse(null);
   }

   /**
    * This animal's own part of the render state, driven by the player's; null if it can't be drawn here.
    *
    * @param sit sneaking on the spot; collar: a collar colour or null
    */
   LivingEntityRenderState create(AvatarRenderState p, int look, boolean baby, DyeColor collar, boolean onGround, boolean sit, boolean sprinting) {
      boolean moving = p.walkAnimationSpeed > 0.05F;
      int age = baby ? 1 : 0;
      switch (this) {
         case CAT -> {
            CatRenderState s = new CatRenderState();
            s.texture = CATS[look][age];
            s.collarColor = collar;
            s.isSitting = sit;
            s.isCrouching = p.isDiscrete && !sit;
            s.isSprinting = sprinting;
            if (p.hasPose(Pose.SLEEPING)) s.lieDownAmount = s.lieDownAmountTail = 1F;
            return s;
         }
         case DOG -> {
            WolfRenderState s = new WolfRenderState();
            s.texture = DOGS[look][age];
            s.collarColor = collar;
            s.isSitting = sit;
            s.tailAngle = 1.54F;
            return s;
         }
         case FOX -> {
            FoxRenderState s = new FoxRenderState();
            s.variant = look == 1 ? Fox.Variant.SNOW : Fox.Variant.RED;
            s.isSleeping = p.hasPose(Pose.SLEEPING);
            s.isSitting = sit;
            s.isCrouching = p.isDiscrete && !sit;
            s.crouchAmount = s.isCrouching ? 3F : 0F;
            return s;
         }
         case AXOLOTL -> {
            AxolotlRenderState s = new AxolotlRenderState();
            s.variant = switch (look) {
               case 1 -> Axolotl.Variant.WILD;
               case 2 -> Axolotl.Variant.GOLD;
               case 3 -> Axolotl.Variant.CYAN;
               case 4 -> Axolotl.Variant.BLUE;
               default -> Axolotl.Variant.LUCY;
            };
            s.movingFactor = Mth.clamp(p.walkAnimationSpeed * 4F, 0F, 1F);
            s.inWaterFactor = p.isInWater ? 1F : 0F;
            s.onGroundFactor = p.isInWater ? 0F : 1F;
            // The baby's model plays these; they loop, so one fixed start is enough.
            (p.isInWater ? moving ? s.swimAnimation : s.idleUnderWaterAnimationState : moving ? s.walkAnimationState : s.idleOnGroundAnimationState).start(0);
            return s;
         }
         case FROG -> {
            FrogRenderState s = new FrogRenderState();
            s.texture = FROGS[look];
            s.isSwimming = p.isInWater;
            if (p.isInWater && !moving) s.swimIdleAnimationState.start(0);
            // A croak every eight seconds or so while standing around.
            int cycle = (int) p.ageInTicks / 160 * 160;
            if (!moving && !p.isInWater && p.ageInTicks - cycle < 60F) s.croakAnimationState.start(cycle);
            return s;
         }
         case PANDA -> {
            PandaRenderState s = new PandaRenderState();
            s.variant = switch (look) {
               case 1 -> Panda.Gene.LAZY;
               case 2 -> Panda.Gene.WORRIED;
               case 3 -> Panda.Gene.PLAYFUL;
               case 4 -> Panda.Gene.BROWN;
               case 5 -> Panda.Gene.WEAK;
               case 6 -> Panda.Gene.AGGRESSIVE;
               default -> Panda.Gene.NORMAL;
            };
            s.isSitting = sit;
            s.sitAmount = sit ? 1F : 0F;
            return s;
         }
         case HAPPY_GHAST -> {
            return new HappyGhastRenderState();
         }
         case COPPER_GOLEM -> {
            CopperGolemRenderState s = new CopperGolemRenderState();
            s.weathering = WeatheringCopper.WeatherState.values()[look];
            return s;
         }
         case RABBIT -> {
            RabbitRenderState s = new RabbitRenderState();
            s.variant = switch (look) {
               case 1 -> Rabbit.Variant.WHITE;
               case 2 -> Rabbit.Variant.BLACK;
               case 3 -> Rabbit.Variant.WHITE_SPLOTCHED;
               case 4 -> Rabbit.Variant.GOLD;
               case 5 -> Rabbit.Variant.SALT;
               case 6 -> Rabbit.Variant.EVIL;
               default -> Rabbit.Variant.BROWN;
            };
            if (moving || !onGround) s.hopAnimationState.start((int) p.ageInTicks / 10 * 10);
            return s;
         }
         case CHICKEN -> {
            ChickenRenderState s = new ChickenRenderState();
            s.variant = climate(Registries.CHICKEN_VARIANT, ChickenVariants.TEMPERATE, ChickenVariants.WARM, ChickenVariants.COLD, look);
            if (!onGround) {
               s.flap = p.ageInTicks * 1.5F;
               s.flapSpeed = 1F;
            }
            return s.variant == null ? null : s;
         }
         case COW -> {
            CowRenderState s = new CowRenderState();
            s.variant = climate(Registries.COW_VARIANT, CowVariants.TEMPERATE, CowVariants.WARM, CowVariants.COLD, look);
            return s.variant == null ? null : s;
         }
         case PIG -> {
            PigRenderState s = new PigRenderState();
            s.variant = climate(Registries.PIG_VARIANT, PigVariants.TEMPERATE, PigVariants.WARM, PigVariants.COLD, look);
            return s.variant == null ? null : s;
         }
         case SHEEP -> {
            SheepRenderState s = new SheepRenderState();
            if (look < 16) s.woolColor = DyeColor.byId(look);
            else s.isJebSheep = true;
            return s;
         }
         case PARROT -> {
            ParrotRenderState s = new ParrotRenderState();
            s.variant = Parrot.Variant.values()[look];
            s.pose = onGround ? ParrotModel.Pose.STANDING : ParrotModel.Pose.FLYING;
            s.flapAngle = onGround ? 0F : Mth.sin(p.ageInTicks * 1.2F) + 1F;
            return s;
         }
         case GOAT -> {
            GoatRenderState s = new GoatRenderState();
            s.hasLeftHorn = s.hasRightHorn = true;
            return s;
         }
         case ARMADILLO -> {
            ArmadilloRenderState s = new ArmadilloRenderState();
            s.isHidingInShell = sit;
            return s;
         }
         case TURTLE -> {
            TurtleRenderState s = new TurtleRenderState();
            s.isOnLand = !p.isInWater;
            return s;
         }
         case BEE -> {
            BeeRenderState s = new BeeRenderState();
            s.hasStinger = true;
            s.isOnGround = onGround && !moving;
            return s;
         }
         case POLAR_BEAR -> {
            return new PolarBearRenderState();
         }
      }
      return null;
   }
}

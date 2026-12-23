package com.fluffyaddons.features.autofish;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;

/**
 * Auto Fish: Hypixel floats an invisible "!!!" tag over a bobber when something bites. When that tag belongs to your
 * bobber, one right click is planned after a random wait, and a second one to cast again. Not in Dungeons or Kuudra.
 */
public final class AutoFish extends Feature {
   public static final AutoFish INSTANCE = new AutoFish();

   /** One right click still to come. {@code bobber} is the one to pull in, or -1 when the click casts. */
   private record Click(long at, int bobber, int slot) {
      boolean reels() {
         return this.bobber != -1;
      }
   }

   private Click next;
   private int answeredTag = -1;

   private AutoFish() {
      super("autofish", "Auto Fish", "Reels in on a bite after a random delay and casts again", Category.FISHING, false);
   }

   @Override
   public String icon() {
      return "🎣";
   }

   @Override
   public int iconColor() {
      return 0xFF55AAFF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   @Override
   public void init() {
      Config.get();
      Guard.endTick(mc -> {
         try {
            if (this.isEnabled() && mc.player != null && mc.level != null && mc.gameMode != null) this.fish(mc, mc.player);
            else this.next = null;
         } catch (Throwable t) {
            this.next = null;
         }
      });
   }

   private void fish(Minecraft mc, LocalPlayer me) {
      Click click = this.next;
      FishingHook bobber = me.fishing;
      if (bobber != null && !bobber.isAlive()) bobber = null;

      if (click == null) {
         if (bobber != null && ready(mc, me)) this.next = this.answer(mc, bobber, me.getInventory().getSelectedSlot());
         return;
      }
      if (click.slot != me.getInventory().getSelectedSlot() || !ready(mc, me)) {
         this.next = null;
         return;
      }
      long now = System.currentTimeMillis();
      if (now < click.at) return;
      if (click.reels()) {
         this.next = null;
         if (bobber == null || bobber.getId() != click.bobber) return;
         mc.gameMode.useItem(me, InteractionHand.MAIN_HAND);
         Config c = Config.get();
         if (c.recast) this.next = new Click(now + pause(c.recastMin, c.recastMax), -1, click.slot);
      } else if (bobber == null) {
         this.next = null;
         mc.gameMode.useItem(me, InteractionHand.MAIN_HAND);
      }
   }

   /** The click for a new bite on this bobber, or null when nothing bit. */
   private Click answer(Minecraft mc, FishingHook bobber, int slot) {
      for (ArmorStand tag : mc.level.getEntitiesOfClass(ArmorStand.class, bobber.getBoundingBox().inflate(1.0, 2.0, 1.0), AutoFish::isBiteTag)) {
         if (tag.getId() == this.answeredTag || bobberUnder(mc, tag) != bobber) continue;
         this.answeredTag = tag.getId();
         Config c = Config.get();
         return new Click(System.currentTimeMillis() + Math.max(1L, pause(c.reelMin, c.reelMax)), bobber.getId(), slot);
      }
      return null;
   }

   private static boolean isBiteTag(ArmorStand stand) {
      return stand.isInvisible() && stand.getCustomName() != null && PlainText.trimmed(stand.getCustomName()).equals("!!!");
   }

   /** Whose bite it is: the closest bobber within a block. Null when there is none, or two are equally close. */
   private static FishingHook bobberUnder(Minecraft mc, ArmorStand tag) {
      FishingHook closest = null;
      double least = Double.MAX_VALUE;
      for (FishingHook h : mc.level.getEntitiesOfClass(FishingHook.class, tag.getBoundingBox().inflate(2.0), Entity::isAlive)) {
         double away = tag.position().subtract(h.position()).horizontalDistanceSqr();
         if (away > 1.0 || Math.abs(tag.getY() - h.getY()) > 1.0 || away > least) continue;
         closest = away == least ? null : h;
         least = away;
      }
      return closest;
   }

   private static boolean ready(Minecraft mc, LocalPlayer me) {
      if (mc.gui.screen() != null || me.isUsingItem() || me.isSpectator() || !me.isAlive()) return false;
      return isRod(me.getMainHandItem()) && !Dungeon.inDungeon() && !Skyblock.area().contains("Kuudra");
   }

   /** Some SkyBlock items look like a fishing rod but don't fish. */
   private static boolean isRod(ItemStack held) {
      if (!(held.getItem() instanceof FishingRodItem)) return false;
      return switch (ItemData.id(held)) {
         case "GRAPPLING_HOOK", "SOUL_WHIP", "FLAMING_FLAY" -> false;
         default -> true;
      };
   }

   /** Milliseconds between the two sliders, whichever is higher. Two rolls averaged, so most land near the middle. */
   private static long pause(int one, int other) {
      long from = Math.max(0, Math.min(one, other));
      long to = Math.max(0, Math.max(one, other));
      ThreadLocalRandom dice = ThreadLocalRandom.current();
      return (dice.nextLong(from, to + 1) + dice.nextLong(from, to + 1)) / 2;
   }

   public static final class Config {
      private static Config instance;
      public int reelMin = 120;
      public int reelMax = 250;
      public boolean recast = true;
      public int recastMin = 250;
      public int recastMax = 450;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("autofish", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("autofish", this);
      }
   }

   static final class SettingsScreen extends FluffyScreen {
      SettingsScreen(Screen parent) {
         super("Auto Fish", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Slider("Reel delay min", 0, 1000, 10, () -> c.reelMin, v -> c.reelMin = (int)Math.round(v), v -> Math.round(v) + "ms"));
         this.rows.add(new Slider("Reel delay max", 0, 1000, 10, () -> c.reelMax, v -> c.reelMax = (int)Math.round(v), v -> Math.round(v) + "ms"));
         this.rows.add(new Toggle("Cast again", () -> c.recast, v -> c.recast = v));
         this.rows.add(new Slider("Recast delay min", 50, 1500, 10, () -> c.recastMin, v -> c.recastMin = (int)Math.round(v), v -> Math.round(v) + "ms"));
         this.rows.add(new Slider("Recast delay max", 50, 1500, 10, () -> c.recastMax, v -> c.recastMax = (int)Math.round(v), v -> Math.round(v) + "ms"));
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}

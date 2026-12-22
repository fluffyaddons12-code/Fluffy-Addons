package com.fluffyaddons.features.fishing;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.diana.DianaSounds;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;

/** Fishing Gear Check: tells you when you fish in the wrong armor or with something that isn't a rod. */
public final class FishingGear extends Feature {
   public static final FishingGear INSTANCE = new FishingGear();
   private static final String ID = "fishinggear";
   private static final String[] ARMOR = {
      "MAGMA_LORD_", "THUNDER_", "SHARK_SCALE_", "SPONGE_", "ANGLER_", "ABYSSAL_", "DIVER_", "SALMON_", "BACKWATER_", "SLUG_BOOTS", "MOOGMA_LEGGINGS",
      "FLAMING_CHESTPLATE", "TAURUS_HELMET", "TIKI_MASK", "WATER_HYDRA_HEAD", "FROGGLES", "RED_SWEATER", "SQUID_HAT", "BRONZE_HUNTER_", "SILVER_HUNTER_",
      "GOLD_HUNTER_", "DIAMOND_HUNTER_", "FROZEN_BLAZE_"
   };
   private static final String[] STATS = {"Sea Creature Chance:", "Fishing Speed:", "Treasure Chance:", "Trophy Chance:"};

   private String checked = "";
   private long toldAt;
   private int hookId = -1;
   private int hookSeconds;

   private FishingGear() {
      super(ID, "Fishing Gear Check", "Warns you when you fish without fishing armor, or with a grappling hook or whip instead of a rod", Category.FISHING, false);
   }

   @Override
   public String icon() {
      return "⛨";
   }

   @Override
   public void init() {
      Fishing.use(this, false);
      Fishing.WORLD_CHANGES.add(() -> this.checked = "");
      Fishing.SECONDS.add(() -> {
         if (!this.isEnabled()) return;
         Minecraft mc = Minecraft.getInstance();
         if (Opts.b(ID, "armor", true) && Fishing.submerged()) this.armor(mc);
         if (Opts.b(ID, "tool", true)) this.tool(mc);
      });
   }

   private void armor(Minecraft mc) {
      StringBuilder worn = new StringBuilder();
      int good = 0;
      for (EquipmentSlot e : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
         ItemStack s = mc.player.getItemBySlot(e);
         worn.append(ItemData.id(s)).append(ItemData.uuid(s)).append('|');
      }
      String set = worn.toString();
      if (set.equals(this.checked)) return;
      this.checked = set;
      for (EquipmentSlot e : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
         ItemStack s = mc.player.getItemBySlot(e);
         if (s.isEmpty()) continue;
         List<String> lore = ItemData.lore(s);
         // The server hasn't sent the item's text yet: look again next second.
         if (lore.isEmpty()) {
            this.checked = "";
            return;
         }
         if (fishing(ItemData.id(s), lore)) good++;
      }
      if (good >= 3 || Fishing.now() - this.toldAt < 5000L) return;
      this.toldAt = Fishing.now();
      Fishing.alert(ID, "§cNo fishing armor", "§7You are fishing without it", DianaSounds.PLING, 0.7);
   }

   private static boolean fishing(String id, List<String> lore) {
      for (String a : ARMOR) if (id.startsWith(a)) return true;
      for (String l : lore) {
         String t = Skyblock.strip(l);
         for (String x : STATS) if (t.startsWith(x)) return true;
      }
      return false;
   }

   private void tool(Minecraft mc) {
      FishingHook h = Fishing.hook();
      if (h == null || Fishing.isRod(mc.player.getMainHandItem()) || !h.isInWater() && !h.isInLava()) {
         this.hookId = -1;
         return;
      }
      String id = ItemData.id(mc.player.getMainHandItem());
      if (!id.equals("GRAPPLING_HOOK") && !id.contains("WHIP")) return;
      if (h.getId() != this.hookId) {
         this.hookId = h.getId();
         this.hookSeconds = 0;
      }
      if (++this.hookSeconds == 3) Fishing.alert(ID, "§cThis isn't a fishing rod", "§7" + mc.player.getMainHandItem().getHoverName().getString(), DianaSounds.PLING, 0.7);
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.toggle("armor", "Fishing without fishing armor", true)
            .toggle("tool", "Fishing with a grappling hook or whip", true);
         DianaSounds.options(s, ID, "sound", "Sound", DianaSounds.PLING, 0.7);
      });
   }
}

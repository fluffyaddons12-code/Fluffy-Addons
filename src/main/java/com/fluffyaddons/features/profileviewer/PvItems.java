package com.fluffyaddons.features.profileviewer;

import com.fluffyaddons.features.itemlist.ItemRepo;
import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;

/** Turns Hypixel's base64 item data (gzipped 1.8 NBT) into stacks with their SkyBlock names and lore. */
public final class PvItems {
   /** Liquid colour by the low four bits of a 1.8 potion's damage. */
   private static final int[] POTION_COLORS = {0x385DC6, 0xCD5CAB, 0x7CAFC6, 0xE49A3A, 0x4E9331, 0xF82423, 0x1F1FA1, 0x385DC6, 0x484D48, 0x932423, 0x5A6C81, 0x22FF4C, 0x430A09,
      0x2E5299, 0x7F8392, 0x385DC6};

   private PvItems() {
   }

   /** One entry per slot; empty slots are ItemStack.EMPTY. */
   public static List<ItemStack> decode(String b64) {
      List<ItemStack> out = new ArrayList<>();
      if (b64 == null || b64.isEmpty()) {
         return out;
      }
      try {
         CompoundTag root = NbtIo.readCompressed(new ByteArrayInputStream(Base64.getDecoder().decode(b64)), NbtAccounter.unlimitedHeap());
         ListTag list = root.getListOrEmpty("i");
         for (int i = 0; i < list.size(); i++) {
            ItemStack st = ItemStack.EMPTY;
            try {
               if (list.get(i) instanceof CompoundTag c) {
                  st = stack(c);
               }
            } catch (Exception ignored) {
               // one odd item must not hide the rest of the inventory (it hid the whole wardrobe)
            }
            out.add(st);
         }
      } catch (Exception ignored) {
      }
      return out;
   }

   /** The years of the cakes in a New Year Cake Bag, from its gzipped contents. */
   static List<Integer> cakeYears(byte[] data) {
      List<Integer> out = new ArrayList<>();
      try {
         ListTag list = NbtIo.readCompressed(new ByteArrayInputStream(data), NbtAccounter.unlimitedHeap()).getListOrEmpty("i");
         for (int i = 0; i < list.size(); i++) {
            if (list.get(i) instanceof CompoundTag c) {
               int year = c.getCompoundOrEmpty("tag").getCompoundOrEmpty("ExtraAttributes").getIntOr("new_years_cake", 0);
               if (year > 0) {
                  out.add(year);
               }
            }
         }
      } catch (Exception ignored) {
      }
      return out;
   }

   /** A tool from a farming or hunting toolkit: Hypixel stores only its SkyBlock data there, no look or lore. */
   static ItemStack tool(String b64) {
      try {
         CompoundTag extra = NbtIo.readCompressed(new ByteArrayInputStream(Base64.getDecoder().decode(b64)), NbtAccounter.unlimitedHeap());
         String id = extra.getStringOr("id", "");
         if (id.isEmpty()) {
            return ItemStack.EMPTY;
         }
         ItemRepo.Entry repo = ItemRepo.get(id);
         ItemStack s = repo != null ? repo.stack().copy() : SkyNetworth.look(id);
         s.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(extra));
         if (repo == null) {
            s.set(DataComponents.CUSTOM_NAME, Component.literal("§r§f" + SkyNetworth.name(id)));
         }
         return s;
      } catch (Exception e) {
         return ItemStack.EMPTY;
      }
   }

   /** A head's profile from its texture value. */
   static ResolvableProfile head(String texture) {
      return ResolvableProfile.createResolved(new GameProfile(UUID.nameUUIDFromBytes(texture.getBytes(StandardCharsets.UTF_8)), "FluffyPv",
         new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", texture)))));
   }

   private static CompoundTag display0(CompoundTag tag) {
      return tag.getCompoundOrEmpty("display");
   }

   private static ItemStack stack(CompoundTag c) {
      if (c.isEmpty() || !c.contains("id")) {
         return ItemStack.EMPTY;
      }
      int id = c.getShortOr("id", (short) 0);
      int damage = c.getShortOr("Damage", (short) 0);
      CompoundTag tag = c.getCompoundOrEmpty("tag");
      CompoundTag extra = tag.getCompoundOrEmpty("ExtraAttributes");
      String sbId = extra.getStringOr("id", "");
      int count = Math.max(1, c.getByteOr("Count", (byte) 1));
      // The item's own type first: skins and upgrades can make it look different from the item repo's plain copy.
      Item item = ItemRepo.legacy(id, damage);
      ItemRepo.Entry repo = sbId.isEmpty() ? null : ItemRepo.get(sbId.replace(':', '-'));
      if (item == null || item == Items.PAPER) {
         // Paper stands in for items that only the SkyBlock pack can draw; without it the repo has their classic look.
         item = repo != null ? repo.stack().getItem() : Items.PAPER;
      }
      ItemStack s = new ItemStack(item, count);
      if (item == Items.PLAYER_HEAD && repo != null) {
         ResolvableProfile head = repo.stack().get(DataComponents.PROFILE);
         if (head != null) {
            s.set(DataComponents.PROFILE, head);
         }
      }
      // Newer items name their model; else the SkyBlock pack's, but never the plain one on an item wearing a skin.
      String skin = extra.getStringOr("skin", "");
      Identifier model = Identifier.tryParse(tag.getStringOr("ItemModel", ""));
      if (tag.getStringOr("ItemModel", "").isEmpty() || model == null) {
         model = PvModels.find(skin.isEmpty() ? sbId : skin);
      }
      if (model != null) {
         s.set(DataComponents.ITEM_MODEL, model);
      }
      // Paper that is really another item, whose model isn't loaded. A model from a pack that isn't here would draw as paper too.
      String named = tag.getStringOr("ItemModel", "");
      if (item == Items.PAPER && !PvModels.drawable(model) && !sbId.isEmpty()) {
         s = PvModels.standIn(s, sbId, named);
      }
      if (item == Items.POTION || item == Items.SPLASH_POTION) {
         s.set(DataComponents.POTION_CONTENTS, new PotionContents(Optional.empty(), Optional.of(POTION_COLORS[damage & 15]), List.of(), Optional.empty()));
      }
      if (!extra.isEmpty()) {
         s.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(extra.copy()));
      }
      int color = display0(tag).getIntOr("color", -1);
      if (color >= 0) {
         s.set(DataComponents.DYED_COLOR, new net.minecraft.world.item.component.DyedItemColor(color));
      }
      CompoundTag display = tag.getCompoundOrEmpty("display");
      String name = display.getStringOr("Name", "");
      if (!name.isEmpty()) {
         s.set(DataComponents.CUSTOM_NAME, Component.literal("§r" + name));
      }
      ListTag lore = display.getListOrEmpty("Lore");
      if (!lore.isEmpty()) {
         List<Component> lines = new ArrayList<>();
         for (int i = 0; i < lore.size(); i++) {
            Tag t = lore.get(i);
            lines.add(Component.literal("§r" + t.asString().orElse("")));
         }
         s.set(DataComponents.LORE, new ItemLore(lines));
      }
      if (item == Items.PLAYER_HEAD) {
         ListTag tex = tag.getCompoundOrEmpty("SkullOwner").getCompoundOrEmpty("Properties").getListOrEmpty("textures");
         if (!tex.isEmpty() && tex.get(0) instanceof CompoundTag t0) {
            String v = t0.getStringOr("Value", "");
            if (!v.isEmpty()) {
               try {
                  s.set(DataComponents.PROFILE, head(v));
               } catch (Exception ignored) {
               }
            }
         }
      }
      if (tag.getCompoundOrEmpty("ench").size() > 0 || tag.contains("ench")) {
         s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
      }
      return s;
   }
}

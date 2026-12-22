package com.fluffyaddons.core.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

/** Reads SkyBlock item data (custom data tag, id, uuid, lore) without copying the tag. */
public final class ItemData {
   private static final CompoundTag EMPTY = new CompoundTag();
   private static final ChatFormatting[] COLORS;
   /** RGB of each entry in {@link #COLORS}, looked up once instead of per text run. */
   private static final int[] COLOR_VALUES;

   static {
      List<ChatFormatting> c = new ArrayList<>();
      for (ChatFormatting f : ChatFormatting.values()) {
         if (TextColor.fromLegacyFormat(f) != null) {
            c.add(f);
         }
      }
      COLORS = c.toArray(new ChatFormatting[0]);
      COLOR_VALUES = new int[COLORS.length];
      for (int i = 0; i < COLORS.length; i++) {
         COLOR_VALUES[i] = TextColor.fromLegacyFormat(COLORS[i]).getValue();
      }
   }

   private ItemData() {
   }

   /** The item's custom data tag. Read only: do not modify it. */
   public static CompoundTag tag(ItemStack s) {
      if (s == null || s.isEmpty()) {
         return EMPTY;
      }
      CustomData d = s.get(DataComponents.CUSTOM_DATA);
      return d == null ? EMPTY : d.tag;
   }

   public static String id(ItemStack s) {
      return tag(s).getStringOr("id", "");
   }

   public static String uuid(ItemStack s) {
      return tag(s).getStringOr("uuid", "");
   }

   private record Lore(ItemLore of, List<String> lines) {
   }

   private static final int LORES = 512;
   private static final Lore[] LORE = new Lore[LORES];

   /** Lore lines with legacy § codes. Read only: worked out once per lore, since many modules read the same items. */
   public static List<String> lore(ItemStack s) {
      ItemLore l = s == null ? null : s.get(DataComponents.LORE);
      if (l == null) {
         return List.of();
      }
      int at = System.identityHashCode(l) & LORES - 1;
      Lore known = LORE[at];
      if (known == null || known.of != l) {
         LORE[at] = known = new Lore(l, java.util.Collections.unmodifiableList(readLore(l)));
      }
      return known.lines;
   }

   private static List<String> readLore(ItemLore l) {
      List<Component> lines = l.styledLines();
      List<String> out = new ArrayList<>(lines.size());
      for (Component c : lines) {
         out.add(formatted(c));
      }
      return out;
   }

   /** A component as a string with legacy § codes. */
   public static String formatted(Component comp) {
      StringBuilder sb = new StringBuilder();
      comp.visit((style, text) -> {
         TextColor color = style.getColor();
         if (color != null) {
            int rgb = color.getValue();
            for (int i = 0; i < COLOR_VALUES.length; i++) {
               if (COLOR_VALUES[i] == rgb) {
                  sb.append(COLORS[i]);
                  break;
               }
            }
         }
         if (style.isBold()) sb.append(ChatFormatting.BOLD);
         if (style.isItalic()) sb.append(ChatFormatting.ITALIC);
         if (style.isUnderlined()) sb.append(ChatFormatting.UNDERLINE);
         if (style.isStrikethrough()) sb.append(ChatFormatting.STRIKETHROUGH);
         if (style.isObfuscated()) sb.append(ChatFormatting.OBFUSCATED);
         sb.append(text);
         return Optional.empty();
      }, Style.EMPTY);
      return sb.toString();
   }
}

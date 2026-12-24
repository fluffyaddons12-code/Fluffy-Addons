// Ported from NoammAddons 1.3.7 by Noamm9 (https://github.com/Noamm9/NoammAddons), CC0-1.0.
package com.fluffyaddons.features.itemrarity;

import com.fluffyaddons.core.util.ItemData;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.world.item.ItemStack;

/** SkyBlock item rarity, read from the item's lore (or a pet's name color). */
public enum ItemRarity {
   NONE(ChatFormatting.GRAY, 0xAAAAAA),
   COMMON(ChatFormatting.WHITE, 0xFFFFFF),
   UNCOMMON(ChatFormatting.GREEN, 0x21FF2A),
   RARE(ChatFormatting.BLUE, 0x459BFF),
   EPIC(ChatFormatting.DARK_PURPLE, 0xA335EE),
   LEGENDARY(ChatFormatting.GOLD, 0xFFA216),
   MYTHIC(ChatFormatting.LIGHT_PURPLE, 0xFF55FF),
   DIVINE(ChatFormatting.AQUA, 0x55FFFF),
   SUPREME(ChatFormatting.DARK_RED, 0x55FFFF),
   ULTIMATE(ChatFormatting.DARK_RED, 0xD13228),
   SPECIAL(ChatFormatting.RED, 0xFF5555),
   VERY_SPECIAL(ChatFormatting.RED, 0xD13228);

   public final ChatFormatting base;
   /** Plain chat-format color. */
   public final int rgb;
   /** Hypixel's own rarity color. */
   public final int hypixelRgb;
   final String loreName;

   ItemRarity(ChatFormatting base, int hypixelRgb) {
      this.base = base;
      net.minecraft.network.chat.TextColor c = net.minecraft.network.chat.TextColor.fromLegacyFormat(base);
      this.rgb = c == null ? 0xFFFFFF : c.getValue();
      this.hypixelRgb = hypixelRgb;
      this.loreName = this.name().replace('_', ' ');
   }

   private static final Pattern RARITY;
   private static final Pattern PET = Pattern.compile("§7\\[Lvl [\\d →]+](?: §8\\[.*])? (§[0-9a-fk-or]).+");
   private static final Map<ItemStack, ItemRarity> CACHE = new WeakHashMap<>();

   static {
      StringBuilder sb = new StringBuilder("(?:§[\\da-f]§l§ka§r )?(?<rarity>");
      boolean first = true;
      for (ItemRarity r : values()) {
         if (!first) {
            sb.append('|');
         }
         first = false;
         sb.append("(?:").append(Pattern.quote(r.base.toString() + "§l")).append(")+(?:SHINY )?").append(r.loreName);
      }
      RARITY = Pattern.compile(sb.append(")").toString());
   }

   public static ItemRarity of(ItemStack stack) {
      if (stack == null || stack.isEmpty()) {
         return NONE;
      }
      ItemRarity cached = CACHE.get(stack);
      if (cached != null) {
         return cached;
      }
      ItemRarity r = compute(stack);
      CACHE.put(stack, r);
      return r;
   }

   private static ItemRarity compute(ItemStack stack) {
      List<String> lore = ItemData.lore(stack);
      for (int i = lore.size() - 1; i >= 0; i--) {
         Matcher m = RARITY.matcher(lore.get(i));
         if (m.find()) {
            String name = com.fluffyaddons.core.util.Skyblock.strip(m.group("rarity"));
            if (name.startsWith("SHINY ")) {
               name = name.substring(6);
            }
            for (ItemRarity r : values()) {
               if (r.loreName.equals(name)) {
                  return r;
               }
            }
         }
      }
      Matcher pet = PET.matcher(ItemData.formatted(stack.getHoverName()));
      if (pet.find()) {
         String code = pet.group(1);
         for (ItemRarity r : values()) {
            if (r.base.toString().equals(code)) {
               return r;
            }
         }
      }
      return NONE;
   }
}

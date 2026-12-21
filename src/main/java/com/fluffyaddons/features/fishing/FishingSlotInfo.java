package com.fluffyaddons.features.fishing;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Skyblock;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;

/** Fishing Slot Info: bottle charge %, Moby-Duck progress and a rod's hook, line and sinker, drawn on the item's slot. */
public final class FishingSlotInfo extends Feature {
   public static final FishingSlotInfo INSTANCE = new FishingSlotInfo();

   /** What to draw on one item. Lines are fixed rows for rods (hook, line, sinker), so an empty part leaves its row blank. */
   record Info(int percent, boolean duck, String[] parts, int[] colors) {
   }

   private static final Info NONE = new Info(-1, false, null, null);
   private static final String[] PARTS = {"hook", "line", "sinker"};
   private static final int PART_COLOR = 0xFFFFFFFF;
   private static final int DONE = 0xFF55FF55;
   private static final int PROGRESS = 0xFF55FFFF;
   /** The Moby-Duck evolves after 300 hours in the inventory. */
   private static final double DUCK_SECONDS = 1_080_000;
   private static final double DUCK_WISDOM = 30;
   private static final Pattern PART_LINE = Pattern.compile("^[ථꨃ࿉] (.+) (Hook|Line|Sinker)$");
   private static final Pattern CHARGE = Pattern.compile("^Charge: ([\\d,]+)/([\\d,]+)$");
   private static final Pattern WISDOM = Pattern.compile("^Current Bonus: \\+([\\d.]+)");
   /** Read once per stack: the server sends a new stack whenever an item changes. */
   private static final Map<ItemStack, Info> CACHE = new WeakHashMap<>();

   private FishingSlotInfo() {
      super("fishingslotinfo", "Fishing Slot Info", "Shows Thunder, Storm and Hurricane Bottle charge, Moby-Duck progress and rod parts on the item's slot", Category.FISHING, false);
   }

   @Override
   public String icon() {
      return "⚡";
   }

   @Override
   public int iconColor() {
      return PROGRESS;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .toggle("bottles", "Bottle charge %", true)
         .toggle("duck", "Moby-Duck progress %", true)
         .toggle("hotbar", "Show on the hotbar", true)
         .slider("size", "Text size", 50, 100, 5, 60, v -> Math.round(v) + "%")
         .header("Rod parts")
         .toggle("hook", "Hook (top)", true)
         .toggle("line", "Line (middle)", true)
         .toggle("sinker", "Sinker (bottom)", true));
   }

   @Override
   public void init() {
      ContainerHooks.SLOT_POST.add((screen, g, slot) -> draw(g, slot.getItem(), slot.x, slot.y));
   }

   /** Called from the hotbar mixin. */
   public static void drawHotbar(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
      if (!stack.isEmpty() && INSTANCE.isEnabled() && Opts.b(INSTANCE.id, "hotbar", true)) {
         draw(g, stack, x, y);
      }
   }

   private static void draw(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
      if (stack.isEmpty() || !INSTANCE.isEnabled() || !Skyblock.inSkyblock()) {
         return;
      }
      Info info = CACHE.get(stack);
      if (info == null) {
         info = read(stack);
         CACHE.put(stack, info);
      }
      if (info == NONE) {
         return;
      }
      float scale = (float)Opts.n(INSTANCE.id, "size", 60) / 100.0F;
      Font font = Minecraft.getInstance().font;
      if (info.parts == null) {
         if (Opts.b(INSTANCE.id, info.duck ? "duck" : "bottles", true)) {
            String s = info.percent + "%";
            text(g, font, s, x + 16.5F - font.width(s) * scale, y + 16.5F - 8 * scale, scale, info.percent >= 100 ? DONE : PROGRESS);
         }
         return;
      }
      for (int i = 0; i < PARTS.length; i++) {
         if (info.parts[i] != null && Opts.b(INSTANCE.id, PARTS[i], true)) {
            // Rows spread over the slot's height at any text size.
            text(g, font, info.parts[i], x, y + i * (16 - 8 * scale) / 2, scale, info.colors[i]);
         }
      }
   }

   private static void text(GuiGraphicsExtractor g, Font font, String s, float x, float y, float scale, int color) {
      g.pose().pushMatrix();
      g.pose().translate(x, y);
      g.pose().scale(scale, scale);
      g.text(font, s, 0, 0, color, true);
      g.pose().popMatrix();
   }

   static Info read(ItemStack stack) {
      CompoundTag tag = ItemData.tag(stack);
      if (stack.getItem() instanceof FishingRodItem) {
         return rod(stack, tag);
      }
      String id = tag.getStringOr("id", "");
      if (id.equals("MOBY_DUCK")) {
         double done = tag.contains("seconds_held") ? tag.getDoubleOr("seconds_held", 0) / DUCK_SECONDS : fromLore(stack, WISDOM, DUCK_WISDOM);
         return new Info(percent(done), true, null, null);
      }
      double max = switch (id) {
         case "THUNDER_IN_A_BOTTLE_EMPTY" -> 50_000;
         case "STORM_IN_A_BOTTLE_EMPTY" -> 500_000;
         case "HURRICANE_IN_A_BOTTLE_EMPTY" -> 5_000_000;
         case "THUNDER_IN_A_BOTTLE", "STORM_IN_A_BOTTLE", "HURRICANE_IN_A_BOTTLE" -> 0;
         default -> -1;
      };
      if (max < 0) {
         return NONE;
      }
      if (max == 0) {
         return new Info(100, false, null, null);
      }
      double done = tag.contains("thunder_charge") ? tag.getDoubleOr("thunder_charge", 0) / max : fromLore(stack, CHARGE, max);
      return new Info(percent(done), false, null, null);
   }

   /** Rounded down, so 100% only shows when it is really done. */
   static int percent(double done) {
      return Math.max(0, Math.min(100, (int)(done * 100 + 1.0E-9)));
   }

   private static double fromLore(ItemStack stack, Pattern pattern, double max) {
      for (String line : ItemData.lore(stack)) {
         Matcher m = pattern.matcher(Skyblock.strip(line).trim());
         if (m.find()) {
            return Double.parseDouble(m.group(1).replace(",", "")) / max;
         }
      }
      return 0;
   }

   private static Info rod(ItemStack stack, CompoundTag tag) {
      String[] parts = new String[3];
      int[] colors = {PART_COLOR, PART_COLOR, PART_COLOR};
      boolean any = false;
      // The lore has the shown name (the Phantom Hook is called Spooky Hook) and the rarity colour.
      for (String line : ItemData.lore(stack)) {
         Matcher m = PART_LINE.matcher(Skyblock.strip(line).trim());
         if (m.matches()) {
            int i = m.group(2).equals("Hook") ? 0 : m.group(2).equals("Line") ? 1 : 2;
            parts[i] = shorten(m.group(1));
            colors[i] = lastColor(line);
            any = true;
         }
      }
      for (int i = 0; i < PARTS.length; i++) {
         String part = parts[i] != null ? "" : tag.getCompoundOrEmpty(PARTS[i]).getStringOr("part", "");
         if (!part.isEmpty()) {
            parts[i] = shorten(part);
            any = true;
         }
      }
      return any ? new Info(-1, false, parts, colors) : NONE;
   }

   /** "Hotspot" or "hotspot_hook" to "Ho": two letters tell every part of one type apart. */
   static String shorten(String name) {
      return name.length() < 2 ? name : Character.toUpperCase(name.charAt(0)) + name.substring(1, 2).toLowerCase(java.util.Locale.ROOT);
   }

   private static int lastColor(String line) {
      int color = PART_COLOR;
      for (int i = 0; i < line.length() - 1; i++) {
         if (line.charAt(i) == '§') {
            ChatFormatting f = ChatFormatting.getByCode(line.charAt(i + 1));
            TextColor c = f == null ? null : TextColor.fromLegacyFormat(f);
            if (c != null) {
               color = 0xFF000000 | c.getValue();
            }
         }
      }
      return color;
   }
}

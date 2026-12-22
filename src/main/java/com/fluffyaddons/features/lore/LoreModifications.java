package com.fluffyaddons.features.lore;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.FeatureManager;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.itemlist.ItemRepo;
import com.fluffyaddons.features.storageoverlay.StorageOverlay;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.TooltipDisplay;

/** Lore section: small modules that clean up or add to item tooltips. */
public final class LoreModifications {
   private LoreModifications() {
   }

   public static void registerAll() {
      FeatureManager.register(DrillParts.INSTANCE);
      FeatureManager.register(CompactLevelBars.INSTANCE);
      FeatureManager.register(EggBlocksWalked.INSTANCE);
      FeatureManager.register(StoragePreview.INSTANCE);
      FeatureManager.register(DyeHex.INSTANCE);
      FeatureManager.register(MidasBreakdown.INSTANCE);
      FeatureManager.register(PetCandy.INSTANCE);
   }

   public static boolean storagePreviewOn() {
      return StoragePreview.INSTANCE.isEnabled();
   }

   static String plain(Component c) {
      return Skyblock.strip(c.getString());
   }

   static String fmt(long v) {
      return String.format("%,d", v);
   }

   /** A Feature that edits tooltips of the items it applies to. */
   abstract static class LoreFeature extends Feature {
      LoreFeature(String id, String name, String desc) {
         super(id, name, desc, Category.LORE, false);
      }

      @Override
      public String icon() {
         return "✎";
      }

      abstract void modify(ItemStack stack, CompoundTag tag, List<Component> lines);

      @Override
      public void init() {
         ItemTooltipCallback.EVENT.register((stack, ctx, flag, lines) -> {
            if (!this.isEnabled() || !Skyblock.inSkyblock() || lines.isEmpty()) return;
            try {
               this.modify(stack, ItemData.tag(stack), lines);
            } catch (Throwable ignored) {
            }
         });
      }
   }

   /** Drill Parts: the three long part blocks on a drill become one line each. */
   static final class DrillParts extends LoreFeature {
      static final DrillParts INSTANCE = new DrillParts();
      private static final String[][] PARTS = {{"drill_part_fuel_tank", "Fuel Tank"}, {"drill_part_engine", "Drill Engine"}, {"drill_part_upgrade_module", "Upgrade Module"}};

      private DrillParts() {
         super("lore_drill", "Drill Parts", "Shows a drill's fuel tank, engine and upgrade module as three short lines");
      }

      @Override
      void modify(ItemStack stack, CompoundTag tag, List<Component> lines) {
         if (!tag.contains("drill_fuel")) return;
         int at = -1;
         for (int i = 1; i < lines.size(); i++) {
            if (plain(lines.get(i)).contains("Tank")) {
               at = i;
               break;
            }
         }
         if (at < 0) return;
         // Each part is a block of lines ending in an empty line.
         int end = at;
         for (int part = 0; part < 3 && end < lines.size(); part++) {
            while (end < lines.size() && !plain(lines.get(end)).isBlank()) end++;
            if (end < lines.size()) end++;
         }
         lines.subList(at, end).clear();
         int i = at;
         for (String[] p : PARTS) {
            String id = tag.getStringOr(p[0], "");
            Component val;
            if (id.isEmpty()) {
               val = Component.literal("§cNot Installed");
            } else {
               ItemRepo.Entry e = ItemRepo.get(id.toUpperCase());
               val = e != null ? e.stack().getHoverName() : Component.literal("§a" + id);
            }
            lines.add(i++, Component.literal("§7" + p[1] + ": ").append(val));
         }
         lines.add(i, Component.empty());
      }
   }

   /** Compact Level Bars: skill task lists show "Task (12/50 XP)" instead of a task line plus a progress bar. */
   static final class CompactLevelBars extends LoreFeature {
      static final CompactLevelBars INSTANCE = new CompactLevelBars();
      private static final Set<String> SCREENS = Set.of("Ways to Level Up", "Skill Related Tasks");
      private static final Pattern XP = Pattern.compile("([\\d,]+)/([\\d,]+)");

      private CompactLevelBars() {
         super("lore_levelbars", "Compact Level Bars", "Skill task lists show each task with its XP on one line");
      }

      @Override
      void modify(ItemStack stack, CompoundTag tag, List<Component> lines) {
         if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> s)) return;
         if (!SCREENS.contains(plain(s.getTitle()).trim()) || !plain(lines.get(0)).toLowerCase().endsWith(" tasks")) return;
         for (int i = 1; i < lines.size() - 1; i++) {
            if (!plain(lines.get(i)).trim().startsWith("▶")) continue;
            String next = plain(lines.get(i + 1)).trim();
            if (next.startsWith("▶")) continue;
            Matcher m = XP.matcher(next);
            if (!m.find()) continue;
            long cur = Long.parseLong(m.group(1).replace(",", ""));
            long req = Long.parseLong(m.group(2).replace(",", ""));
            Component task = lines.get(i).copy().withStyle(Style.EMPTY);
            lines.set(i, Component.literal("§8").append(task).append(Component.literal(" §8(" + (cur >= req ? "§a" : "§c") + fmt(cur) + "§8/§a" + fmt(req) + " §bXP§8)")));
            // Drop the progress lines that follow, up to the next blank or task line.
            int j = i + 1;
            while (j < lines.size()) {
               String p = plain(lines.get(j)).trim();
               if (p.isEmpty() || p.startsWith("▶")) break;
               lines.remove(j);
            }
            if (j < lines.size() && plain(lines.get(j)).isBlank() && j + 1 < lines.size() && plain(lines.get(j + 1)).trim().startsWith("▶")) {
               lines.remove(j);
            }
         }
      }
   }

   /** Prehistoric Egg: shows how many blocks it has been walked. */
   static final class EggBlocksWalked extends LoreFeature {
      static final EggBlocksWalked INSTANCE = new EggBlocksWalked();

      private EggBlocksWalked() {
         super("lore_egg", "Prehistoric Egg Blocks", "Shows how many blocks a Prehistoric Egg has been walked");
      }

      @Override
      void modify(ItemStack stack, CompoundTag tag, List<Component> lines) {
         if (!"PREHISTORIC_EGG".equals(tag.getStringOr("id", ""))) return;
         int walked = tag.getIntOr("blocks_walked", 0);
         int at = 1;
         while (at < lines.size() && !plain(lines.get(at)).isBlank()) at++;
         if (at >= lines.size()) at = lines.size();
         lines.add(at, Component.empty());
         lines.add(at + 1, Component.literal("§7Blocks Walked: §a" + fmt(walked)));
      }
   }

   /** Dye Hex: leather armour that hides its colour shows the hex code and a colour swatch. */
   static final class DyeHex extends LoreFeature {
      static final DyeHex INSTANCE = new DyeHex();

      private DyeHex() {
         super("lore_dyehex", "Dye Hex", "Shows the hex colour of dyed leather armour");
      }

      @Override
      void modify(ItemStack stack, CompoundTag tag, List<Component> lines) {
         DyedItemColor dye = stack.get(DataComponents.DYED_COLOR);
         if (dye == null) return;
         TooltipDisplay td = stack.get(DataComponents.TOOLTIP_DISPLAY);
         if (td != null && td.shows(DataComponents.DYED_COLOR)) return;
         int rgb = dye.rgb() & 0xFFFFFF;
         Component sq = Component.literal("█").withStyle(Style.EMPTY.withColor(rgb));
         Component label = Component.literal("§8Color: ");
         Component hex = Component.literal(String.format("§8#%06X", rgb));
         Component line = switch (Opts.i("lore_dyehex", "pos", 0)) {
            case 1 -> Component.empty().append(label).append(sq).append(" ").append(hex);
            case 2 -> Component.empty().append(label).append(hex).append(" ").append(sq);
            default -> Component.empty().append(sq).append(" ").append(label).append(hex);
         };
         lines.add(1, line);
      }

      @Override
      public Screen createSettingsScreen(Screen parent) {
         return new OptsScreen(parent, this, s -> s.dropdown("pos", "Swatch position", new String[]{"Left", "Middle", "Right"}, 0));
      }
   }

   /** Midas Bid Breakdown: Midas weapons show the original bid and the coins added on top. */
   static final class MidasBreakdown extends LoreFeature {
      static final MidasBreakdown INSTANCE = new MidasBreakdown();

      private MidasBreakdown() {
         super("lore_midas", "Midas Bid Breakdown", "Midas weapons show the original bid and added coins under Price paid");
      }

      @Override
      void modify(ItemStack stack, CompoundTag tag, List<Component> lines) {
         if (!tag.contains("additional_coins") || !tag.contains("winning_bid")) return;
         long bid = tag.getLongOr("winning_bid", 0L);
         long added = tag.getLongOr("additional_coins", 0L);
         for (int i = 1; i < lines.size(); i++) {
            if (plain(lines.get(i)).contains("Price paid: ")) {
               lines.add(i + 1, Component.literal("§8Original Bid: §6" + fmt(bid)));
               lines.add(i + 2, Component.literal("§8Added Coins: §6" + fmt(added)));
               return;
            }
         }
      }
   }

   /** Pet Candy: max-level pets show how much candy was used (Hypixel hides it at max level). */
   static final class PetCandy extends LoreFeature {
      static final PetCandy INSTANCE = new PetCandy();

      private PetCandy() {
         super("lore_petcandy", "Hidden Pet Candy", "Max level pets show how many Pet Candies were used");
      }

      @Override
      void modify(ItemStack stack, CompoundTag tag, List<Component> lines) {
         if (!"PET".equals(tag.getStringOr("id", ""))) return;
         String info = tag.getStringOr("petInfo", "");
         if (info.isEmpty()) return;
         JsonObject o = JsonParser.parseString(info).getAsJsonObject();
         int candy = o.has("candyUsed") ? o.get("candyUsed").getAsInt() : 0;
         if (candy <= 0) return;
         int max = -1;
         for (int i = 1; i < lines.size(); i++) {
            String p = plain(lines.get(i));
            if (p.endsWith("Pet Candy Used")) return;
            if (p.equals("MAX LEVEL")) max = i;
         }
         if (max < 0) return;
         lines.add(max, Component.empty());
         lines.add(max, Component.literal("§a(" + candy + "/10) Pet Candy Used"));
      }
   }

   /** Storage Preview: hovering an Ender Chest page or backpack in /storage shows its saved contents. */
   static final class StoragePreview extends Feature {
      static final StoragePreview INSTANCE = new StoragePreview();
      private static final Pattern ENDER = Pattern.compile("^Ender Chest Page (\\d+)$");
      private static final Pattern PACK = Pattern.compile("^Backpack Slot (\\d+)$");

      private StoragePreview() {
         super("lore_storage", "Storage Preview", "Hover an Ender Chest page or backpack in /storage to see what's inside (open each once first)", Category.LORE, false);
      }

      @Override
      public String icon() {
         return "▦";
      }

      @Override
      public void init() {
         ContainerHooks.OVERLAYS.add((s, g, mx, my) -> {
            if (!this.isEnabled() || !plain(s.getTitle()).contains("Storage")) return;
            Slot hov = ContainerHooks.hovered(s);
            if (hov == null || hov.getItem().isEmpty()) return;
            String name = plain(hov.getItem().getHoverName()).trim();
            Matcher m = ENDER.matcher(name);
            String key = null;
            if (m.matches()) key = String.format("E%02d", Integer.parseInt(m.group(1)));
            m = PACK.matcher(name);
            if (m.matches()) key = String.format("B%02d", Integer.parseInt(m.group(1)));
            if (key == null) return;
            List<ItemStack> items = StorageOverlay.savedPage(key);
            if (items == null || items.isEmpty()) return;
            int rows = (items.size() + 8) / 9;
            int w = 9 * 18 + 8, h = rows * 18 + 8;
            int x = ContainerHooks.left(s) - w - 4;
            if (x < 2) x = Math.max(2, mx - w - 8); // the item's own tooltip sits on the other side
            int y = Math.max(2, Math.min(my - h / 2, g.guiHeight() - h - 2));
            g.pose().pushMatrix();
            g.fill(x, y, x + w, y + h, 0xF0100010);
            g.fill(x, y, x + w, y + 1, 0xFF5000FF);
            g.fill(x, y + h - 1, x + w, y + h, 0xFF28007F);
            var font = Minecraft.getInstance().font;
            for (int i = 0; i < items.size(); i++) {
               int ix = x + 4 + (i % 9) * 18, iy = y + 4 + (i / 9) * 18;
               g.fill(ix, iy, ix + 16, iy + 16, 0x30FFFFFF);
               ItemStack st = items.get(i);
               if (st.isEmpty()) continue;
               g.item(st, ix, iy);
               g.itemDecorations(font, st, ix, iy);
            }
            g.pose().popMatrix();
         });
      }
   }
}

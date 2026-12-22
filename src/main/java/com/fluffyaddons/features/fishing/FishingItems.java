package com.fluffyaddons.features.fishing;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Skyblock;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;

/**
 * Fishing Items: marks junk books and drops that came recombobulated, and tidies fishing rod tooltips.
 * After Feesh by Sleepy-Panda (Apache-2.0).
 */
public final class FishingItems extends Feature {
   public static final FishingItems INSTANCE = new FishingItems();
   private static final String ID = "fishingitems";
   private static final int MAX_KILLS = 15_000;
   private static final Pattern PART = Pattern.compile("^[ථꨃ࿉] .+ (Hook|Line|Sinker)$");
   /** Drops that can fall already recombobulated, which sell for more. */
   private static final String[] RECOMB = {"Slug Boots", "Moogma Leggings", "Flaming Chestplate", "Taurus Helmet", "Blade of the Volcano", "Staff of the Volcano",
      "Fairy's Polo", "Fairy's Fedora", "Fairy's Trousers", "Fairy's Galoshes", "Squid Boots", "Rabbit Hat", "Water Hydra Head", "Lucky Hoof", "Tiki Mask"};

   private enum Mark { NONE, TRASH, RECOMB }

   public static final class Cfg {
      public String books = "Corruption I, Corruption 1";
   }

   private static Cfg cfg;
   private static Set<String> books;
   /** Read once per stack: the server sends a new stack whenever an item changes. */
   private static final Map<ItemStack, Mark> CACHE = new WeakHashMap<>();

   private FishingItems() {
      super(ID, "Fishing Items", "Marks junk enchanted books and recombobulated drops, shortens rod part tooltips and shows Expertise kills", Category.FISHING, false);
   }

   @Override
   public String icon() {
      return "◈";
   }

   private static Cfg cfg() {
      if (cfg == null) {
         cfg = JsonConfig.load("fishing_items", Cfg.class, Cfg::new);
         if (cfg.books == null) cfg.books = "";
      }
      return cfg;
   }

   private static Set<String> books() {
      if (books == null) {
         books = new HashSet<>();
         for (String b : cfg().books.split(",")) if (!b.isBlank()) books.add(b.trim().toLowerCase(Locale.ROOT));
      }
      return books;
   }

   @Override
   public void init() {
      ContainerHooks.SLOT_PRE.add((screen, g, slot) -> {
         if (mark(slot.getItem()) == Mark.TRASH && Opts.b(ID, "trash", true)) g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x90FF0000);
      });
      ContainerHooks.SLOT_POST.add((screen, g, slot) -> {
         if (mark(slot.getItem()) == Mark.RECOMB && Opts.b(ID, "recomb", true)) flag(g, slot.x, slot.y);
      });
      ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
         if (!this.isEnabled() || !(stack.getItem() instanceof FishingRodItem) || !Skyblock.inSkyblock()) return;
         if (Opts.b(ID, "parts", true)) shorten(lines);
         if (Opts.b(ID, "expertise", true)) kills(stack, lines);
      });
   }

   private static void flag(GuiGraphicsExtractor g, int x, int y) {
      Font f = Minecraft.getInstance().font;
      g.pose().pushMatrix();
      g.pose().translate(x, y);
      g.pose().scale(0.75F, 0.75F);
      g.text(f, "R", 0, 0, 0xFF54FCFC, true);
      g.pose().popMatrix();
   }

   private static Mark mark(ItemStack s) {
      if (s.isEmpty() || !INSTANCE.isEnabled() || !Skyblock.inSkyblock()) return Mark.NONE;
      Mark m = CACHE.get(s);
      if (m == null) CACHE.put(s, m = read(s));
      return m;
   }

   private static Mark read(ItemStack s) {
      CompoundTag tag = ItemData.tag(s);
      if (tag.getStringOr("id", "").equals("ENCHANTED_BOOK")) {
         List<String> lore = ItemData.lore(s);
         return !lore.isEmpty() && books().contains(Skyblock.strip(lore.get(0)).trim().toLowerCase(Locale.ROOT)) ? Mark.TRASH : Mark.NONE;
      }
      if (tag.getIntOr("rarity_upgrades", 0) != 1) return Mark.NONE;
      String name = Skyblock.strip(s.getHoverName().getString());
      for (String r : RECOMB) if (name.contains(r)) return Mark.RECOMB;
      return Mark.NONE;
   }

   private static boolean part(Component c) {
      return PART.matcher(Skyblock.strip(c.getString()).trim()).matches();
   }

   /** Keeps only the names of the hook, line and sinker. */
   private static void shorten(List<Component> lines) {
      int first = -1, last = -1;
      for (int i = 0; i < lines.size(); i++) {
         if (!part(lines.get(i))) continue;
         if (first < 0) first = i;
         last = i;
      }
      if (first < 0) return;
      int end = last + 1;
      while (end < lines.size() && !Skyblock.strip(lines.get(end).getString()).isBlank()) end++;
      // No blank line after the last part: only what is between the parts goes.
      if (end == lines.size()) end = last + 1;
      for (int i = end - 1; i > first; i--) if (!part(lines.get(i))) lines.remove(i);
   }

   private static void kills(ItemStack s, List<Component> lines) {
      CompoundTag tag = ItemData.tag(s);
      if (!tag.getCompoundOrEmpty("enchantments").contains("expertise")) return;
      int n = tag.getIntOr("expertise_kills", 0);
      lines.add(Component.literal(n >= MAX_KILLS ? "§7Expertise kills: §b" + Fishing.num(n) + " §8(Maxed)" : "§7Expertise kills: §f" + Fishing.num(n) + " §7/ §b" + Fishing.num(MAX_KILLS)));
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .toggle("trash", "Red slot on junk books", true)
         .text("Junk books", "Corruption I, ...", 400, () -> cfg().books, v -> cfg().books = v)
         .toggle("recomb", "R on drops that came recombobulated", true)
         .header("Rod tooltip")
         .toggle("parts", "Only names of rod parts", true)
         .toggle("expertise", "Expertise kills", true)
         .onSave(() -> {
            books = null;
            CACHE.clear();
            JsonConfig.save("fishing_items", cfg());
         })
         .onReset(() -> cfg().books = new Cfg().books));
   }
}

package com.fluffyaddons.features.gambling;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.features.diana.DianaDrops;
import com.fluffyaddons.features.itemlist.ItemRepo;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.itemvalue.ItemValue;
import com.fluffyaddons.features.profileviewer.PvModels;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * RNG Drop Totem: when you get an RNG drop, chat is hidden and a totem pops up like Minecraft's totem animation, snaps in
 * half and the drop comes out of it with giant text in its rarity's colour. Also plays for Crystal Nucleus and Diana drops.
 */
public final class RngDropTotem extends Feature {
   private static final java.util.regex.Pattern RX_FMT = java.util.regex.Pattern.compile("§.");
   private static final java.util.regex.Pattern RX_NONALNUM = java.util.regex.Pattern.compile("[^A-Z0-9]+");
   private static final java.util.regex.Pattern RX_EDGE = java.util.regex.Pattern.compile("^_|_$");
   private static final java.util.regex.Pattern RX_DIGITS = java.util.regex.Pattern.compile("\\d+");
   public static final RngDropTotem INSTANCE = new RngDropTotem();
   private static final String ID = "rngdroptotem";
   /** Drop messages, strongest last. Group 1 = kind, group 2 = the rest (item and magic find). */
   private static final Pattern DROP = Pattern.compile(
      "^((?:PRAY TO RNGESUS|RNGESUS INCARNATE|CRAZY RARE|VERY RARE|INSANE|RARE|PET|ENCHANTED BOOK) (?:DROP|REWARD)!) +(.+)$");
   /** Crystal Nucleus loot: a header, item lines indented by four spaces, then a line of ▬ (same format SkyHanni reads). */
   private static final Pattern NUCLEUS_START = Pattern.compile("^\\s*CRYSTAL NUCLEUS LOOT BUNDLE.*");
   private static final Pattern NUCLEUS_END = Pattern.compile("^▬{20,}$");
   private static final Pattern AMOUNT_AFTER = Pattern.compile("^(.+?) x([\\d,]+)$");
   private static final Pattern AMOUNT_BEFORE = Pattern.compile("^([\\d,]+)x (.+)$");
   private static final Pattern AMOUNT = Pattern.compile("^(\\d[\\d,]*)x | x(\\d[\\d,]*)$");
   private static final Pattern BOOK = Pattern.compile("^Enchanted Book \\((.+)\\)$");
   private static final Pattern MAGIC_FIND = Pattern.compile("\\s*\\(\\+[^)]*Magic Find\\)\\s*$");
   private static final String[][] SAMPLES = {
      {"RARE DROP!", "6", "§9Foul Flesh"},
      {"VERY RARE DROP!", "5", "§5Overflux Capacitor"},
      {"CRAZY RARE DROP!", "d", "§6Judgement Core"},
      {"PET DROP!", "6", "§dBlack Cat"},
      {"PRAY TO RNGESUS DROP!", "d", "§6Shard of the Shredded"},
      {"CRAZY RARE DROP!", "d", "§9Enchanted Book", "§d§lSoul Eater I"},
   };
   private static final String[][] DIANA_SAMPLES = {
      {"RARE DROP!", "6", "§9Enchanted Book", "§d§lChimera I"},
      {"RARE DROP!", "6", "§6Daedalus Stick"},
      {"RARE DROP!", "6", "§5Minos Relic"},
   };

   public enum Rarity {
      COMMON("COMMON", 0xFFFFFFFF, false), UNCOMMON("UNCOMMON", 0xFF55FF55, false), RARE("RARE", 0xFF5555FF, false),
      EPIC("EPIC", 0xFFAA00AA, false), LEGENDARY("LEGENDARY", 0xFFFFAA00, false), MYTHIC("MYTHIC", 0xFFFF55FF, true),
      DIVINE("DIVINE", 0xFF55FFFF, true), SPECIAL("SPECIAL", 0xFFFF5555, true), VERY_SPECIAL("VERY SPECIAL", 0xFFAA0000, true);

      final String label;
      final int color;
      final boolean rainbow;

      Rarity(String label, int color, boolean rainbow) {
         this.label = label;
         this.color = color;
         this.rainbow = rainbow;
      }

      static Rarity of(char code) {
         return switch (Character.toLowerCase(code)) {
            case 'a' -> UNCOMMON;
            case '9' -> RARE;
            case '5' -> EPIC;
            case '6' -> LEGENDARY;
            case 'd' -> MYTHIC;
            case 'b' -> DIVINE;
            case 'c' -> SPECIAL;
            case '4' -> VERY_SPECIAL;
            default -> COMMON;
         };
      }
   }

   /** The "Minimum item value" slider's steps; the first one is off. */
   private static final double[] MIN_VALUES = {0, 1e6, 2e6, 3e6, 5e6, 7.5e6, 10e6, 15e6, 20e6, 30e6, 50e6, 75e6, 100e6, 150e6, 200e6,
      300e6, 500e6, 750e6, 1e9, 1.5e9, 2e9, 3e9, 5e9, 10e9, 20e9, 50e9, 100e9};

   /** Drops worth less than this don't play; 0 when the slider is off. */
   private static double minValue() {
      return MIN_VALUES[Math.clamp(Opts.i(ID, "minValue", 0), 0, MIN_VALUES.length - 1)];
   }

   /** A value of 0 means no price is known (brand new item, or prices not loaded yet), which plays rather than be missed. */
   private static boolean valuable(double value) {
      return value <= 0 || value >= minValue();
   }

   /** What a drop message's item is worth, or 0 when unknown. */
   private static double value(ItemStack real, String coloured, String enchant, int amount) {
      String key = real == null ? null : ItemValue.priceKey(real);
      double v = key == null ? 0 : ItemValue.unitPrice(key, false);
      String name = RX_FMT.matcher(enchant != null ? enchant : coloured).replaceAll("").trim();
      if (v <= 0 && enchant != null) {
         ItemRepo.Entry e = enchantEntry(name);
         int sp = name.lastIndexOf(' ');
         int level = sp < 0 ? -1 : List.of(ROMAN).indexOf(name.substring(sp + 1)) + 1;
         if (e != null) v = ItemValue.unitPrice(e.id, false);
         else if (level > 0) {
            String id = idGuess(name.substring(0, sp)) + ";" + level;
            v = ItemValue.unitPrice(id, false);
            if (v <= 0) v = ItemValue.unitPrice("ULTIMATE_" + id, false);
         }
      } else if (v <= 0 && !isBook(coloured)) {
         // A pet's price depends on its rarity, which is the colour of its name.
         int tier = "fa956d".indexOf(Character.toLowerCase(coloured.charAt(1)));
         if (tier >= 0) v = ItemValue.unitPrice(idGuess(name) + ";" + tier, false);
         if (v <= 0) {
            ItemRepo.Entry e = repoEntry(name);
            v = ItemValue.unitPrice(e != null ? e.id : idGuess(name), false);
         }
      }
      return v * amount;
   }

   private static final String CODES = "0123456789abcdef";
   private static final int[] RGB = {0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
      0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF};

   private static int rgb(char code) {
      int i = CODES.indexOf(Character.toLowerCase(code));
      return 0xFF000000 | (i < 0 ? 0xFFAA00 : RGB[i]);
   }

   private TotemSnap current;
   private long start;
   private final Deque<TotemSnap> queue = new ArrayDeque<>();
   private int sample;

   private RngDropTotem() {
      super(ID, "RNG Drop Totem", "On an RNG drop, hides chat and a totem pops, snaps in half and your drop comes out with its name in giant text", Category.GAMBLING, false);
   }

   @Override
   public String icon() {
      return "✦";
   }

   /** True while the animation plays and chat should be hidden. */
   public static boolean hidingChat() {
      return INSTANCE.current != null && Opts.b(ID, "hideChat", true);
   }

   private static int drops(String kind) {
      if (kind.startsWith("PRAY TO RNGESUS") || kind.startsWith("RNGESUS INCARNATE")) return 3;
      if (kind.startsWith("CRAZY RARE") || kind.startsWith("INSANE")) return 2;
      if (kind.startsWith("VERY RARE")) return 1;
      return 0;
   }

   /** The message as one string with § colour codes, from its styles (and any codes already in its text). */
   private static String legacy(Component message) {
      StringBuilder sb = new StringBuilder();
      message.visit((Style style, String text) -> {
         TextColor c = style.getColor();
         if (c != null) {
            for (int i = 0; i < 16; i++) {
               if (RGB[i] == c.getValue()) {
                  sb.append('§').append(CODES.charAt(i));
                  break;
               }
            }
         }
         sb.append(text);
         return Optional.empty();
      }, Style.EMPTY);
      return sb.toString();
   }

   private boolean nucleus;
   private int nucleusLines;
   private final List<String[]> nucleusLoot = new ArrayList<>();

   /** Reads a Crystal Nucleus loot message; true while the line belonged to it. */
   private boolean nucleusLine(String line) {
      String t = line.trim();
      if (NUCLEUS_START.matcher(t).matches()) {
         this.nucleus = true;
         this.nucleusLines = 0;
         this.nucleusLoot.clear();
         ItemRepo.load(false);
         return true;
      }
      if (!this.nucleus) return false;
      if (++this.nucleusLines > 40) {
         this.nucleus = false;
         return false;
      }
      if (NUCLEUS_END.matcher(t).matches()) {
         if (!this.nucleusLoot.isEmpty()) {
            this.nucleus = false;
            this.nucleusDone();
         }
         return true;
      }
      if (!line.startsWith("    ") || t.isEmpty() || t.contains(" Powder") || t.equals("REWARDS")) return true;
      String name = t, amount = "1";
      Matcher a = AMOUNT_AFTER.matcher(t);
      Matcher b = AMOUNT_BEFORE.matcher(t);
      if (a.matches()) {
         name = a.group(1);
         amount = a.group(2);
      } else if (b.matches()) {
         name = b.group(2);
         amount = b.group(1);
      }
      this.nucleusLoot.add(new String[]{name.trim(), amount.replace(",", "")});
      return true;
   }

   /** Plays the totem for the nucleus run's most valuable item (or only when it's worth 1M+, by the setting). */
   private void nucleusDone() {
      int mode = Opts.i(ID, "nucleus", 1);
      if (mode == 0 || this.nucleusLoot.isEmpty()) return;
      String best = null, bestEnchant = null;
      double bestValue = -1;
      for (String[] l : this.nucleusLoot) {
         String name = l[0], enchant = null;
         Matcher bm = BOOK.matcher(name);
         if (bm.matches()) enchant = bm.group(1);
         ItemRepo.Entry e = enchant != null ? enchantEntry(enchant) : repoEntry(name);
         String id = e != null ? e.id : idGuess(name);
         double v;
         try {
            v = ItemValue.unitPrice(id, false) * Double.parseDouble(l[1]);
         } catch (NumberFormatException ex) {
            v = 0;
         }
         if (v > bestValue) {
            bestValue = v;
            best = enchant != null ? "Enchanted Book" : name;
            bestEnchant = enchant;
         }
      }
      this.nucleusLoot.clear();
      if (best == null || (mode == 1 && bestValue < 1_000_000) || !valuable(bestValue)) return;
      ItemRepo.Entry e = bestEnchant != null ? enchantEntry(bestEnchant) : repoEntry(best);
      char code = e != null && e.name.length() > 1 && e.name.charAt(0) == '§' && !isBook(best) ? e.name.charAt(1) : bestEnchant != null ? '9' : 'f';
      Object[] hov = new Object[2];
      this.play("NUCLEUS LOOT!", '5', "§" + code + best, hov, bestEnchant == null ? null : "§9" + bestEnchant, 0);
   }

   private void onChat(Component message) {
      if (this.nucleusLine(PlainText.of(message))) return;
      String raw = legacy(message);
      StringBuilder plain = new StringBuilder();
      StringBuilder colors = new StringBuilder();
      char color = 'f';
      for (int i = 0; i < raw.length(); i++) {
         char ch = raw.charAt(i);
         if (ch == '§' && i + 1 < raw.length()) {
            char code = Character.toLowerCase(raw.charAt(++i));
            if ("0123456789abcdef".indexOf(code) >= 0) color = code;
            else if (code == 'r') color = 'f';
            continue;
         }
         plain.append(ch);
         colors.append(color);
      }
      String s = plain.toString().trim();
      int lead = plain.indexOf(s);
      DianaDrops.Drop diana = DianaDrops.read(s);
      if (diana != null) {
         this.dianaDrop(diana, message, plain, colors, lead);
         return;
      }
      Matcher m = DROP.matcher(s);
      if (!m.matches()) return;
      String kind = m.group(1);
      if (drops(kind) < Opts.i(ID, "types", 0)) return;
      String rest = MAGIC_FIND.matcher(m.group(2)).replaceAll("").trim();
      if (rest.startsWith("(") && rest.endsWith(")")) rest = rest.substring(1, rest.length() - 1).trim();
      String name = rest.replaceAll("^\\d[\\d,]*x ", "").replaceAll(" x\\d[\\d,]*$", "").trim();
      if (name.isEmpty()) return;
      int amount = 1;
      Matcher count = AMOUNT.matcher(rest);
      if (count.find()) {
         String digits = (count.group(1) != null ? count.group(1) : count.group(2)).replace(",", "");
         if (digits.length() < 9) amount = Integer.parseInt(digits);
      }
      int at = plain.indexOf(name, lead + m.start(2));
      char nameColor = at >= 0 ? colors.charAt(at) : 'f';
      char kindColor = colors.length() > lead ? colors.charAt(lead) : '6';
      this.play(kind, kindColor, "§" + nameColor + name, hover(message), null, amount);
   }

   /** Whether a plain "RARE DROP!" gets the animation, so Rare Fishing Drops can leave its own title out. */
   public static boolean playsRareDrop(String priceKey, int amount) {
      return INSTANCE.isEnabled() && Opts.i(ID, "types", 0) == 0 && Opts.i(ID, "rarity", 0) == 0
         && (minValue() <= 0 || valuable(ItemValue.unitPrice(priceKey, false) * amount));
   }

   /** Whether a Diana drop gets the animation, so the Diana Profit Tracker can leave its own title out. */
   public static boolean playsFor(String dianaId) {
      int mode = Opts.i(ID, "diana", 1);
      return INSTANCE.isEnabled() && mode > 0 && DianaDrops.worth(dianaId, Math.max(mode == 1 ? 1_000_000 : 0, minValue()));
   }

   /**
    * Plays the totem for a Diana drop. Those all say "RARE DROP!", feathers and Chimeras alike, so what they are worth
    * decides instead of the kind of drop.
    */
   private void dianaDrop(DianaDrops.Drop drop, Component message, StringBuilder plain, StringBuilder colors, int lead) {
      if (!playsFor(drop.id())) return;
      String name = drop.name();
      String enchant = null;
      Matcher book = BOOK.matcher(name);
      if (book.matches()) {
         int at = plain.indexOf(book.group(1));
         char c = at >= 0 ? colors.charAt(at) : '9';
         enchant = "§" + c + (c == 'd' ? "§l" : "") + book.group(1);
         name = "Enchanted Book";
      }
      int at = plain.indexOf(name, Math.max(0, lead));
      char nameColor = at >= 0 ? colors.charAt(at) : '6';
      this.play(drop.kind(), colors.length() > lead ? colors.charAt(lead) : '6', "§" + nameColor + name, hover(message), enchant, 0);
   }

   /** A drop whose look can still get better: the real item once it lands in the inventory, or the repo's once loaded. */
   private static final class Pending {
      final TotemSnap snap;
      final String coloured;
      final boolean book;
      final boolean watchInventory;
      final Map<String, Integer> before;
      String enchant;
      boolean real;
      boolean fromRepo;
      boolean priced;
      int ticks;

      Pending(TotemSnap snap, String coloured, String enchant, boolean real, boolean watchInventory) {
         this.snap = snap;
         this.coloured = coloured;
         this.book = isBook(coloured);
         this.enchant = enchant;
         this.real = real;
         this.watchInventory = watchInventory;
         this.before = watchInventory ? inventory() : Map.of();
      }
   }

   private final List<Pending> pending = new ArrayList<>();

   private static boolean isBook(String coloured) {
      return RX_FMT.matcher(coloured).replaceAll("").trim().equalsIgnoreCase("Enchanted Book");
   }

   /** Inventory items by name + first lore line, to spot the drop when it arrives. */
   private static Map<String, Integer> inventory() {
      Map<String, Integer> m = new HashMap<>();
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null) return m;
      for (ItemStack st : mc.player.getInventory().getNonEquipmentItems()) {
         if (!st.isEmpty()) m.merge(key(st), st.getCount(), Integer::sum);
      }
      return m;
   }

   private static String key(ItemStack st) {
      List<String> lore = ItemData.lore(st);
      return Skyblock.strip(st.getHoverName().getString()) + "|" + (lore.isEmpty() ? "" : Skyblock.strip(lore.get(0)));
   }

   /** The item a chat message shows when you hover it, if it has one. */
   private static Object[] hover(Component message) {
      Object[] out = new Object[2];
      message.visit((Style style, String text) -> {
         HoverEvent h = style.getHoverEvent();
         if (h instanceof HoverEvent.ShowItem si && out[0] == null) {
            try {
               out[0] = si.item().create();
            } catch (Exception ignored) {
            }
         } else if (h instanceof HoverEvent.ShowText st && out[1] == null) {
            out[1] = st.value();
         }
         return Optional.empty();
      }, Style.EMPTY);
      return out;
   }

   /** The book's enchant from a hover text: the first line after the name. */
   private static String enchantFromText(Component text) {
      String[] lines = ItemData.formatted(text).split("\n");
      for (int i = 1; i < lines.length; i++) {
         String p = Skyblock.strip(lines[i]).trim();
         if (!p.isEmpty()) return lines[i].trim();
      }
      return null;
   }

   private static String firstLore(ItemStack st) {
      List<String> lore = ItemData.lore(st);
      for (String l : lore) {
         if (!Skyblock.strip(l).trim().isEmpty()) return l.trim();
      }
      return null;
   }

   /** The item repository's version of a drop (with the SkyBlock pack's model), or null if it isn't known (yet). */
   private static ItemStack repoStack(String name) {
      ItemRepo.Entry hit = repoEntry(name);
      if (hit == null) return null;
      ItemStack st = hit.stack().copy();
      Identifier model = PvModels.find(hit.id.replace(':', '-'));
      if (model != null) st.set(DataComponents.ITEM_MODEL, model);
      return st;
   }

   /** The item repository's entry for a drop name, or null if it isn't known (yet). */
   private static ItemRepo.Entry repoEntry(String name) {
      if (!ItemRepo.ready()) {
         ItemRepo.load(false);
         return null;
      }
      String plain = RX_FMT.matcher(name).replaceAll("").trim();
      String lower = plain.toLowerCase(Locale.ROOT);
      // By SkyBlock id first: the repo's display name can differ from the chat name (Shard of the Shredded is "Shredded Sinew").
      ItemRepo.Entry hit = ItemRepo.get(idGuess(plain));
      if (hit == null) hit = enchantEntry(plain);
      if (hit == null) {
         ItemRepo.Entry pet = null;
         for (ItemRepo.Entry e : ItemRepo.all()) {
            if (e.plainName.equals(lower) && e.kind != ItemRepo.Kind.MOB && e.kind != ItemRepo.Kind.NPC) {
               if (e.kind == ItemRepo.Kind.ITEM || e.kind == ItemRepo.Kind.ENCHANT) {
                  hit = e;
                  break;
               }
               if (hit == null) hit = e;
            }
            if (pet == null && e.kind == ItemRepo.Kind.PET && e.plainName.endsWith("] " + lower)) pet = e;
         }
         if (hit == null) hit = pet;
      }
      return hit;
   }

   private static String idGuess(String name) {
      return RX_EDGE.matcher(RX_NONALNUM.matcher(name.toUpperCase(Locale.ROOT).replace("'", "")).replaceAll("_")).replaceAll("");
   }

   private static final String[] ROMAN = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};

   /** An enchant name like "Soul Eater I" as its book in the repo (SOUL_EATER;1 or ULTIMATE_SOUL_EATER;1). */
   private static ItemRepo.Entry enchantEntry(String name) {
      int sp = name.lastIndexOf(' ');
      if (sp < 0) return null;
      String num = name.substring(sp + 1);
      int level = -1;
      for (int i = 0; i < ROMAN.length; i++) if (ROMAN[i].equals(num)) level = i + 1;
      if (level < 0 && RX_DIGITS.matcher(num).matches()) level = Integer.parseInt(num);
      if (level < 0) return null;
      String base = idGuess(name.substring(0, sp));
      ItemRepo.Entry e = ItemRepo.get(base + ";" + level);
      return e != null ? e : ItemRepo.get("ULTIMATE_" + base + ";" + level);
   }

   /** Best item for a drop right now: an enchant's book, the repo's item, or a stand-in until one is known. */
   private static ItemStack resolve(String coloured, String enchant, boolean[] fromRepo) {
      ItemStack st = enchant != null ? repoStack(enchant) : null;
      if (st == null) st = repoStack(coloured);
      fromRepo[0] = st != null;
      if (st == null) st = new ItemStack(isBook(coloured) ? Items.ENCHANTED_BOOK : Items.PAPER);
      st.set(DataComponents.CUSTOM_NAME, Component.literal(enchant != null ? enchant : coloured));
      return st;
   }

   private static String titleFor(String coloured, String enchant) {
      return enchant != null ? enchant : coloured;
   }

   private static String subtitleFor(String coloured, String enchant) {
      return enchant != null ? coloured : null;
   }

   /** {@code amount} is 0 when the caller has already checked the drop's value. */
   private void play(String kind, char kindColor, String colouredName, Object[] hov, String presetEnchant, int amount) {
      Rarity rarity = Rarity.of(colouredName.charAt(1));
      if (rarity.ordinal() < Opts.i(ID, "rarity", 0)) return;
      int kc = rgb(kindColor);
      Minecraft mc = Minecraft.getInstance();
      mc.execute(() -> {
         ItemStack real = hov[0] instanceof ItemStack st && !st.isEmpty() ? st.copy() : null;
         String enchant = presetEnchant;
         if (enchant == null && isBook(colouredName)) {
            if (real != null) enchant = firstLore(real);
            if (enchant == null && hov[1] instanceof Component c) enchant = enchantFromText(c);
         }
         if (amount > 0 && minValue() > 0 && !valuable(value(real, colouredName, enchant, amount))) return;
         boolean[] repo = {false};
         ItemStack drop = real != null ? real : resolve(colouredName, enchant, repo);
         TotemSnap snap = this.snap(drop, colouredName, enchant, kind, kc, rarity);
         Pending p = new Pending(snap, colouredName, enchant, real != null, true);
         p.fromRepo = repo[0];
         this.pending.add(p);
         if (this.current == null) this.begin(snap);
         else if (this.queue.size() < 3) this.queue.add(snap);
      });
   }

   private TotemSnap snap(ItemStack drop, String coloured, String enchant, String kind, int kindColor, Rarity rarity) {
      return new TotemSnap(drop, titleFor(coloured, enchant), subtitleFor(coloured, enchant), kind, kindColor, rarity,
         Opts.n(ID, "time", 4), Opts.n(ID, "size", 5), Opts.b(ID, "sounds", true), Opts.b(ID, "particles", true), Opts.i(ID, "quality", 0) == 0);
   }

   /** Swaps in a better look for drops still playing: the real item from your inventory, or the repo's once loaded. */
   private void tickPending() {
      if (this.pending.isEmpty()) return;
      Minecraft mc = Minecraft.getInstance();
      Map<String, Integer> now = null;
      for (Iterator<Pending> it = this.pending.iterator(); it.hasNext(); ) {
         Pending p = it.next();
         if (++p.ticks > 100 || (p.snap != this.current && !this.queue.contains(p.snap))) {
            it.remove();
            continue;
         }
         if (p.watchInventory && !p.real && mc.player != null && p.ticks % 4 == 0) {
            if (now == null) now = inventory();
            String want = Skyblock.strip(p.coloured).trim();
            for (ItemStack st : mc.player.getInventory().getNonEquipmentItems()) {
               if (st.isEmpty()) continue;
               String k = key(st);
               if (!k.startsWith(want + "|") || now.getOrDefault(k, 0) <= p.before.getOrDefault(k, 0)) continue;
               p.real = true;
               p.priced = false;
               p.snap.setDrop(st.copyWithCount(1));
               if (p.book && p.enchant == null) {
                  p.enchant = firstLore(st);
                  p.snap.setTitle(titleFor(p.coloured, p.enchant), subtitleFor(p.coloured, p.enchant));
               }
               break;
            }
         }
         if (!p.priced && p.ticks % 10 == 1) p.priced = price(p);
         if (!p.real && !p.fromRepo && ItemRepo.ready()) {
            boolean[] repo = {false};
            ItemStack st = resolve(p.coloured, p.enchant, repo);
            if (repo[0]) {
               p.fromRepo = true;
               p.snap.setDrop(st);
            }
         }
      }
   }

   /** Shows what the drop is worth (Bazaar sell price or lowest BIN) when it has a price. */
   private static boolean price(Pending p) {
      ItemStack st = p.snap.drop();
      String key = ItemValue.priceKey(st);
      double v = key == null ? 0 : ItemValue.unitPrice(key, false);
      if (v <= 0 && p.enchant != null) {
         ItemRepo.Entry e = enchantEntry(RX_FMT.matcher(p.enchant).replaceAll("").trim());
         if (e != null) v = ItemValue.unitPrice(e.id, false);
      }
      if (v <= 0) v = ItemValue.unitPrice(idGuess(RX_FMT.matcher(p.coloured).replaceAll("").trim()), false);
      if (v <= 0) return false;
      p.snap.setPrice(ItemValue.shortNum(v));
      return true;
   }

   private void begin(TotemSnap snap) {
      this.current = snap;
      this.start = System.currentTimeMillis();
      Minecraft mc = Minecraft.getInstance();
      if (Opts.b(ID, "particles", true) && mc.player != null) mc.particleEngine.createTrackingEmitter(mc.player, ParticleTypes.TOTEM_OF_UNDYING, 30);
   }

   private void finish() {
      this.current = null;
      TotemSnap next = this.queue.poll();
      if (next != null) this.begin(next);
   }

   @Override
   public void init() {
      ChatBus.listen((message, overlay) -> {
         if (!overlay && this.isEnabled()) this.onChat(message);
      });
      Guard.endTick(mc -> this.tickPending());
      ClientPlayConnectionEvents.JOIN.register((h, sender, mc) -> {
         if (this.isEnabled()) {
            ItemRepo.load(false);
            if (minValue() > 0) ItemValue.unitPrice(null, false);
         }
      });
      Guard.hudReplace(VanillaHudElements.CHAT, old -> (g, d) -> {
         if (!hidingChat()) old.extractRenderState(g, d);
      });
      Guard.hudLast(FluffyAddons.id("rng_drop_totem"), (g, d) -> {
         if (this.current == null) return;
         Minecraft mc = Minecraft.getInstance();
         if (mc.gui.screen() instanceof GamblingPreview) return;
         long t = System.currentTimeMillis() - this.start;
         if (t > this.current.duration()) {
            this.finish();
            return;
         }
         this.current.draw(g, mc.font, g.guiWidth(), g.guiHeight(), t);
      });
   }

   /** Plays the next sample drop on a test screen over the settings. */
   private void test(Screen parent, String[][] samples) {
      String[] s = samples[this.sample++ % samples.length];
      String enchant = s.length > 3 ? s[3] : null;
      boolean[] repo = {false};
      TotemSnap snap = this.snap(resolve(s[2], enchant, repo), s[2], enchant, s[0], rgb(s[1].charAt(0)), Rarity.of(s[2].charAt(1)));
      Pending p = new Pending(snap, s[2], enchant, false, false);
      p.fromRepo = repo[0];
      this.pending.add(p);
      this.queue.clear();
      this.begin(snap);
      Minecraft.getInstance().gui.setScreen(new GamblingPreview(parent, snap.duration(), -1, (g, font, w, h, t) -> snap.draw(g, font, w, h, t)) {
         @Override
         public void removed() {
            super.removed();
            if (RngDropTotem.this.current == snap) RngDropTotem.this.current = null;
         }
      });
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      ItemRepo.load(false);
      OptsScreen[] self = new OptsScreen[1];
      self[0] = new OptsScreen(parent, this, s -> s
         .button("Test", "▶ Play", () -> this.test(self[0], SAMPLES))
         .button("Test a Diana drop", "▶ Play", () -> this.test(self[0], DIANA_SAMPLES))
         .dropdown("quality", "Quality", new String[]{"High (lots of effects)", "Low (no particles or effects)"}, 0)
         .dropdown("types", "Drops", new String[]{"All (RARE DROP! and up)", "VERY RARE DROP! and up", "CRAZY RARE DROP! and up", "PRAY TO RNGESUS only"}, 0)
         .dropdown("nucleus", "Crystal Nucleus loot", new String[]{"Off", "Best item, if worth 1M+", "Always the best item"}, 1)
         .dropdown("diana", "Diana drops", new String[]{"Off", "If worth 1M+", "All, feathers too"}, 1)
         .dropdown("rarity", "Minimum item rarity", new String[]{"Common", "Uncommon", "Rare", "Epic", "Legendary", "Mythic"}, 0)
         .slider("minValue", "Minimum item value", 0, MIN_VALUES.length - 1, 1, 0,
            v -> v < 1 ? "Off" : ItemValue.shortNum(MIN_VALUES[(int)Math.round(v)]) + "+")
         .toggle("hideChat", "Hide chat during the animation", true)
         .toggle("particles", "Totem particles around you", true)
         .toggle("sounds", "Sounds", true)
         .slider("size", "Text size", 2, 8, 0.5, 5, v -> String.format(Locale.ROOT, "%.1fx", v))
         .slider("time", "Show drop for", 2, 8, 0.5, 4, v -> String.format(Locale.ROOT, "%.1fs", v)));
      return self[0];
   }
}

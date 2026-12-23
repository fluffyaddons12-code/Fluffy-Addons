package com.fluffyaddons.features.bazaar;

import com.fluffyaddons.features.itemlist.ItemRepo;
import com.fluffyaddons.features.itemvalue.ItemValue;
import com.fluffyaddons.features.profileviewer.SkyNetworth;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Everything sold on the Bazaar with its name and icon, and the search over it. Client thread only. */
final class BazaarItems {
   private static final String ENCHANT = "ENCHANTMENT_";
   private static final Pattern QUOTES = Pattern.compile("['’]");
   private static final Pattern OTHER = Pattern.compile("[^a-z0-9]+");
   private static final Pattern FORMAT = Pattern.compile("§.");
   private static final Pattern LEVEL = Pattern.compile("(.+) (\\d+)");
   private static final Pattern ROMAN_NAME = Pattern.compile(".+ [IVX]+");
   private static final String[] TENS = {"", "X", "XX", "XXX"};
   private static final String[] ONES = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX"};
   private static final int MOST = 60;

   static final class Item {
      final String id;
      final String name;
      /** The name in plain lowercase words, as written and with its level as a number. */
      private final String key;
      private final String numbered;
      private final String order;
      private ItemStack icon;
      private boolean iconFromRepo;

      Item(String id, String name) {
         this.id = id;
         this.name = name;
         this.key = plain(name);
         this.numbered = BazaarBook.digits(this.key);
         Matcher m = LEVEL.matcher(this.numbered);
         // Enchantments after the items, levels in number order.
         this.order = (id.startsWith(ENCHANT) ? "1" : "0") + (m.matches() && m.group(2).length() == 1 ? m.group(1) + " 0" + m.group(2) : this.numbered);
      }

      /** Its look from the item repo, or a plain stand-in until that is loaded. */
      ItemStack icon() {
         boolean repo = ItemRepo.ready() && (shards != null || !this.id.startsWith("SHARD_"));
         if (this.icon == null || repo && !this.iconFromRepo) {
            this.iconFromRepo = repo;
            ItemRepo.Entry e = repo ? ItemRepo.get(repoId(this.id)) : null;
            this.icon = e != null ? e.stack() : this.id.startsWith(ENCHANT) ? new ItemStack(Items.ENCHANTED_BOOK) : SkyNetworth.look(this.id);
         }
         return this.icon;
      }
   }

   private record Hit(Item item, int score) {
   }

   private static List<Item> all = List.of();
   private static Map<String, String> builtFrom;
   private static boolean builtWithRepo;
   /** Shard product id → item repo id; null until read. */
   private static volatile Map<String, String> shards;
   private static volatile boolean shardsBusy;

   private BazaarItems() {
   }

   /** Starts loading whatever is missing. Cheap once everything is there. */
   static void load() {
      BazaarBook.refreshNames();
      ItemValue.bazaarPrice("");
      if (!ItemRepo.ready()) {
         ItemRepo.load(false);
      } else if (shards == null && !shardsBusy) {
         shardsBusy = true;
         CompletableFuture.runAsync(BazaarItems::loadShards);
      }
   }

   private static void loadShards() {
      Map<String, String> out = new HashMap<>();
      try {
         String json = ItemRepo.constant("attribute_shards.json");
         if (json != null) {
            for (JsonElement e : JsonParser.parseString(json).getAsJsonObject().getAsJsonArray("attributes")) {
               JsonObject o = e.getAsJsonObject();
               if (o.has("bazaarName") && o.has("internalName")) {
                  out.put(o.get("bazaarName").getAsString(), o.get("internalName").getAsString());
               }
            }
         }
      } catch (RuntimeException ignored) {
         // shards keep their stand-in icon
      }
      shards = out;
   }

   static boolean ready() {
      return !items().isEmpty();
   }

   private static List<Item> items() {
      Map<String, String> from = BazaarBook.products;
      boolean repo = ItemRepo.ready();
      if (from != builtFrom || repo != builtWithRepo) {
         List<Item> out = new ArrayList<>(from.size());
         from.forEach((id, name) -> {
            if (!name.isEmpty() && !name.equals(id)) {
               out.add(new Item(id, id.startsWith(ENCHANT) ? enchant(id, name, repo) : name));
            }
         });
         all = out;
         builtFrom = from;
         builtWithRepo = repo;
      }
      return all;
   }

   /** The name an enchantment has in the Bazaar: the first line of its book, else SkyCofl's "sharpness 7" written out. */
   private static String enchant(String id, String name, boolean repo) {
      ItemRepo.Entry e = repo ? ItemRepo.get(repoId(id)) : null;
      if (e != null && !e.lore.isEmpty()) {
         String line = FORMAT.matcher(e.lore.get(0)).replaceAll("").trim();
         if (ROMAN_NAME.matcher(line).matches()) {
            return line;
         }
      }
      StringBuilder b = new StringBuilder();
      for (String w : name.split(" ")) {
         if (!b.isEmpty()) {
            b.append(' ');
         }
         if (w.matches("[1-9]|[12]\\d")) {
            int n = Integer.parseInt(w);
            b.append(TENS[n / 10]).append(ONES[n % 10]);
         } else if (!b.isEmpty() && (w.equals("of") || w.equals("the"))) {
            b.append(w);
         } else if (!w.isEmpty()) {
            b.append(Character.toUpperCase(w.charAt(0))).append(w, 1, w.length());
         }
      }
      return b.toString();
   }

   private static String repoId(String id) {
      if (id.startsWith(ENCHANT)) {
         int at = id.lastIndexOf('_');
         return id.substring(ENCHANT.length(), Math.max(at, ENCHANT.length())) + ";" + id.substring(at + 1);
      }
      Map<String, String> s = shards;
      return s != null && s.containsKey(id) ? s.get(id) : id.replace(':', '-');
   }

   private static String plain(String s) {
      return OTHER.matcher(QUOTES.matcher(s.toLowerCase(Locale.ROOT)).replaceAll("")).replaceAll(" ").trim();
   }

   /** The items whose names are closest to what was typed, best first. */
   static List<Item> search(String text) {
      String q = plain(text);
      if (q.isEmpty()) {
         return List.of();
      }
      String[] words = q.split(" ");
      List<Hit> hits = new ArrayList<>();
      for (Item i : items()) {
         int s = Math.min(score(i.key, q, words), i.numbered.equals(i.key) ? 9 : score(i.numbered, q, words));
         if (s < 9) {
            hits.add(new Hit(i, s));
         }
      }
      if (hits.isEmpty()) { // maybe a typo
         for (Item i : items()) {
            int typos = typos(i.key, words);
            if (typos >= 0) {
               hits.add(new Hit(i, 9 + typos));
            }
         }
      }
      hits.sort(Comparator.comparingInt(Hit::score).thenComparing(h -> h.item.order.charAt(0)).thenComparingInt(h -> h.item.order.length()).thenComparing(h -> h.item.order));
      return hits.stream().limit(MOST).map(Hit::item).toList();
   }

   /** 0 = the exact name, 9 = no match. */
   private static int score(String key, String q, String[] words) {
      int at = key.indexOf(q);
      if (at == 0) {
         return key.length() == q.length() ? 0 : 1;
      }
      if (at > 0 && key.charAt(at - 1) == ' ') {
         return 2;
      }
      boolean starts = true;
      for (String w : words) {
         int i = key.indexOf(w);
         if (i < 0) {
            return 9;
         }
         starts &= i == 0 || key.contains(" " + w);
      }
      return starts ? 3 : at > 0 ? 4 : 5;
   }

   /** How many letters are off when every typed word is taken for a word of the name, or -1 when it's too far off. */
   private static int typos(String key, String[] words) {
      int sum = 0;
      String[] names = key.split(" ");
      for (String w : words) {
         int allowed = w.length() >= 7 ? 2 : w.length() >= 4 ? 1 : 0;
         int best = allowed + 1;
         for (String n : names) {
            best = n.startsWith(w) ? 0 : allowed == 0 ? best : Math.min(best, distance(w, n));
            if (best == 0) {
               break;
            }
         }
         if (best > allowed) {
            return -1;
         }
         sum += best;
      }
      return sum;
   }

   /** Letters to change, add, drop or swap to turn w into n or into the beginning of n. */
   private static int distance(String w, String n) {
      int len = Math.min(n.length(), w.length() + 2);
      int[] before = new int[len + 1], last = new int[len + 1], now = new int[len + 1];
      for (int j = 0; j <= len; j++) {
         last[j] = j;
      }
      for (int i = 1; i <= w.length(); i++) {
         now[0] = i;
         for (int j = 1; j <= len; j++) {
            boolean same = w.charAt(i - 1) == n.charAt(j - 1);
            now[j] = Math.min(Math.min(now[j - 1], last[j]) + 1, last[j - 1] + (same ? 0 : 1));
            if (i > 1 && j > 1 && w.charAt(i - 1) == n.charAt(j - 2) && w.charAt(i - 2) == n.charAt(j - 1)) {
               now[j] = Math.min(now[j], before[j - 2] + 1);
            }
         }
         int[] t = before;
         before = last;
         last = now;
         now = t;
      }
      int best = last[len];
      for (int j = Math.min(len, w.length()); j < len; j++) {
         best = Math.min(best, last[j]);
      }
      return best;
   }
}

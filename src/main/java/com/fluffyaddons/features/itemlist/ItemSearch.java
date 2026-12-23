package com.fluffyaddons.features.itemlist;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Item List search. Each item's description and tags (its rarity and type line, like "LEGENDARY DUNGEON SWORD") are
 * made ready to search once, while the items load, so typing only compares plain text.
 */
final class ItemSearch {
   /** How well an item matches, best first. An item ranks as its worst matching word. */
   static final int NAME_START = 0, NAME = 1, TAGS = 2, DESCRIPTION = 3, FUZZY = 4, NONE = 5;
   static final int RANKS = NONE;
   private static final Pattern SPACES = Pattern.compile("\\s+");
   private static final List<String> RARITIES = List.of("common", "uncommon", "rare", "epic", "legendary", "mythic", "divine", "special", "very", "supreme", "ultimate", "admin");

   private ItemSearch() {
   }

   /** Tags and description of one item: lower case, without colours and symbols. */
   record Text(String tags, String description) {
      static Text of(List<String> lore, String kind) {
         int end = lore.size();
         String tags = kind;
         if (end > 0) {
            StringBuilder last = new StringBuilder();
            plain(lore.get(end - 1), last);
            String line = last.toString();
            int space = line.indexOf(' ');
            if (isUpper(lore.get(end - 1)) && RARITIES.contains(space < 0 ? line : line.substring(0, space))) {
               tags = kind.isEmpty() ? line : line + ' ' + kind;
               end--;
            }
         }
         StringBuilder b = new StringBuilder();
         for (int i = 0; i < end; i++) {
            if (!b.isEmpty() && b.charAt(b.length() - 1) != ' ') b.append(' ');
            plain(lore.get(i), b);
         }
         return new Text(tags, b.toString());
      }

      private static void plain(String s, StringBuilder out) {
         int start = out.length();
         for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '§') {
               i++;
            } else if (c < 256 && (c != ' ' || out.length() > start)) { // symbols would double the memory of the text
               out.append(Character.toLowerCase(c));
            }
         }
      }

      private static boolean isUpper(String s) {
         for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == '§') i++;
            else if (Character.isLowerCase(s.charAt(i))) return false;
         }
         return true;
      }
   }

   static String[] words(String search) {
      String q = search.trim().toLowerCase(Locale.ROOT);
      return q.isEmpty() ? new String[0] : SPACES.split(q);
   }

   /** "#word" looks only at the item id, "$word" only at the tags and description. */
   static int rank(String name, String id, Text text, String[] words, boolean descriptions, boolean fuzzy) {
      int rank = NAME_START;
      for (int i = 0; i < words.length && rank < NONE; i++) {
         rank = Math.max(rank, rankWord(name, id, text, words[i], i == 0, descriptions, fuzzy));
      }
      return rank;
   }

   private static int rankWord(String name, String id, Text text, String w, boolean first, boolean descriptions, boolean fuzzy) {
      if (w.charAt(0) == '#') {
         return id.toLowerCase(Locale.ROOT).contains(w.substring(1)) ? NAME : NONE;
      }
      int at = name.indexOf(w);
      if (at >= 0) return first && at > 0 ? NAME : NAME_START;
      if (w.charAt(0) == '$') {
         String lore = w.substring(1);
         return text.tags.contains(lore) ? TAGS : text.description.contains(lore) ? DESCRIPTION : NONE;
      }
      if (descriptions && w.length() > 1) {
         if (wordStarts(text.tags, w)) return TAGS;
         if (wordStarts(text.description, w)) return DESCRIPTION;
      }
      return fuzzy && subsequence(name, w) ? FUZZY : NONE;
   }

   /** Only from the start of a word, so "ring" doesn't find every "during". */
   private static boolean wordStarts(String text, String w) {
      boolean anywhere = !Character.isLetterOrDigit(w.charAt(0));
      for (int i = text.indexOf(w); i >= 0; i = text.indexOf(w, i + 1)) {
         if (anywhere || i == 0 || !Character.isLetterOrDigit(text.charAt(i - 1))) return true;
      }
      return false;
   }

   private static boolean subsequence(String text, String q) {
      int i = 0;
      for (int j = 0; j < text.length() && i < q.length(); j++) {
         if (text.charAt(j) == q.charAt(i)) i++;
      }
      return i == q.length() && q.length() >= 3;
   }
}

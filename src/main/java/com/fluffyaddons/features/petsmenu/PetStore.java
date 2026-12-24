package com.fluffyaddons.features.petsmenu;

import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Skyblock;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

/** The pets seen in the Pets menu, kept between games so the whole grid is there as soon as the menu opens. */
final class PetStore {
   /** A pet's name. Marks in front of "[Lvl" (such as a star) and extra tags or skin marks around the name are allowed. */
   private static final Pattern NAME = Pattern.compile("^[^\\[\\p{L}\\p{N}]*\\[Lvl ([\\d,]+)] (?:\\[[^]]*] )*(.+?)(?: ✦)*$");
   /** Colour codes of the rarities, lowest first. */
   private static final String RARITIES = "fa956dbc4";

   static final class Pet {
      final String key;
      final ItemStack stack;
      /** Name with its rarity colour. */
      final String name;
      final int level;
      final int rank;
      /** What the search looks through, lower case. */
      final String text;
      int page;
      int slot;
      boolean active;
      /** The stack as saved text, made when first saved. */
      String saved;

      private Pet(String key, ItemStack stack, String name, int level, int rank, String text) {
         this.key = key;
         this.stack = stack;
         this.name = name;
         this.level = level;
         this.rank = rank;
         this.text = text;
      }
   }

   static final class SavedPet {
      String item;
      int page;
      int slot;
      boolean active;
   }

   static final class Saved {
      int pages;
      int tamingLevel;
      List<SavedPet> pets = new ArrayList<>();
      /** Exp Share slots in order, null for an empty one. */
      List<SavedPet> share = new ArrayList<>();
      boolean shareSeen;
   }

   private static final Map<String, Pet> PETS = new HashMap<>();
   /** Pages read since the game started. */
   private static final Set<Integer> SEEN = new HashSet<>();
   static final Pet[] SHARE = new Pet[3];
   static boolean shareSeen;
   static int tamingLevel;
   static int pages;

   private static boolean loaded;
   private static boolean unsaved;
   private static boolean dirty = true;
   private static List<Pet> view = List.of();
   private static String viewQuery = "";
   private static boolean viewEdit;

   private PetStore() {
   }

   static void load(Minecraft mc) {
      if (loaded || mc.level == null) {
         return;
      }
      loaded = true;
      Saved s = JsonConfig.load("petsmenu-pets", Saved.class, Saved::new);
      pages = s.pages;
      tamingLevel = s.tamingLevel;
      shareSeen = s.shareSeen;
      if (s.pets != null) {
         for (SavedPet p : s.pets) {
            Pet pet = read(mc, p);
            if (pet != null) {
               PETS.put(pet.key, pet);
            }
         }
      }
      for (int i = 0; s.share != null && i < Math.min(3, s.share.size()); i++) {
         SHARE[i] = read(mc, s.share.get(i));
      }
      dirty = true;
   }

   private static Pet read(Minecraft mc, SavedPet p) {
      if (p == null || p.item == null) {
         return null;
      }
      try {
         var ops = mc.level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
         ItemStack st = ItemStack.OPTIONAL_CODEC.parse(ops, JsonParser.parseString(p.item)).result().orElse(ItemStack.EMPTY);
         Pet pet = of(st, p.page, p.slot);
         if (pet != null) {
            pet.active = p.active;
            pet.saved = p.item;
         }
         return pet;
      } catch (RuntimeException e) {
         return null;
      }
   }

   private static SavedPet write(Minecraft mc, Pet p) {
      if (p == null) {
         return null;
      }
      if (p.saved == null) {
         var ops = mc.level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
         p.saved = ItemStack.OPTIONAL_CODEC.encodeStart(ops, p.stack).result().map(Object::toString).orElse(null);
      }
      SavedPet s = new SavedPet();
      s.item = p.saved;
      s.page = p.page;
      s.slot = p.slot;
      s.active = p.active;
      return s;
   }

   /** Only pets that changed are turned into text again; the file itself is written off the main thread. */
   static void save(Minecraft mc) {
      if (!unsaved || mc.level == null) {
         return;
      }
      unsaved = false;
      Saved s = new Saved();
      s.pages = pages;
      s.tamingLevel = tamingLevel;
      s.shareSeen = shareSeen;
      for (Pet p : PETS.values()) {
         s.pets.add(write(mc, p));
      }
      for (Pet p : SHARE) {
         s.share.add(write(mc, p));
      }
      CompletableFuture.runAsync(() -> {
         synchronized (PetStore.class) {
            JsonConfig.save("petsmenu-pets", s);
         }
      });
   }

   /** The pet an item is, or null when it isn't one. */
   static Pet of(ItemStack st, int page, int slot) {
      if (st.isEmpty()) {
         return null;
      }
      String plain = Skyblock.strip(st.getHoverName().getString()).trim();
      Matcher m = NAME.matcher(plain);
      if (!m.matches()) {
         return null;
      }
      String name = m.group(2);
      String uuid = "";
      String held = "";
      String info = ItemData.tag(st).getStringOr("petInfo", "");
      if (!info.isEmpty()) {
         try {
            JsonObject o = JsonParser.parseString(info).getAsJsonObject();
            uuid = o.has("uuid") ? o.get("uuid").getAsString() : o.has("uniqueId") ? o.get("uniqueId").getAsString() : "";
            held = o.has("heldItem") && !o.get("heldItem").isJsonNull() ? o.get("heldItem").getAsString() : "";
         } catch (RuntimeException ignored) {
         }
      }
      if (uuid.isEmpty()) {
         uuid = ItemData.uuid(st);
      }
      String formatted = ItemData.formatted(st.getHoverName());
      int at = formatted.indexOf(name);
      int color = at < 2 ? -1 : formatted.lastIndexOf('§', at - 1);
      char code = color < 0 ? 'f' : formatted.charAt(color + 1);
      String text = (plain + " " + held.replace("PET_ITEM_", "").replace('_', ' ')).toLowerCase(Locale.ROOT);
      if (name.equals("Golden Dragon")) {
         text = "gdrag " + text; // added in front: the text ends with the held item
      }
      Pet p = new Pet(uuid.isEmpty() ? plain + "@" + page + "/" + slot : uuid, st.copy(), "§" + code + name,
         Integer.parseInt(m.group(1).replace(",", "")), RARITIES.indexOf(code), text);
      p.page = page;
      p.slot = slot;
      for (String line : ItemData.lore(st)) {
         if (line.contains("Click to despawn")) {
            p.active = true;
         }
      }
      return p;
   }

   /**
    * A page of the real menu as it is now. {@code selected} is the pet the menu says is out, or null if it doesn't say.
    * Returns whether its pets are others than the ones remembered for it, which means pets have moved between pages.
    */
   static boolean page(int page, int of, List<Pet> now, String selected) {
      Set<String> keys = new HashSet<>();
      int known = 0;
      for (Pet p : now) {
         keys.add(p.key);
         known += PETS.containsKey(p.key) ? 1 : 0;
      }
      int before = 0;
      int stayed = 0;
      for (Pet p : PETS.values()) {
         if (p.page == page) {
            before++;
            stayed += keys.contains(p.key) ? 1 : 0;
         }
      }
      boolean moved = before > 0 && (before != stayed || before != keys.size());
      if (known == 0 && before >= 3) { // not one pet in common: another profile or account
         PETS.clear();
         SEEN.clear();
         java.util.Arrays.fill(SHARE, null);
         shareSeen = false;
      }
      pages = of;
      SEEN.add(page);
      SEEN.removeIf(n -> n > of);
      PETS.values().removeIf(p -> p.page > of || p.page == page && !keys.contains(p.key));
      boolean active = false;
      for (Pet p : now) {
         Pet old = PETS.get(p.key);
         if (old != null && ItemStack.matches(old.stack, p.stack)) {
            old.page = p.page;
            old.slot = p.slot;
            old.active = p.active;
         } else {
            PETS.put(p.key, p);
         }
         active |= p.active;
      }
      for (Pet p : PETS.values()) {
         if (p.active && p.page != page && (active || selected != null && !Skyblock.strip(p.name).equals(selected))) {
            p.active = false;
         }
      }
      unsaved = true;
      dirty = true;
      return moved;
   }

   static void share(Pet[] now) {
      System.arraycopy(now, 0, SHARE, 0, 3);
      shareSeen = true;
      unsaved = true;
   }

   static void taming(int level) {
      if (level != tamingLevel) {
         tamingLevel = level;
         unsaved = true;
      }
   }

   /** The player clicked a pet: it comes out, or goes away if it was out. The menu closes before it can say so. */
   static void clicked(Pet pet) {
      boolean out = !pet.active;
      for (Pet p : PETS.values()) {
         p.active = p == pet && out;
      }
      unsaved = true;
   }

   static int size() {
      return PETS.size();
   }

   /** The pet that is out, or null. */
   static Pet active() {
      for (Pet p : PETS.values()) {
         if (p.active) {
            return p;
         }
      }
      return null;
   }

   static boolean seen(int page) {
      return SEEN.contains(page);
   }

   /** Whether some page hasn't been read since the game started, so its pets may be out of date. */
   static boolean stale() {
      return SEEN.size() < Math.max(1, pages);
   }

   static void changed() {
      dirty = true;
   }

   /** The pets to show, in order. Worked out again only when something changed. */
   static List<Pet> view(String query, boolean edit) {
      if (!dirty && query.equals(viewQuery) && edit == viewEdit) {
         return view;
      }
      dirty = false;
      viewQuery = query;
      viewEdit = edit;
      PetsMenu.Config c = PetsMenu.c();
      String[] words = query.toLowerCase(Locale.ROOT).trim().split(" +");
      List<Pet> out = new ArrayList<>();
      for (Pet p : PETS.values()) {
         boolean ok = edit || !c.hidden.contains(p.key);
         for (String w : words) {
            ok &= p.text.contains(w);
         }
         if (ok) {
            out.add(p);
         }
      }
      Comparator<Pet> menu = Comparator.comparingInt((Pet p) -> p.page).thenComparingInt(p -> p.slot);
      Comparator<Pet> rank = Comparator.comparingInt((Pet p) -> -p.rank);
      Comparator<Pet> level = Comparator.comparingInt((Pet p) -> -p.level);
      Comparator<Pet> name = Comparator.comparing((Pet p) -> p.name.substring(2));
      Comparator<Pet> by = switch (c.sort) {
         case 0 -> rank.thenComparing(level).thenComparing(name);
         case 1 -> level.thenComparing(rank).thenComparing(name);
         case 2 -> name.thenComparing(rank).thenComparing(level);
         default -> menu;
      };
      out.sort(Comparator.comparing((Pet p) -> !c.favorites.contains(p.key)).thenComparing(by).thenComparing(menu));
      view = out;
      return out;
   }
}

package com.fluffyaddons.features.petsmenu;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.Guard;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;

/**
 * Custom Pets Menu: every page of SkyBlock's Pets menu in one grid, with search, sorting, favourites and your Exp
 * Share pets. {@link PetStore} remembers the pets, {@link PetPages} reads and turns the real menu's pages and
 * {@link PetsMenuScreen} draws it.
 */
public final class PetsMenu extends Feature {
   public static final PetsMenu INSTANCE = new PetsMenu();
   static final String[] SORTS = {"Rarity", "Level", "Name", "Menu"};
   /** "Pets", "(1/4) Pets" or "Pets (1/4)". A search in the real menu ('Pets: "bee"') is left to the real menu. */
   private static final Pattern TITLE = Pattern.compile("^(?:\\((\\d+)/(\\d+)\\) )?Pets(?: \\((\\d+)/(\\d+)\\))?\\s*$");

   /** The title of the last screen asked about, worked out once per screen. */
   private static Screen asked;
   private static boolean petsTitle;
   private static int page = 1;
   private static int pages = 1;

   private PetsMenu() {
      super("petsmenu", "Custom Pets Menu", "All your pets in one menu: search, sorting, favourites and your Exp Share pets", Category.INVENTORY, false);
   }

   @Override
   public String icon() {
      return "❤";
   }

   @Override
   public int iconColor() {
      return 0xFFFFAA00;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   @Override
   public void init() {
      Config.get();
      PetsMenuScreen.register();
      Guard.endTick(PetPages::tick);
   }

   static Config c() {
      return Config.get();
   }

   private static void ask(Screen screen) {
      if (screen == asked) {
         return;
      }
      asked = screen;
      petsTitle = false;
      if (screen instanceof AbstractContainerScreen<?> s && s.getMenu().slots.size() == 90) {
         Matcher m = TITLE.matcher(s.getTitle().getString());
         if (m.matches()) {
            petsTitle = true;
            String at = m.group(1) != null ? m.group(1) : m.group(3);
            String of = m.group(2) != null ? m.group(2) : m.group(4);
            page = at == null ? 1 : Integer.parseInt(at);
            pages = of == null ? 1 : Integer.parseInt(of);
         }
      }
   }

   /** Whether this is the real Pets menu. The Forge's list of pets has the same title but no "Pets" item on top. */
   static boolean isPets(Screen screen) {
      ask(screen);
      if (!petsTitle) {
         return false;
      }
      ItemStack head = ((AbstractContainerScreen<?>)screen).getMenu().slots.get(4).getItem();
      return head.isEmpty() || head.getHoverName().getString().contains("Pets");
   }

   /** Page number and page count of the open Pets menu. */
   static int page() {
      return page;
   }

   static int pages() {
      return pages;
   }

   /** Whether the custom menu draws this screen instead of the chest. */
   public boolean takesOver(Screen screen) {
      return this.isEnabled() && isPets(screen);
   }

   public static final class Config {
      private static Config instance;
      public int sort = 0;
      /** How big the window is (how many pets fit), in percent. */
      public int size = 100;
      /** How large everything in the window is drawn, in percent. */
      public int scale = 100;
      public int columns = 9;
      public boolean levels = false;
      public boolean rarity = false;
      public int activeColor = 12;
      public boolean expShare = true;
      /** Turn the real menu's pages for the player: to read them all once and to reach a pet on another page. */
      public boolean turnPages = true;
      /** Pet keys, see PetStore.Pet. */
      public Set<String> favorites = new LinkedHashSet<>();
      public Set<String> hidden = new LinkedHashSet<>();

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("petsmenu", Config.class, Config::new);
            if (instance.favorites == null) instance.favorites = new LinkedHashSet<>();
            if (instance.hidden == null) instance.hidden = new LinkedHashSet<>();
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("petsmenu", this);
      }
   }

   static final class SettingsScreen extends FluffyScreen {
      SettingsScreen(Screen parent) {
         super("Custom Pets Menu", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("Pets"));
         this.rows.add(new Dropdown("Sort by", SORTS, () -> c.sort, v -> c.sort = v));
         this.rows.add(new Slider("Pets per row", 7, 14, 1, () -> c.columns, v -> c.columns = (int)Math.round(v), v -> String.valueOf(Math.round(v))));
         this.rows.add(new Toggle("Show levels", () -> c.levels, v -> c.levels = v));
         this.rows.add(new Toggle("Rarity background", () -> c.rarity, v -> c.rarity = v));
         this.rows.add(new ColorPicker("Active pet color", () -> c.activeColor, v -> c.activeColor = v));
         this.rows.add(new Header("Menu"));
         this.rows.add(new Slider("Size", 60, 160, 10, () -> c.size, v -> c.size = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Slider("Scale", 50, 150, 5, () -> c.scale, v -> c.scale = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Toggle("Exp Share panel", () -> c.expShare, v -> c.expShare = v));
         this.rows.add(new Toggle("Turn pages for me", () -> c.turnPages, v -> c.turnPages = v));
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         Config c = Config.get();
         Set<String> favorites = c.favorites;
         Set<String> hidden = c.hidden;
         JsonConfig.assign(c, new Config());
         c.favorites = favorites;
         c.hidden = hidden;
         this.rebuild();
         return true;
      }

      @Override
      protected void save() {
         Config.get().save();
         PetStore.changed();
      }
   }
}

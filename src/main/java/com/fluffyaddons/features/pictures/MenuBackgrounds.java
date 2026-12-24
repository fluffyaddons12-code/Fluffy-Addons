package com.fluffyaddons.features.pictures;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.opts.OptsScreen;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;

/** Menu Backgrounds: your own picture or GIF behind Minecraft's menus. */
public final class MenuBackgrounds extends Feature {
   public static final MenuBackgrounds INSTANCE = new MenuBackgrounds();
   private static final String[] PLACES = {"Main menu", "Other menus", "Loading screens", "Menus while in a world"};
   private static final long FADE_MS = 1200L;
   private int editing;

   private MenuBackgrounds() {
      super("menubackgrounds", "Menu Backgrounds", "Your own picture or GIF behind Minecraft's menus, with slideshow and effects", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "▣";
   }

   public static final class Place {
      public boolean on = true;
      /** Use the main menu's picture and look (never read for the main menu itself). */
      public boolean sameAsMain = true;
      public boolean slideshow = false;
      public int seconds = 20;
      public Look look = new Look();
   }

   public static final class Cfg {
      private static Cfg instance;
      public Place[] places = {new Place(), new Place(), new Place(), inWorld()};

      private static Place inWorld() {
         Place p = new Place();
         p.on = false;
         return p;
      }

      static Cfg get() {
         if (instance == null) {
            instance = JsonConfig.load("menubackgrounds", Cfg.class, Cfg::new);
         }
         return instance;
      }

      void save() {
         JsonConfig.save("menubackgrounds", this);
      }
   }

   @Override
   public void init() {
      Pictures.start();
   }

   /** Which kind of menu this is, or -1 for screens that keep their own background. */
   private static int place(Screen s) {
      Minecraft mc = Minecraft.getInstance();
      if (s.getClass().getName().startsWith("com.fluffyaddons.")) {
         return -1;
      }
      if (s instanceof TitleScreen) {
         return 0;
      }
      if (s instanceof LevelLoadingScreen || s instanceof GenericMessageScreen || s instanceof ConnectScreen || s instanceof ProgressScreen) {
         return 2;
      }
      if (mc.level == null) {
         return 1;
      }
      return s.isInGameUi() ? -1 : 3;
   }

   /** Draws the background for this screen; false leaves vanilla's. */
   public boolean draw(Screen s, GuiGraphicsExtractor g) {
      if (!this.isEnabled()) {
         return false;
      }
      int i = place(s);
      if (i < 0) {
         return false;
      }
      Cfg c = Cfg.get();
      Place p = c.places[i];
      if (!p.on) {
         return false;
      }
      if (i != 0 && p.sameAsMain) {
         p = c.places[0];
      }
      Look look = p.look;
      List<String> all = p.slideshow ? Pictures.library() : List.of();
      if (all.size() < 2) {
         return look.draw(g, p.slideshow && !all.isEmpty() ? all.getFirst() : look.file, 0, 0, s.width, s.height, 1.0F);
      }
      long every = Math.max(5, p.seconds) * 1000L;
      long now = System.currentTimeMillis();
      int at = (int)(now / every % all.size());
      long into = now % every;
      // The next picture starts loading a little early, so the change never shows an empty screen.
      if (every - into < 4000L) {
         Pictures.get(all.get((at + 1) % all.size()), look.blur);
      }
      String before = all.get(Math.floorMod(at - 1, all.size()));
      if (into < FADE_MS && look.draw(g, before, 0, 0, s.width, s.height, 1.0F)) {
         look.draw(g, all.get(at), 0, 0, s.width, s.height, into / (float)FADE_MS);
         return true;
      }
      return look.draw(g, all.get(at), 0, 0, s.width, s.height, 1.0F);
   }

   private Place place() {
      return Cfg.get().places[this.editing];
   }

   @Override
   public net.minecraft.client.gui.screens.Screen createSettingsScreen(Screen parent) {
      this.editing = 0;
      return new OptsScreen(parent, this, s -> {
         s.dropdown("Editing", () -> PLACES, () -> this.editing, v -> this.editing = v)
            .toggle("Custom background here", () -> this.place().on, v -> this.place().on = v)
            .toggle("Same as main menu", () -> this.editing == 0 || this.place().sameAsMain, v -> this.place().sameAsMain = v)
            .toggle("Slideshow of all your pictures", () -> this.place().slideshow, v -> this.place().slideshow = v)
            .slider("Slideshow: seconds each", 5, 120, 5, () -> this.place().seconds, v -> this.place().seconds = (int)Math.round(v), v -> Math.round(v) + "s");
         Look.rows(s, () -> this.place().look);
         Look.quality(s);
      }).onSave(() -> Cfg.get().save()).onReset(() -> JsonConfig.assign(Cfg.get(), new Cfg()));
   }
}

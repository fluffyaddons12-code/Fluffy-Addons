package com.fluffyaddons.features.bazaar;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

/** Bazaar Search: a text box with an item list ({@link SearchScreen}) instead of the sign the Bazaar's search opens. */
public final class BazaarSearch extends Feature {
   public static final BazaarSearch INSTANCE = new BazaarSearch();
   private static final String ID = "bazaarsearch";
   /** The last menu was the Bazaar, so a search sign belongs to it. */
   private static boolean bazaar;

   private BazaarSearch() {
      super(ID, "Bazaar Search", "Search the Bazaar in a text box instead of a sign: items with similar names show in a list below it, with their icon and price", Category.TRADING, false);
   }

   @Override
   public String icon() {
      return "⌕";
   }

   @Override
   public void init() {
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (!this.isEnabled()) return;
         if (screen instanceof AbstractContainerScreen<?>) {
            bazaar = screen.getTitle().getString().contains("Bazaar");
            if (bazaar) MarketItems.load(); // so the list is there when the search opens
         } else if (bazaar) {
            SearchScreen.replace(screen, w, h, "Bazaar Search", MarketItems.BAZAAR, Opts.b(ID, "prices", true));
         }
      });
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("prices", "Show prices in the list", true));
   }
}

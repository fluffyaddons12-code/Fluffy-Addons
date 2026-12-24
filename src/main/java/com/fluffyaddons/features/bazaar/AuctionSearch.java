package com.fluffyaddons.features.bazaar;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

/** Auction Search: a text box with an item list ({@link SearchScreen}) instead of the sign the auction house's search opens. */
public final class AuctionSearch extends Feature {
   public static final AuctionSearch INSTANCE = new AuctionSearch();
   private static final String ID = "auctionsearch";
   /** The last menu was the auction house, so a search sign belongs to it. */
   private static boolean auctions;

   private AuctionSearch() {
      super(ID, "Auction Search", "Search the auction house in a text box instead of a sign: items with similar names show in a list below it, with their icon and lowest BIN", Category.TRADING, false);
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
            auctions = screen.getTitle().getString().contains("Auction");
            if (auctions) MarketItems.load(); // so the list is there when the search opens
         } else if (auctions) {
            SearchScreen.replace(screen, w, h, "Auction Search", MarketItems.AUCTIONS, Opts.b(ID, "prices", true));
         }
      });
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("prices", "Show prices in the list", true));
   }
}

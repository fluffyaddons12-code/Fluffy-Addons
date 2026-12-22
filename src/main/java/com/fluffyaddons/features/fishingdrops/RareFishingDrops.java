package com.fluffyaddons.features.fishingdrops;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.PartyTracker;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.diana.DianaSounds;
import com.fluffyaddons.features.gambling.RngDropTotem;
import com.fluffyaddons.features.itemvalue.ItemValue;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Rare Fishing Drops: a title with the price and a sound when a rare fishing drop lands, and a party message about it. */
public final class RareFishingDrops extends Feature {
   public static final RareFishingDrops INSTANCE = new RareFishingDrops();
   private static final String ID = "rarefishingdrops";
   private static final String[] WORTH = {"Any price", "100K+", "500K+", "1M+", "5M+", "10M+"};
   private static final double[] MIN = {0, 1e5, 5e5, 1e6, 5e6, 1e7};
   private static final String[] KIND_KEYS = {"items", "books", "pets", "dyes"};
   /** Ticks before telling the party: the Archfiend Helmet's "DELETED" or "DOUBLED" line follows the drop. */
   private static final int SHARE_DELAY = 20;

   private static final class Pending {
      FishingDrops.Drop drop;
      int ticks;

      Pending(FishingDrops.Drop drop) {
         this.drop = drop;
      }
   }

   private final Deque<Pending> pending = new ArrayDeque<>();

   private RareFishingDrops() {
      super(ID, "Rare Fishing Drops", "Title with the price and a sound when you fish up a rare drop, and tells your party", Category.FISHING, false);
   }

   @Override
   public String icon() {
      return "✦";
   }

   private static boolean b(String key, boolean def) {
      return Opts.b(ID, key, def);
   }

   private boolean sharing() {
      return this.isEnabled() && b("share", true);
   }

   @Override
   public void init() {
      PartyTracker.register();
      PartyTracker.alsoWanted = this::sharing;
      ChatBus.listen((message, overlay) -> {
         if (!overlay && this.isEnabled()) this.onChat(message);
      });
      ClientPlayConnectionEvents.JOIN.register((h, sender, mc) -> {
         this.pending.clear();
         if (this.isEnabled()) ItemValue.unitPrice("MAGMA_CORE", false); // loads the price lists, so the first drop has one
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (this.pending.isEmpty()) return;
         for (Pending p : this.pending) p.ticks++;
         while (!this.pending.isEmpty() && this.pending.peek().ticks >= SHARE_DELAY) this.share(this.pending.poll().drop);
      });
   }

   private static String self() {
      return Minecraft.getInstance().getUser().getName();
   }

   private void onChat(Component message) {
      String plain = PlainText.trimmed(message);
      if (plain.startsWith("Party > ")) {
         if (!b("others", true)) return;
         FishingDrops.Shared s = FishingDrops.shared(plain);
         if (s != null && !s.player().equalsIgnoreCase(self()) && wanted(s.drop())) alert(s.drop(), s.player(), 1);
         return;
      }
      int gambled = FishingDrops.gambled(plain);
      if (gambled >= 0) {
         this.gambled(gambled);
         return;
      }
      // Cheap check first: the coloured copy is only built for lines that can be a drop.
      if (!plain.contains("DROP! ") && !plain.regionMatches(true, 0, "WOW! ", 0, 5) && !plain.startsWith("SUPER WOW! ")) return;
      FishingDrops.Drop d = FishingDrops.own(plain, ItemData.formatted(message), self());
      if (d == null || !wanted(d)) return;
      // The RNG Drop Totem already shows a "DROP!" with giant text and sounds; don't cover it.
      if (!plain.contains("DROP! ") || !RngDropTotem.playsRareDrop()) alert(d, null, 1);
      this.pending.add(new Pending(d));
   }

   /** The Archfiend Helmet deleted (0) or doubled (2) the newest drop. */
   private void gambled(int times) {
      Pending p = this.pending.peekLast();
      if (p == null) return;
      if (times == 0) this.pending.removeLast();
      else p.drop = p.drop.times(times);
      if (!RngDropTotem.playsRareDrop()) alert(p.drop, null, times);
   }

   private static double price(FishingDrops.Drop d) {
      return d.key() == null ? 0 : ItemValue.unitPrice(d.key(), b("sellOffer", false)) * d.amount();
   }

   private static String priceText(FishingDrops.Drop d) {
      double v = price(d);
      return v > 0 ? ItemValue.shortNum(v) : null;
   }

   /** Whether the settings ask for this drop. One without a known price always passes the price limit. */
   private static boolean wanted(FishingDrops.Drop d) {
      if (!b(KIND_KEYS[d.info().kind().ordinal()], true)) return false;
      double min = MIN[Math.max(0, Math.min(MIN.length - 1, Opts.i(ID, "min", 0)))];
      double v = min <= 0 ? 0 : price(d);
      return v <= 0 || v >= min;
   }

   /** Shows the title and plays the sound. {@code player} is null for your own drop; {@code times} is 0 once it was deleted. */
   private static void alert(FishingDrops.Drop d, String player, int times) {
      Minecraft mc = Minecraft.getInstance();
      if (b("title", true)) {
         String name = "§" + d.color() + "§l" + d.label() + (d.amount() > 1 ? " §f§lx" + d.amount() : "");
         String price = b("price", true) ? priceText(d) : null;
         StringBuilder info = new StringBuilder();
         if (times == 0) info.append("§c§lDELETED");
         else if (price != null) info.append("§6").append(price).append(" coins");
         if (d.magicFind() != null && times != 0) info.append(info.isEmpty() ? "" : "  ").append("§b+").append(d.magicFind()).append(" ✯");
         if (player != null) info.insert(0, "§f" + player + (info.isEmpty() ? "" : "  "));
         String line = info.toString();
         mc.execute(() -> {
            // Titles are drawn at 4x: a name too wide for the screen goes on the smaller second line, under its price.
            boolean fits = mc.font.width(name) * 4 <= mc.getWindow().getGuiScaledWidth() - 16;
            String big = fits ? name : times == 0 ? "§c§lDELETED" : price != null ? "§6§l" + price + " coins" : "§6§lRARE DROP!";
            mc.gui.hud.setTimes(0, (int)Math.round(Opts.n(ID, "time", 3) * 20), 10);
            mc.gui.hud.setSubtitle(Component.literal(fits ? line : (player == null ? "" : "§f" + player + "  ") + name));
            mc.gui.hud.setTitle(Component.literal(big));
         });
      }
      if (b("sound", true)) {
         if (player == null) DianaSounds.play(ID, "ownSound", DianaSounds.LEVEL, 1.0);
         else DianaSounds.play(ID, "partySound", DianaSounds.PLING, 1.0);
      }
   }

   private void share(FishingDrops.Drop d) {
      if (!this.sharing() || !PartyTracker.inParty) return;
      Chat.command("pc " + FishingDrops.message(d, b("sharePrice", true) ? priceText(d) : null));
   }

   private static void test(String player) {
      alert(FishingDrops.own("RARE DROP! Radioactive Vial (+342% ✯ Magic Find)", "", ""), player, 1);
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      ItemValue.unitPrice("MAGMA_CORE", false);
      return new OptsScreen(parent, this, s -> {
         s.button("Test your drop", "▶ Play", () -> test(null))
            .button("Test a party member's drop", "▶ Play", () -> test("Fluffy"))
            .header("Alert")
            .toggle("title", "Title", true)
            .toggle("price", "Show the price", true)
            .slider("time", "Show title for", 1, 8, 0.5, 3, v -> String.format(Locale.ROOT, "%.1fs", v))
            .toggle("sound", "Sounds", true);
         DianaSounds.options(s, ID, "ownSound", "Your drop sound", DianaSounds.LEVEL, 1.0);
         s.header("Party")
            .toggle("share", "Tell your party", true)
            .toggle("sharePrice", "Price in the party message", true)
            .toggle("others", "Alert for party members' drops", true);
         DianaSounds.options(s, ID, "partySound", "Party drop sound", DianaSounds.PLING, 1.0);
         s.header("Drops")
            .toggle("items", "Items", true)
            .toggle("books", "Enchanted books", true)
            .toggle("pets", "Pets", true)
            .toggle("dyes", "Dyes", true)
            .dropdown("min", "Minimum worth", WORTH, 0)
            .toggle("sellOffer", "Use Bazaar sell offer prices", false);
      });
   }
}

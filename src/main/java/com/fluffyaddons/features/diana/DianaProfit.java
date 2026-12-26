package com.fluffyaddons.features.diana;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.features.gambling.RngDropTotem;
import com.fluffyaddons.features.itemvalue.ItemValue;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** Diana Profit Tracker: every drop, the coins you dig up and the scavenger coins, with profit per hour and per burrow. */
public final class DianaProfit extends Feature {
   public static final DianaProfit INSTANCE = new DianaProfit();
   private static final String ID = "dianaprofit";
   private PanelHud hud;

   private DianaProfit() {
      super(ID, "Diana Profit Tracker", "Tracks Diana drops, feathers, ancient claws, dug-up and scavenger coins, and your profit and burrows per hour", Category.EVENTS, false);
   }

   @Override
   public String icon() {
      return "$";
   }

   @Override
   public int iconColor() {
      return 0xFFFFAA00;
   }

   @Override
   public void init() {
      Diana.init(this);
      DianaStats.init();
      RareMobs.init(this);
      Diana.LISTENERS.add(new Diana.Listener() {
         @Override
         public void treasure(String item, long coins, BlockPos pos) {
            if (item != null && !item.equals("Griffin Feather")) DianaProfit.this.announce(item);
         }

         @Override
         public void drop(String name, Component message, boolean lootShare) {
            DianaProfit.this.announce(name);
         }
      });
      this.hud = PanelHud.register(this, "Diana Profit", "dianaprofit", 192, 4, 6, () -> Diana.doing, this::panel)
         .onBadge(() -> DianaStats.nextView(ID))
         .onReset(this::reset);
   }

   private void reset() {
      DianaStats.Stats s = DianaStats.shown(ID);
      s.items.clear();
      s.shared.clear();
      s.burrows = 0L;
      s.digCoins = 0L;
      s.scavengerCoins = 0L;
      s.profitMs = 0L;
      DianaStats.save();
   }

   /** Title and party message for the drops worth stopping for. */
   private void announce(String name) {
      if (!this.isEnabled()) return;
      String id = DianaStats.dropId(name);
      if (id == null) return;
      if (!DianaDrops.worth(id, Opts.n(ID, "announceMin", 1) * 1_000_000.0)) return;
      double price = ItemValue.unitPrice(id, false);
      String label = DianaStats.label(id);
      DianaSounds.play(ID, "dropSound", DianaSounds.NONE, 1.0);
      // The RNG Drop Totem already shows the drop's name.
      if (Opts.b(ID, "dropTitle", true) && !RngDropTotem.playsFor(id)) Diana.title("§6§l" + label, price > 0.0 ? "§a+" + Diana.num(price) + " coins" : "", 50);
      if (Opts.b(ID, "dropParty", false)) Chat.command("pc Fluffy-Addons: RARE DROP! " + label + (price > 0.0 ? " (" + Diana.num(price) + ")" : ""));
   }

   private PanelHud.Panel panel(boolean preview) {
      DianaStats.Stats s = DianaStats.shown(ID);
      String badge = DianaStats.VIEWS[DianaStats.view(ID)];
      if (preview && s.items.isEmpty()) {
         s = new DianaStats.Stats();
         s.items.put("ULTIMATE_CHIMERA;1", 1L);
         s.items.put("GRIFFIN_FEATHER", 14L);
         s.items.put("ANCIENT_CLAW", 5780L);
         s.burrows = 212L;
         s.digCoins = 1_240_000L;
         s.scavengerCoins = 3_800_000L;
         s.profitMs = 5_520_000L;
      }
      return build(s, badge, Opts.i(ID, "max", 8), DianaStats.active() || preview ? null : "paused");
   }

   static PanelHud hud() {
      return INSTANCE.hud;
   }

   /** What everything in {@code s} is worth, crown progress included if you count it. */
   static double total(DianaStats.Stats s) {
      double total = s.digCoins + s.scavengerCoins;
      for (Map.Entry<String, Long> e : s.items.entrySet()) {
         if (e.getValue() > 0L) total += ItemValue.unitPrice(e.getKey(), false) * e.getValue();
      }
      if (Opts.b(ID, "crown", true) && s.crownCoins > 0L) total += Math.max(0.0, CrownTracker.profit(s));
      return total;
   }

   static PanelHud.Panel build(DianaStats.Stats s, String badge, int max, String state) {
      PanelHud.Panel p = new PanelHud.Panel("Diana Profit");
      p.badge = badge;
      boolean split = Opts.b(ID, "split", true);
      List<Object[]> rows = new ArrayList<>();
      double total = 0.0;
      for (Map.Entry<String, Long> e : new LinkedHashMap<>(s.items).entrySet()) {
         if (e.getValue() <= 0L) continue;
         double v = ItemValue.unitPrice(e.getKey(), false) * e.getValue();
         total += v;
         long ls = split ? s.shared.getOrDefault(e.getKey(), 0L) : 0L;
         rows.add(new Object[]{Diana.num(e.getValue()) + "x " + DianaStats.label(e.getKey()) + (ls > 0L ? " §b(" + ls + " LS)" : ""), v});
      }
      rows.sort((a, b) -> Double.compare((double)b[1], (double)a[1]));
      double hidden = 0.0;
      for (int i = 0; i < rows.size(); i++) {
         double v = (double)rows.get(i)[1];
         if (i < max) p.row((String)rows.get(i)[0], v > 0.0 ? Diana.num(v) : "?");
         else hidden += v;
      }
      if (rows.size() > max) p.row("+" + (rows.size() - max) + " more", Diana.num(hidden), null, PanelHud.LABEL);
      if (Opts.b(ID, "coins", true)) {
         p.row("Dug-up coins", Diana.num(s.digCoins));
         p.row("Scavenger coins", Diana.num(s.scavengerCoins));
      } else {
         p.row("Coins", Diana.num(s.digCoins + s.scavengerCoins));
      }
      total += s.digCoins + s.scavengerCoins;
      if (Opts.b(ID, "crown", true) && s.crownCoins > 0L) {
         double crown = CrownTracker.profit(s);
         if (crown > 0.0) {
            p.row("Crown of Avarice", Diana.num(crown));
            total += crown;
         }
      }
      p.row("Burrows", String.format(java.util.Locale.ROOT, "%,d", s.burrows), s.burrows > 0L && Opts.b(ID, "each", true) ? Diana.num(total / s.burrows) + " each" : null);
      if (Opts.b(ID, "burrowsHour", true)) {
         String rate = DianaStats.perHour(s.burrows, s.profitMs);
         p.row("Burrows/hr", rate == null ? "-" : rate.substring(0, rate.length() - 2));
      }
      p.row("Profit", Diana.num(total), DianaStats.perHour(total, s.profitMs), PanelHud.GOOD);
      p.row("Time", Diana.time(s.profitMs), state);
      return p;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.slider("max", "Items shown", 3, 20, 1, 8, v -> Long.toString(Math.round(v)))
            .toggle("crown", "Count crown progress as profit", true)
            .toggle("burrowsHour", "Show burrows per hour", true)
            .toggle("each", "Show what one burrow is worth", true)
            .toggle("coins", "Dug-up and scavenger coins apart", true)
            .toggle("split", "Show loot shared drops (LS)", true)
            .toggle("freshSession", "Start a new session with the game", false)
            .button("Past Diana events", "Open", () -> DianaEventsScreen.open(s))
            .header("Rare drops")
            .toggle("dropTitle", "Title on valuable drops", true)
            .toggle("dropParty", "Tell your party", false)
            .slider("announceMin", "Only if worth at least", 0, 50, 1, 1, v -> Math.round(v) + "M");
         DianaSounds.options(s, ID, "dropSound", "Drop sound", DianaSounds.NONE, 1.0);
         s.header("Chat")
            .toggle("hideSmall", "Hide coins, feathers and fragments", false)
            .toggle("hideDrops", "Hide every other drop message", false)
            .header("HUD");
         PanelHud.options(s, "dianaprofit", 6);
         PanelHud.clickRow(s, "Switch view or reset");
      });
   }
}

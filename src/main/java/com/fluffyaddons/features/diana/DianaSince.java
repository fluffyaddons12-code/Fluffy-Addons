package com.fluffyaddons.features.diana;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import java.util.Map;
import net.minecraft.client.gui.screens.Screen;

/** Diana Stats: how many mobs since each rare one, how many of those since each drop, and your best Magic Find per drop. */
public final class DianaSince extends Feature {
   public static final DianaSince INSTANCE = new DianaSince();
   private static final String ID = "dianastats";
   private static final String[] VIEWS = {"Since", "Magic Find"};
   private static final Map<Diana.Mob, String> PLURAL = Map.of(
      Diana.Mob.INQUISITOR, "Inquisitors", Diana.Mob.KING, "Kings", Diana.Mob.MANTICORE, "Manticores", Diana.Mob.SPHINX, "Sphinxes",
      Diana.Mob.CHAMPION, "Champions", Diana.Mob.MINOTAUR, "Minotaurs");

   private DianaSince() {
      super(ID, "Diana Stats", "Counts mobs since each rare mob, Inquisitors since a Chimera and so on, and remembers your best Magic Find per drop", Category.EVENTS, false);
   }

   @Override
   public String icon() {
      return "✎";
   }

   @Override
   public int iconColor() {
      return 0xFFB197FC;
   }

   @Override
   public void init() {
      Diana.init(this);
      DianaStats.init();
      RareMobs.init(this);
      PanelHud.register(this, "Diana Stats", "dianastats", 374, 4, 20, () -> Diana.doing, this::panel)
         .onBadge(() -> DianaStats.nextView(ID, 2))
         .onReset(() -> {
            DianaStats.Data d = DianaStats.data();
            if (view() == 1) {
               d.magicFind.clear();
               d.lastFind = "";
            } else {
               d.dropSince.clear();
               d.sharedSince.clear();
               d.stats[2].since.clear();
            }
            DianaStats.save();
         });
   }

   private static int view() {
      return Math.min(1, DianaStats.view(ID));
   }

   static String plural(Diana.Mob mob) {
      return PLURAL.get(mob);
   }

   private static String few(int n, Diana.Mob mob) {
      return n == 1 ? (mob == Diana.Mob.INQUISITOR ? "Inquisitor" : mob == Diana.Mob.KING ? "King" : mob == Diana.Mob.CHAMPION ? "Champion" : mob.label) : PLURAL.get(mob);
   }

   // ---------------------------------------------------------------- chat lines, called before the counters start over; before: you had one already

   static void dug(Diana.Mob mob, int mobs, boolean before) {
      if (INSTANCE.isEnabled() && Opts.b(ID, "chat", true)) Chat.mod("§7Took §e" + mobs + " §7" + (mobs == 1 ? "mob" : "mobs") + " to dig out " + mob.coloured() + (before && mobs == 1 ? " §6§lBack to back!" : ""));
   }

   static void dropped(String id, int mobs, boolean shared, int find, boolean before) {
      if (mobs <= 0 || !INSTANCE.isEnabled() || !Opts.b(ID, "chat", true)) return;
      Diana.Mob from = DianaStats.CHASED.get(id);
      Chat.mod("§7Took §e" + mobs + " " + few(mobs, from) + " §7" + (shared ? "with loot share " : "") + "to get §d" + DianaStats.label(id)
         + (find > 0 ? " §b(+" + find + " Magic Find)" : "") + (before && mobs == 1 ? " §6§lBack to back!" : ""));
   }

   private PanelHud.Panel panel(boolean preview) {
      DianaStats.Data d = DianaStats.data();
      PanelHud.Panel p = new PanelHud.Panel("Diana Stats");
      p.badge = VIEWS[view()];
      if (view() == 1) {
         for (String id : DianaStats.CHASED.keySet()) {
            int best = d.magicFind.getOrDefault(id, 0);
            p.row(DianaStats.label(id), best == 0 ? "-" : "+" + best);
         }
         if (!d.lastFind.isEmpty()) p.row("Last drop", "+" + d.lastFindAmount, DianaStats.label(d.lastFind));
         return p;
      }
      if (Opts.b(ID, "mobs", false)) {
         Map<String, Integer> since = d.stats[2].since;
         for (Diana.Mob m : Diana.Mob.values()) {
            if (!m.rare) continue;
            int n = since.getOrDefault(m.key(), preview ? 17 + m.ordinal() * 23 : 0);
            p.row(m.coloured(), n + (n == 1 ? " mob" : " mobs"));
         }
      }
      boolean shared = Opts.b(ID, "shared", true);
      DianaStats.CHASED.forEach((id, from) -> {
         int n = d.dropSince.getOrDefault(id, 0);
         int ls = d.sharedSince.getOrDefault(id, 0);
         p.row(DianaStats.label(id), n + " " + few(n, from), shared && ls > 0 ? "+" + ls + " LS" : null);
      });
      return p;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.toggle("mobs", "Show mobs since each rare mob too", false)
            .toggle("shared", "Count loot shared mobs apart (LS)", true)
            .toggle("chat", "Say in chat how many it took", true)
            .header("HUD");
         PanelHud.options(s, "dianastats", 20);
         PanelHud.clickRow(s, "Since or Magic Find");
      });
   }
}

package com.fluffyaddons.features.diana;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import java.util.Locale;
import net.minecraft.client.gui.screens.Screen;

/** Diana Mob Tracker: how many of each mob you dug out, their share, and how long since the last rare one. */
public final class DianaMobs extends Feature {
   public static final DianaMobs INSTANCE = new DianaMobs();
   private static final String ID = "dianamobs";

   private DianaMobs() {
      super(ID, "Diana Mob Tracker", "Counts every Diana mob you dig out and how many mobs it has been since each rare one", Category.EVENTS, false);
   }

   @Override
   public String icon() {
      return "♞";
   }

   @Override
   public int iconColor() {
      return 0xFF9BE27A;
   }

   @Override
   public void init() {
      Diana.init(this);
      DianaStats.init();
      PanelHud.register(this, "Diana Mobs", "dianamobs", 4, 112, 16, () -> Diana.doing, this::panel)
         .onBadge(() -> DianaStats.nextView(ID))
         .onReset(() -> {
            DianaStats.Stats s = DianaStats.shown(ID);
            s.mobs.clear();
            s.since.clear();
            s.mobsMs = 0L;
            DianaStats.save();
         });
   }

   private PanelHud.Panel panel(boolean preview) {
      DianaStats.Stats s = DianaStats.shown(ID);
      if (preview && s.mobs.isEmpty()) {
         s = new DianaStats.Stats();
         int[] n = {3, 1, 2, 4, 21, 34, 28, 40, 45, 12, 15, 8};
         for (Diana.Mob m : Diana.Mob.values()) s.mobs.put(m.key(), n[m.ordinal()]);
         for (Diana.Mob m : Diana.Mob.values()) if (m.rare) s.since.put(m.key(), 17 + m.ordinal() * 23);
         s.mobsMs = 5_520_000L;
      }
      int total = 0;
      for (int n : s.mobs.values()) total += n;
      PanelHud.Panel p = new PanelHud.Panel("Diana Mobs");
      p.badge = DianaStats.VIEWS[DianaStats.view(ID)];
      boolean common = Opts.b(ID, "common", true);
      boolean empty = Opts.b(ID, "empty", false);
      boolean since = Opts.b(ID, "since", true);
      for (Diana.Mob m : Diana.Mob.values()) {
         int n = s.mobs.getOrDefault(m.key(), 0);
         if ((!m.rare && !common) || (n == 0 && !m.rare && !empty)) continue;
         String extra = m.rare && since ? s.since.getOrDefault(m.key(), 0) + " since" : String.format(Locale.ROOT, "%.1f%%", total == 0 ? 0.0 : 100.0 * n / total);
         p.row(m.coloured(), Integer.toString(n), extra);
      }
      p.row("Total", Integer.toString(total), s.mobsMs >= 60_000L ? Diana.num(total / (s.mobsMs / 3_600_000.0)) + "/h" : null, PanelHud.GOOD);
      return p;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.toggle("common", "Show common mobs", true)
            .toggle("empty", "Show mobs you haven't dug out yet", false)
            .toggle("since", "Mobs dug since each rare one (instead of its share)", true)
            .header("HUD");
         PanelHud.options(s, "dianamobs", 16);
         s.button("Switch or reset", "Click the HUD with your inventory open", () -> {
         });
      });
   }
}

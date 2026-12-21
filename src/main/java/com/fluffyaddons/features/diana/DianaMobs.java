package com.fluffyaddons.features.diana;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import java.util.Locale;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;

/** Diana Mob Tracker: how many of each mob you dug out, their share, and how long since the last rare one. */
public final class DianaMobs extends Feature {
   public static final DianaMobs INSTANCE = new DianaMobs();
   private static final String ID = "dianamobs";
   private PanelHud hud;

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
      RareMobs.init(this);
      Diana.LISTENERS.add(new Diana.Listener() {
         @Override
         public void mob(Diana.Mob mob, BlockPos pos) {
            boolean shard = mob == Diana.Mob.BULL || mob == Diana.Mob.HARPY || mob == Diana.Mob.MINOTAUR;
            if (shard && DianaMobs.this.isEnabled() && Opts.b(ID, "blackHole", false)) Diana.title("§5§lBlack Hole", "§7for the " + mob.coloured() + " §7shard", 40);
         }
      });
      this.hud = PanelHud.register(this, "Diana Mobs", "dianamobs", 4, 122, 16, () -> Diana.doing, this::panel)
         .onBadge(() -> DianaStats.nextView(ID))
         .onReset(() -> {
            DianaStats.Stats s = DianaStats.shown(ID);
            s.mobs.clear();
            s.since.clear();
            s.sharedMobs.clear();
            s.mobsMs = 0L;
            DianaStats.save();
         });
   }

   private PanelHud.Panel panel(boolean preview) {
      DianaStats.Stats s = DianaStats.shown(ID);
      String badge = DianaStats.VIEWS[DianaStats.view(ID)];
      if (preview && s.mobs.isEmpty()) {
         s = new DianaStats.Stats();
         int[] n = {3, 1, 2, 4, 21, 34, 28, 40, 45, 12, 15, 8};
         for (Diana.Mob m : Diana.Mob.values()) s.mobs.put(m.key(), n[m.ordinal()]);
         for (Diana.Mob m : Diana.Mob.values()) if (m.rare) s.since.put(m.key(), 17 + m.ordinal() * 23);
         s.sharedMobs.put(Diana.Mob.INQUISITOR.key(), 4);
         s.mobsMs = 5_520_000L;
      }
      return build(s, badge);
   }

   static PanelHud hud() {
      return INSTANCE.hud;
   }

   static PanelHud.Panel build(DianaStats.Stats s, String badge) {
      int total = 0;
      for (int n : s.mobs.values()) total += n;
      PanelHud.Panel p = new PanelHud.Panel("Diana Mobs");
      p.badge = badge;
      boolean common = Opts.b(ID, "common", true);
      boolean empty = Opts.b(ID, "empty", false);
      boolean since = Opts.b(ID, "since", true);
      boolean shared = Opts.b(ID, "shared", true);
      for (Diana.Mob m : Diana.Mob.values()) {
         int n = s.mobs.getOrDefault(m.key(), 0);
         if ((!m.rare && !common) || (n == 0 && !m.rare && !empty)) continue;
         String extra = m.rare && since ? s.since.getOrDefault(m.key(), 0) + " since" : String.format(Locale.ROOT, "%.1f%%", total == 0 ? 0.0 : 100.0 * n / total);
         int ls = shared ? s.sharedMobs.getOrDefault(m.key(), 0) : 0;
         p.row(m.coloured(), ls > 0 ? n + " §b+" + ls + " LS" : Integer.toString(n), extra);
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
            .toggle("shared", "Add rare mobs you had loot share on (LS)", true)
            .toggle("blackHole", "Black Hole title for mobs with a shard", false)
            .toggle("hideMobs", "Hide the dug-out messages in chat", false)
            .button("Past Diana events", "Open", () -> DianaEventsScreen.open(s))
            .header("HUD");
         PanelHud.options(s, "dianamobs", 16);
         s.button("Switch or reset", "Click the HUD with your inventory open", () -> {
         });
      });
   }
}

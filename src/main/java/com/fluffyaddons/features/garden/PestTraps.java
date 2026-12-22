package com.fluffyaddons.features.garden;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.TabLines;
import net.minecraft.client.gui.screens.Screen;

/** Pest Trap Warnings: says so when a trap is full or has no bait. */
public final class PestTraps extends Feature {
   public static final PestTraps INSTANCE = new PestTraps();
   private static final String ID = "pesttraps";
   private static String full = "";
   private static String bait = "";
   private static long fullAt;
   private static long baitAt;

   private PestTraps() {
      super(ID, "Pest Trap Warnings", "Garden: warns you when a pest trap is full or out of bait (needs the Pest Traps tab widget)", Category.FARMING, false);
   }

   @Override
   public String icon() {
      return "⊠";
   }

   @Override
   public int iconColor() {
      return 0xFFFFB86C;
   }

   @Override
   public void init() {
      Garden.use(this);
      Garden.everySecond(() -> {
         if (!this.isEnabled()) return;
         String nowFull = "";
         String nowBait = "";
         for (String raw : TabLines.widget("Pest Traps")) {
            String l = Garden.plain(raw);
            if (l.startsWith("Full Traps:")) nowFull = traps(l);
            else if (l.startsWith("No Bait:")) nowBait = traps(l);
         }
         long now = System.currentTimeMillis();
         long again = Opts.i(ID, "again", 5) * 60_000L;
         if (nowFull.isEmpty()) fullAt = 0L;
         else if (!nowFull.equals(full) || now - fullAt > again) {
            fullAt = now;
            if (Opts.b(ID, "full", true)) warn("§cPest trap full", nowFull);
         }
         full = nowFull;
         if (nowBait.isEmpty()) baitAt = 0L;
         else if (!nowBait.equals(bait) || now - baitAt > again) {
            baitAt = now;
            if (Opts.b(ID, "bait", true)) warn("§ePest trap without bait", nowBait);
         }
         bait = nowBait;
      });
   }

   /** "#1, #2", or empty for None. */
   private static String traps(String line) {
      String v = line.substring(line.indexOf(':') + 1).trim();
      return v.contains("#") ? v : "";
   }

   private static void warn(String what, String traps) {
      if (Opts.b(ID, "title", true)) Garden.alert(ID, what, "§7Trap §b" + traps, 0.9F);
      if (Opts.b(ID, "chat", true)) Chat.mod(what + " §7(trap §b" + traps + "§7)");
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("full", "Full traps", true)
         .toggle("bait", "Traps without bait", true)
         .toggle("title", "Title and sound", true)
         .toggle("chat", "Chat message", true)
         .slider("again", "Remind me every", 1, 30, 1, 5, v -> Math.round(v) + " min"));
   }
}

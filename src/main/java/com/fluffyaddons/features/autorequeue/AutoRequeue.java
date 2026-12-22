package com.fluffyaddons.features.autorequeue;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.PartyTracker;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.core.util.Ticks;
import java.util.regex.Pattern;
import net.minecraft.client.gui.screens.Screen;

/** Auto Requeue: when a dungeon run ends, starts the next run of the same floor after a short delay. */
public final class AutoRequeue extends Feature {
   public static final AutoRequeue INSTANCE = new AutoRequeue();
   private static final String ID = "autorequeue";
   private static final Pattern END = Pattern.compile("^ *> EXTRA STATS <$");
   private static final Pattern DT = Pattern.compile("^Party > (?:\\[[^]]+] )?\\w{1,16}: ?[!.]?(?:dt|downtime)\\b.*", Pattern.CASE_INSENSITIVE);
   private static final String[] FLOORS = {"ENTRANCE", "ONE", "TWO", "THREE", "FOUR", "FIVE", "SIX", "SEVEN"};
   private static final String[] COMMANDS = {"/joininstance", "/instancerequeue"};
   private boolean downtime;
   private boolean cancelled;

   private AutoRequeue() {
      super(ID, "Auto Requeue", "Starts the next run of the same floor when a dungeon run ends", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "↻";
   }

   @Override
   public void init() {
      PartyTracker.wanted = true;
      PartyTracker.register();
      ChatBus.listen((message, overlay) -> {
         if (overlay || !this.isEnabled()) return;
         String s = PlainText.of(message);
         if (DT.matcher(s).matches()) {
            this.downtime = true;
         } else if (s.startsWith("Party > ") && s.toLowerCase().matches(".*: ?[!.]?(cancel|stop) ?requeue.*")) {
            this.cancelled = true;
         } else if (END.matcher(s).matches() && Dungeon.inDungeon()) {
            this.onRunEnd();
         }
      });
   }

   private void feedback(String msg) {
      if (Opts.b(ID, "feedback", true)) Ticks.later(20, () -> Chat.mod("§bAuto Requeue §7» §f" + msg));
   }

   private boolean partyOk() {
      if (!Opts.b(ID, "checkParty", true)) return true;
      if (!PartyTracker.inParty) {
         this.feedback("Not in a party.");
         return false;
      }
      if (!PartyTracker.isLeader()) {
         this.feedback("You are not the party leader.");
         return false;
      }
      int min = (int) Opts.n(ID, "minParty", 5);
      int size = PartyTracker.MEMBERS.size();
      if (size < min) {
         this.feedback("Not enough players in the party (" + size + "/" + min + ").");
         return false;
      }
      return true;
   }

   private void onRunEnd() {
      int floor = Dungeon.floor();
      boolean master = Dungeon.master();
      boolean dt = this.downtime;
      this.downtime = false;
      this.cancelled = false;
      if (floor < 0 || floor > 7) return;
      if (dt) {
         this.feedback("Someone asked for downtime, not requeueing.");
         return;
      }
      if (!this.partyOk()) return;
      int delay = (int) Opts.n(ID, "delay", 5);
      this.feedback("Requeueing in " + delay + "s. Type §e!cancel requeue§f in party chat to stop.");
      Ticks.later(delay * 20, () -> {
         if (!this.isEnabled()) return;
         if (this.downtime || this.cancelled) {
            this.feedback(this.cancelled ? "Requeue cancelled." : "Someone asked for downtime, not requeueing.");
            this.downtime = false;
            this.cancelled = false;
            return;
         }
         if (Opts.b(ID, "checkParty", true) && !PartyTracker.isLeader()) {
            this.feedback("You are not the party leader.");
            return;
         }
         if (Opts.i(ID, "command", 0) == 1) {
            Chat.command("instancerequeue");
         } else {
            String type = (master ? "MASTER_" : "") + "CATACOMBS" + (floor > 0 ? "_FLOOR" : "") + "_" + FLOORS[floor];
            Chat.command("joininstance " + type);
         }
      });
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .dropdown("command", "Requeue command", COMMANDS, 0)
         .toggle("checkParty", "Only as party leader", true)
         .slider("minParty", "Minimum party size", 1, 5, 1, 5, v -> String.valueOf((int) v))
         .slider("delay", "Delay", 1, 10, 1, 5, v -> (int) v + "s")
         .toggle("feedback", "Chat feedback", true));
   }
}

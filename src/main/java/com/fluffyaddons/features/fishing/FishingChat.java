package com.fluffyaddons.features.fishing;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.PartyTracker;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** The chat side of fishing: shorter catch messages, and answers for the party. After Feesh by Sleepy-Panda (Apache-2.0). */
public final class FishingChat {
   private FishingChat() {
   }

   /** Fishing Chat: one short line per sea creature, and no lines for common trophy fish. */
   public static final class Tidy extends Feature {
      public static final Tidy INSTANCE = new Tidy();
      private static final String ID = "fishingchat";
      private static final Pattern TROPHY = Pattern.compile("^\\W*TROPHY (FISH|FROG)! You caught (?:an? )?.+? (BRONZE|SILVER|GOLD|DIAMOND)(?: x\\d+)?[!.]$");
      private static final Pattern SHARE = Pattern.compile("^LOOT SHARE!? You received .+ for assisting \\w+!$");
      private long doubleAt;

      private Tidy() {
         super(ID, "Fishing Chat", "Shortens sea creature catch messages and can hide common trophy fish and trophy frog catches", Category.FISHING, false);
      }

      @Override
      public String icon() {
         return "✉";
      }

      @Override
      public void init() {
         Fishing.use(this, false);
         // Runs after every module has read the message.
         ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> overlay || !this.isEnabled() || !Fishing.here() || this.keep(PlainText.trimmed(message)));
      }

      private boolean keep(String s) {
         if (Opts.b(ID, "compact", true)) {
            if (s.startsWith("It's a Double Hook!")) {
               this.doubleAt = Fishing.now();
               return false;
            }
            Fishing.Creature c = Fishing.byText(s);
            if (c != null) {
               boolean dbl = Fishing.now() - this.doubleAt < 1000L;
               this.doubleAt = 0L;
               String n = Fishing.an(c.name());
               Chat.local(Component.literal((dbl ? "§b§lDOUBLE HOOK! " : "") + "§7" + Character.toUpperCase(n.charAt(0)) + n.substring(1, n.indexOf(' ') + 1) + c.shown() + " §7has spawned!"));
               return false;
            }
         }
         if (s.contains("TROPHY F")) {
            Matcher m = TROPHY.matcher(s);
            if (m.matches()) return !Opts.b(ID, (m.group(1).equals("FISH") ? "fish" : "frog") + m.group(2), false);
         }
         return !(s.startsWith("LOOT SHARE") && Opts.b(ID, "share", false) && Fishing.frozenBlaze() && SHARE.matcher(s).matches());
      }

      @Override
      public Screen createSettingsScreen(Screen parent) {
         return new OptsScreen(parent, this, s -> {
            s.toggle("compact", "Short sea creature messages", true)
               .toggle("share", "Hide Loot Share in Frozen Blaze armor", false);
            for (String kind : new String[]{"fish", "frog"}) {
               s.header("Hide trophy " + kind + " catches");
               for (String t : new String[]{"BRONZE", "SILVER", "GOLD", "DIAMOND"}) s.toggle(kind + t, t.charAt(0) + t.substring(1).toLowerCase(Locale.ROOT), false);
            }
         });
      }
   }

   /** Fishing Party Commands: !fish profit and more, answered in party chat. */
   public static final class PartyCommands extends Feature {
      public static final PartyCommands INSTANCE = new PartyCommands();
      private static final String ID = "fishingpartycommands";
      private static final Pattern ASK = Pattern.compile("^Party > (?:\\[[^]]*] ?)?(\\w{1,16})(?: \\W)?: ?!(?:fish|feesh|f) (.+)$");
      private static final Pattern TOP = Pattern.compile("^top ?(\\d{1,2})$");
      private long lastAt;

      private PartyCommands() {
         super(ID, "Fishing Party Commands", "Answers !fish in party chat with your profit, catches per hour or Double Hook chance", Category.FISHING, false);
      }

      @Override
      public String icon() {
         return "!";
      }

      @Override
      public void init() {
         Fishing.use(this, false);
         Fishing.CHAT.add(s -> {
            if (!this.isEnabled() || !s.startsWith("Party > ")) return;
            Matcher m = ASK.matcher(s);
            if (!m.matches()) return;
            boolean own = m.group(1).equalsIgnoreCase(Fishing.self());
            if (!own && Opts.b(ID, "own", false) || Fishing.now() - this.lastAt < 4000L) return;
            String answer = answer(m.group(2).trim().toLowerCase(Locale.ROOT));
            if (answer == null) return;
            this.lastAt = Fishing.now();
            // Hypixel refuses a second message sent right after your own.
            CompletableFuture.delayedExecutor(own ? 1000 : 300, TimeUnit.MILLISECONDS).execute(() -> {
               if (PartyTracker.inParty || own) Chat.command("pc " + answer);
            });
         });
      }

      static String answer(String q) {
         switch (q) {
            case "catches/h", "c/h":
               return FishingTrackers.Speed.perHour(0);
            case "sc/h":
               return FishingTrackers.Speed.perHour(2);
            case "dhc":
               return FishingTrackers.Creatures.doubleHooks();
            default:
         }
         boolean total = q.startsWith("profittotal");
         if (!total && !q.startsWith("profit")) return null;
         String rest = q.substring(total ? 11 : 6);
         if (rest.isEmpty()) return FishingProfit.net(total);
         if (rest.charAt(0) != ' ') return null;
         rest = rest.trim();
         Matcher m = TOP.matcher(rest);
         return m.matches() ? FishingProfit.top(total, Integer.parseInt(m.group(1))) : FishingProfit.item(total, rest);
      }

      @Override
      public Screen createSettingsScreen(Screen parent) {
         return new OptsScreen(parent, this, s -> s
            .toggle("own", "Only answer me", false)
            .header("Type in party chat")
            .button("!fish profit", "Session profit", () -> {})
            .button("!fish profittotal", "Total profit", () -> {})
            .button("!fish profit top1", "Best item", () -> {})
            .button("!fish profit <item>", "One item", () -> {})
            .button("!fish c/h", "Catches per hour", () -> {})
            .button("!fish sc/h", "Sea creatures per hour", () -> {})
            .button("!fish dhc", "Double Hook chance", () -> {}));
      }
   }
}

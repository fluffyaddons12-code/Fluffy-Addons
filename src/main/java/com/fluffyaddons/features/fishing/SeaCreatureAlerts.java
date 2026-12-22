package com.fluffyaddons.features.fishing;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.PartyTracker;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.diana.DianaSounds;
import com.fluffyaddons.features.dungeons.MoreHelpers;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

/** Sea Creature Alerts: a big alert for the rare sea creatures you, your party or (Reindrake) your lobby get, and sharing yours. */
public final class SeaCreatureAlerts extends Feature {
   public static final SeaCreatureAlerts INSTANCE = new SeaCreatureAlerts();
   private static final String ID = "seacreaturealerts";
   /** Not told to the party unless asked for. */
   private static final Set<String> NOT_SHARED = Set.of("Alligator", "Carrot King");
   private static final Set<String> ALL_CHAT = Set.of("Thunder", "Lord Jawbus", "Ragnarok", "Vanquisher", "Wiki Tiki", "Titanoboa", "Giant Isopod", "Frog Prince");
   private static final Pattern PARTY = Pattern.compile("^Party > (?:\\[[^]]*] ?)?(\\w{1,16})[^:]{0,4}: (.+)$");
   /** The ways this mod, Feesh and other mods announce a catch; group 1 is the creature. */
   private static final Pattern[] SPAWNED = {
      Pattern.compile("^--> An? (.+?) has spawned .*<--.*$"),
      Pattern.compile("^(?:DOUBLE HOOK: )?I caught an? (.+?)!$"),
      Pattern.compile("^WOAH! An? (.+?) just surfaced!.*$"),
      Pattern.compile("^(.+?) spawned!$")
   };
   private static final Pattern SPAWNED_TWO = Pattern.compile("^--> DOUBLE HOOK! Two (.+?)s have spawned .*<--.*$");
   private static final Pattern[] COCOONED = {
      Pattern.compile("^--> An? (.+?) was cocooned .*<--.*$"),
      Pattern.compile("^My (.+?) has been cocooned!$"),
      Pattern.compile("^WOAH! An? (.+?) was cocooned!$")
   };
   private static final Pattern REINDRAKE = Pattern.compile("^WOAH! (?:\\[[^]]+] )?(\\w{1,16}) summoned (a|two|TWO) Reindrakes? from the depths!.*$");

   private SeaCreatureAlerts() {
      super(ID, "Sea Creature Alerts", "Title and sound for rare sea creatures from you and your party, cocoons and double hooks, and tells your party about yours", Category.FISHING, false);
   }

   @Override
   public String icon() {
      return "🐙";
   }

   private static boolean b(String key, boolean def) {
      return Opts.b(ID, key, def);
   }

   private static boolean wanted(Fishing.Creature c) {
      return b("sc:" + c.name(), c.rare());
   }

   @Override
   public void init() {
      Fishing.use(this, false);
      PartyTracker.register();
      BooleanSupplier others = PartyTracker.alsoWanted;
      PartyTracker.alsoWanted = () -> others.getAsBoolean() || this.isEnabled() && b("party", MoreHelpers.oldSeaCreatureParty());
      Fishing.CATCHES.add(c -> {
         if (this.isEnabled()) own(c);
      });
      Fishing.COCOONS.add(c -> {
         if (!this.isEnabled() || !b("cocoon", true) || !wanted(c)) return;
         Fishing.alert(ID, c.shown(), "§fwas cocooned!");
         if (b("party", MoreHelpers.oldSeaCreatureParty()) && PartyTracker.inParty) Chat.command("pc --> " + capital(Fishing.an(c.name())) + " was cocooned <--");
      });
      Fishing.CHAT.add(s -> {
         if (!this.isEnabled()) return;
         if (s.startsWith("Party > ")) party(s);
         else if (s.startsWith("WOAH! ") && b("reindrake", true)) reindrake(s);
      });
   }

   private static void own(Fishing.Catch got) {
      Fishing.Creature c = got.creature();
      if (!wanted(c)) {
         if (got.dbl() && b("double", true)) HotspotFinder.title("", "§b§lDOUBLE HOOK!", 25);
         return;
      }
      if (b("own", true)) Fishing.alert(ID, c.shown(), got.dbl() ? "§b§lDOUBLE HOOK!" : "");
      if (b("party", MoreHelpers.oldSeaCreatureParty()) && PartyTracker.inParty && !(NOT_SHARED.contains(c.name()) && !b("shareAll", false))) {
         Chat.command("pc --> " + (got.dbl() ? "DOUBLE HOOK! Two " + c.name() + "s have spawned" : capital(Fishing.an(c.name())) + " has spawned") + " <--");
      }
      if (b("allChat", false) && ALL_CHAT.contains(c.name())) allChat(got);
   }

   private static void allChat(Fishing.Catch got) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null) return;
      boolean isopod = got.creature().name().equals("Giant Isopod");
      // The Isopod comes up in the middle of the lake, wherever you stand.
      String at = isopod ? "x: -642, y: 157, z: 183" : "x: " + mc.player.getBlockX() + ", y: " + mc.player.getBlockY() + ", z: " + mc.player.getBlockZ();
      String zone = Skyblock.area();
      if (zone.contains(" / ")) zone = zone.substring(0, zone.indexOf(" / "));
      Chat.command("ac " + at + " | " + got.creature().name() + (got.dbl() ? " x2" : "") + " spawned" + (zone.isEmpty() ? "" : " at " + (isopod ? "Torrhus Springs" : zone)));
   }

   private static String capital(String s) {
      return Character.toUpperCase(s.charAt(0)) + s.substring(1);
   }

   private static void party(String line) {
      Matcher p = PARTY.matcher(line);
      if (!p.matches() || p.group(1).equalsIgnoreCase(Fishing.self())) return;
      String text = p.group(2).trim();
      if (b("others", true)) {
         Matcher two = SPAWNED_TWO.matcher(text);
         Fishing.Creature c = two.matches() ? find(two.group(1)) : first(SPAWNED, text);
         if (c != null) {
            if (!wanted(c)) return;
            Fishing.alert(ID, c.shown(), "§f" + p.group(1) + (two.matches() || text.contains("Double Hook") || text.startsWith("DOUBLE HOOK") ? "  §b§lDOUBLE HOOK!" : ""));
            if (c.name().equals("Nessie")) warp("Murkwater Loch", "warp murk");
            else if (c.name().equals("Giant Isopod")) warp("Torrhus Springs", "warp springs");
            return;
         }
      }
      if (b("cocoon", true)) {
         Fishing.Creature c = first(COCOONED, text);
         if (c != null && wanted(c)) Fishing.alert(ID, c.shown(), "§f" + p.group(1) + " cocooned it");
      }
   }

   private static Fishing.Creature first(Pattern[] list, String text) {
      for (Pattern x : list) {
         Matcher m = x.matcher(text);
         if (m.matches()) return find(m.group(1));
      }
      return null;
   }

   /** Also by the shorter name some mods use ("Loch Emperor"). */
   private static Fishing.Creature find(String name) {
      Fishing.Creature c = Fishing.creature(name);
      return c != null ? c : Fishing.creature("The " + name);
   }

   private static void reindrake(String line) {
      Matcher m = REINDRAKE.matcher(line);
      if (!m.matches() || m.group(1).equalsIgnoreCase(Fishing.self())) return;
      Fishing.alert(ID, "§6Reindrake", "§f" + m.group(1) + (m.group(2).equals("a") ? "" : " summoned two"));
      warp("the Glacial Cave spawn", "warp jerry");
   }

   /** A chat line that warps you when clicked. */
   static void warp(String place, String command) {
      Chat.mod(Component.literal("§eClick to warp to " + place).withStyle(st -> st.withClickEvent(new ClickEvent.RunCommand("/" + command))
         .withHoverEvent(new HoverEvent.ShowText(Component.literal("§7/" + command)))));
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.button("Test", "▶ Play", () -> Fishing.alert(ID, "§dLord Jawbus", "§b§lDOUBLE HOOK!"))
            .header("Alerts")
            .toggle("own", "Your catches", true)
            .toggle("others", "Party members' catches", true)
            .toggle("cocoon", "Cocooned creatures", true)
            .toggle("double", "Every Double Hook", true)
            .toggle("reindrake", "Any Reindrake in the lobby", true);
         DianaSounds.options(s, ID, "sound", "Sound", DianaSounds.PLING, 1.0);
         s.header("Share your catches")
            .toggle("party", "Tell your party", MoreHelpers.oldSeaCreatureParty())
            .toggle("shareAll", "Also Alligator and Carrot King", false)
            .toggle("allChat", "Coordinates of the big ones in all chat", false)
            .header("Sea creatures");
         for (Fishing.Creature c : Fishing.creatures()) if (c.rare()) s.toggle("sc:" + c.name(), c.name(), true);
      });
   }
}

package com.fluffyaddons.features.waypoints;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

/** "/wp ...". Everything after it is one text that is read here, so ids, names and coordinates can stand in the same places. */
final class Commands {
   /** What went wrong, as it is shown in chat. */
   private static final class Stop extends RuntimeException {
      Stop(String why) {
         super(why, null, false, false);
      }
   }

   private record Help(String use, String what) {
   }

   private static final Map<String, List<Help>> HELP = new LinkedHashMap<>();
   private static final Map<String, Integer> FLAGS = new LinkedHashMap<>();
   private static final Map<String, Integer> TYPES = new LinkedHashMap<>();
   private static final Pattern AXIS = Pattern.compile("(~)?([+-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+))?");
   private static final long FILE_MAX = 8L << 20;
   private static final List<String> SWITCH = List.of("on", "off", "toggle");

   static {
      FLAGS.put("tiny", Point.TINY);
      FLAGS.put("filled", Point.FILLED);
      FLAGS.put("hide-after-parent", Point.GONE_WITH_PARENT);
      FLAGS.put("stand-to-skip", Point.ON_STAND);
      FLAGS.put("interact-to-skip", Point.ON_CLICK);
      FLAGS.put("mine-to-skip", Point.ON_MINE);
      FLAGS.put("line-of-sight", Point.BEHIND_WALLS);
      for (Kinds k : Kinds.values()) {
         TYPES.put(k.name().toLowerCase(Locale.ROOT).replace('_', '-'), k.flag);
      }
      help("basics", "help [section]", "Show one help section, or all commands", "list", "List routes in this zone; click one to set it as the target route",
         "target [route|auto]", "Show or pin the target route used by route and waypoint commands and new waypoints", "waypoints [route]",
         "List the waypoints of a route with their numbers", "gui [id|dungeon]", "Open the menu, at a route or waypoint ID, or at the dungeon room routes",
         "settings", "Open the settings");
      help("routes", "route <id> <command>", "Run a route command on a route by ID, such as /wp route @mod1 rename Divan loop", "route new <name>",
         "Create a route in this zone and set it as the target route", "route rename <name>", "Rename the target route", "route mode <sequence|static>",
         "One waypoint at a time, or all at once", "route radius <blocks>", "How close counts as reaching a waypoint", "route icon <item|none> [glint]",
         "Set the route icon", "route skipahead [on|off]", "Reaching a later waypoint advances the route to it", "route colormode <static|auto|manual>",
         "How waypoints get their color", "route color <hex>", "Set one color for the whole route", "route gradient <start> <end>", "Set a color gradient",
         "route zone <zone|current>", "Move the target route to another zone", "route move <up|down>", "Move the target route in the list",
         "route folder <folder|none>", "Move the target route into a folder, or out of it", "route delete [confirm]", "Delete the target route",
         "show <route|all>", "Show a hidden route, or all routes in this zone", "hide [route|all]", "Hide a route, or all routes in this zone",
         "folder <new|rename|color|delete> ...", "Change folders in this zone; quote names with spaces", "edit [route]", "Open a route in the editor",
         "appearance [route|waypoint|zone|everywhere]", "Edit how waypoints look", "clear [confirm]", "Delete all routes in this zone");
      help("waypoints", "add [name]", "Add a waypoint at your position to the target route", "add <x> <y> <z> [name]", "Add a waypoint; ~ or rel is relative to you",
         "insert <#> [x y z] [name]", "Insert a waypoint before waypoint #", "remove <#|id>", "Remove a waypoint", "move <#> <#>", "Move a waypoint to another one's place",
         "waypoint <#>", "Show a waypoint's position and name", "waypoint <#> rename [name]", "Rename a waypoint, or clear its name", "waypoint <#> here",
         "Move a waypoint to your position", "waypoint <#> at <x> <y> <z>", "Move a waypoint to coordinates", "waypoint <#> <up|down>", "Move a waypoint one place",
         "waypoint <#> color <hex|reset>", "Set or reset its color", "waypoint <#> radius <blocks>", "Its own reach radius; 0 uses the route's",
         "waypoint <#> <enable|disable>", "Turn a waypoint on or off without deleting it", "waypoint <#> current", "Make it the current waypoint",
         "waypoint <#> sub", "Turn it into a subwaypoint, or back", "waypoint <#> addsub [name]", "Add a subwaypoint at your position",
         "waypoint <#> flag <flag> [on|off]", "Toggle a flag: " + String.join(", ", FLAGS.keySet()), "waypoint <#> type <type>",
         "Set a dungeon waypoint's type, or none", "waypoint <#> appearance", "Edit how it looks");
      help("progress", "skip", "Advance active routes by one waypoint", "unskip", "Move active routes back one waypoint", "skipto <#>",
         "Set the current waypoint of the target route", "reset", "Reset the target route's progress", "visible <previous|next> <count|all>",
         "How many previous or next waypoints show", "visible current <on|off>", "Show or hide the current waypoint", "editmode", "Toggle in-world edit mode");
      help("sharing", "export [routes|bare|names|nonames]", "Export the target route; routes exports all saved routes", "export <ids>",
         "Export routes or waypoints by ID, such as @mod1 @mod2#5", "export dungeon", "Export every saved dungeon room route", "import [payload]",
         "Import from the clipboard or the given code", "import relative [payload]", "Import with the first waypoint at your position", "importfile <path>",
         "Import a waypoint file");
      help("chat", "addtemp [at <x> <y> <z> [name]]", "Add a temporary waypoint", "coords [label]", "Send your coordinates in chat", "blacklist",
         "List senders whose chat coordinates are ignored", "blacklist <add|remove> <name>", "Ignore a sender's chat coordinates, or stop that");
   }

   private final Waypoints feature;
   private final Library library;
   private final Prefs prefs;
   private final Minecraft mc = Minecraft.getInstance();

   private Commands(Waypoints feature) {
      this.feature = feature;
      this.library = feature.library;
      this.prefs = feature.prefs;
   }

   private static void help(String section, String... rows) {
      List<Help> out = new ArrayList<>();
      for (int i = 0; i < rows.length; i += 2) {
         out.add(new Help(rows[i], rows[i + 1]));
      }
      HELP.put(section, out);
   }

   static void register(Waypoints feature) {
      Commands c = new Commands(feature);
      ClientCommandRegistrationCallback.EVENT.register((d, access) -> {
         for (String name : List.of("wp", "wptr", "waypointer")) {
            d.register(ClientCommands.literal(name).executes(ctx -> c.run("gui")).then(ClientCommands.argument("command", StringArgumentType.greedyString())
               .suggests((ctx, b) -> c.suggest(b)).executes(ctx -> c.run(StringArgumentType.getString(ctx, "command")))));
         }
         d.register(ClientCommands.literal("wpd").executes(ctx -> c.run("gui dungeon")));
      });
   }

   private int run(String text) {
      if (!Waypoints.on()) {
         Waypoints.tell("Waypoints is turned off. Turn it on in /fluffy.", ChatFormatting.RED);
         return 0;
      }
      try {
         this.run(new Words(text));
         return 1;
      } catch (Stop e) {
         Waypoints.tell(e.getMessage(), ChatFormatting.RED);
         return 0;
      }
   }

   // ----- reading -----

   /** The words typed, one after the other. Quotes hold a name with spaces together. */
   private static final class Words {
      private String rest;

      Words(String text) {
         this.rest = text.strip();
      }

      boolean isEmpty() {
         return this.rest.isEmpty();
      }

      String rest() {
         String s = this.rest;
         this.rest = "";
         return s.length() > 1 && s.startsWith("\"") && s.endsWith("\"") ? s.substring(1, s.length() - 1) : s;
      }

      String peek() {
         String keep = this.rest;
         String word = this.rest.isEmpty() ? "" : this.next("");
         this.rest = keep;
         return word;
      }

      /** The next word; "" when there is none and nothing is missing. */
      String next(String missing) {
         if (this.rest.isEmpty()) {
            if (missing.isEmpty()) {
               return "";
            }
            throw new Stop(missing);
         }
         int end;
         String word;
         if (this.rest.startsWith("\"") && this.rest.indexOf('"', 1) > 0) {
            end = this.rest.indexOf('"', 1) + 1;
            word = this.rest.substring(1, end - 1);
         } else {
            end = this.rest.indexOf(' ');
            end = end < 0 ? this.rest.length() : end;
            word = this.rest.substring(0, end);
         }
         this.rest = this.rest.substring(end).strip();
         return word;
      }

      String low(String missing) {
         return this.next(missing).toLowerCase(Locale.ROOT);
      }

      boolean take(String word) {
         if (this.peek().equalsIgnoreCase(word)) {
            this.next("");
            return true;
         }
         return false;
      }

      void end() {
         if (!this.rest.isEmpty()) {
            throw new Stop("Unexpected text: " + this.rest);
         }
      }
   }

   /** Reads "10 64 -5", "~ ~2 ~" or "rel 0 2 0" and leaves the rest; null when the text doesn't start with coordinates. */
   private int[] place(Words w, boolean needed) {
      String all = w.rest;
      boolean relative = w.take("rel") || w.take("relative");
      double[] v = new double[3];
      boolean[] own = new boolean[3];
      boolean tilde = false;
      int read = 0;
      while (read < 3 && !w.isEmpty()) {
         String before = w.rest;
         String word = w.next("").replaceAll("^,|,$", "");
         // "10,64,-5" is one word.
         if (word.indexOf(',') > 0) {
            w.rest = word.replace(',', ' ') + " " + w.rest;
            continue;
         }
         Matcher m = AXIS.matcher(word);
         if (word.isEmpty() || !m.matches()) {
            w.rest = before;
            break;
         }
         own[read] = relative || m.group(1) != null;
         tilde |= m.group(1) != null;
         v[read++] = m.group(2) == null ? 0 : Double.parseDouble(m.group(2));
      }
      if (read < 3) {
         if (needed || tilde || relative && read > 0 || read == 2 && w.isEmpty()) {
            throw new Stop("Give three coordinates: x y z. Use ~ for your own position, like ~ ~2 ~, or rel 0 2 0.");
         }
         w.rest = all;
         return null;
      }
      int[] out = new int[3];
      BlockPos here = own[0] || own[1] || own[2] ? this.here() : BlockPos.ZERO;
      int[] base = {here.getX(), here.getY(), here.getZ()};
      for (int i = 0; i < 3; i++) {
         double at = Math.floor(own[i] ? base[i] + v[i] : v[i]);
         if (Math.abs(at) > (i == 1 ? 20_000 : 30_000_000)) {
            throw new Stop("Those coordinates are outside the world.");
         }
         out[i] = (int)at;
      }
      if (w.rest.startsWith(",")) {
         w.rest = w.rest.substring(1).strip();
      }
      return out;
   }

   private BlockPos here() {
      if (this.mc.player == null) {
         throw new Stop("Not in a world.");
      }
      return Waypoints.under(this.mc);
   }

   private static double number(String s) {
      try {
         double d = Double.parseDouble(s.replace(',', '.'));
         if (Double.isFinite(d)) {
            return d;
         }
      } catch (NumberFormatException e) {
         // said below
      }
      throw new Stop("\"" + s + "\" is not a number.");
   }

   private static int color(String s) {
      int c = ColorScreen.read(s);
      if (c < 0) {
         throw new Stop("\"" + s + "\" is not a valid color. Use a 6-digit hex code, such as 58C878.");
      }
      return c;
   }

   private static boolean state(Words w, boolean now) {
      String s = w.low("");
      return switch (s) {
         case "on", "true" -> true;
         case "off", "false" -> false;
         case "", "toggle" -> !now;
         default -> throw new Stop("Invalid state \"" + s + "\". Use on, off, or toggle.");
      };
   }

   private String zone() {
      return this.library.hereOrUnknown();
   }

   private String zoneName() {
      return this.zone().equals(Zones.UNKNOWN) ? "this zone" : Zones.name(this.zone());
   }

   private String knownZone() {
      if (this.zone().equals(Zones.UNKNOWN)) {
         throw new Stop("The current zone has not been detected yet.");
      }
      return this.zone();
   }

   private List<Route> listed() {
      List<Route> out = new ArrayList<>(this.library.ordered(this.zone()));
      String shared = Zones.shared(this.zone());
      if (!shared.equals(this.zone())) {
         out.addAll(this.library.ordered(shared));
      }
      Route target = this.library.target();
      if (target != null && !target.temporary && !out.contains(Editing.saved(target))) {
         out.add(Editing.saved(target));
      }
      return out;
   }

   private Route target() {
      Route r = this.library.target();
      if (r == null) {
         throw new Stop("No routes in " + this.zoneName() + " yet.");
      }
      return Editing.saved(r);
   }

   private Route route(String ref) {
      if (ref.startsWith("@")) {
         Route r = this.library.find(ref);
         if (r == null) {
            throw new Stop("No route " + ref + ". Press Tab to list routes; use @1 for the first one here.");
         }
         return r;
      }
      Route byId = this.library.get(ref);
      if (byId != null) {
         return byId;
      }
      List<Route> all = this.listed();
      if (ref.matches("\\d{1,6}")) {
         int n = Integer.parseInt(ref);
         if (n < 1 || n > all.size()) {
            throw new Stop("No route " + ref + ". " + this.zoneName() + " has " + all.size() + ".");
         }
         return all.get(n - 1);
      }
      return named(all, r -> r.name, ref, "route", this.zoneName());
   }

   private static <T> T named(List<T> all, Function<T, String> name, String ref, String what, String where) {
      if (ref.isBlank()) {
         throw new Stop("Specify a " + what + " name or number.");
      }
      String low = ref.strip().toLowerCase(Locale.ROOT);
      List<T> found = all.stream().filter(t -> name.apply(t).strip().equalsIgnoreCase(low)).toList();
      if (found.isEmpty()) {
         found = all.stream().filter(t -> name.apply(t).toLowerCase(Locale.ROOT).startsWith(low)).toList();
      }
      if (found.isEmpty()) {
         throw new Stop("No " + what + " called \"" + ref + "\" in " + where + ".");
      }
      if (found.size() > 1) {
         throw new Stop("\"" + ref + "\" matches " + found.size() + " " + what + "s. Specify the " + (what.equals("route") ? "route number." : "whole name."));
      }
      return found.getFirst();
   }

   private Folder folder(String ref) {
      return named(this.library.foldersIn(this.knownZone()), f -> f.name, ref, "folder", this.zoneName());
   }

   private record At(Route route, int i) {
      Point point() {
         return this.route.get(this.i);
      }

      String label() {
         return this.route.label(this.i);
      }
   }

   /** "3", "#3.1" of a route, or "@dm1#3" of any. */
   private At waypoint(String ref, Route of) {
      Route r = of;
      String label = ref;
      if (ref.startsWith("@")) {
         r = this.route(ref);
         int hash = ref.indexOf('#');
         if (hash < 0) {
            throw new Stop(ref + " is a route ID. Specify a waypoint, such as " + ref + "#1.");
         }
         label = ref.substring(hash);
      } else if (r == null) {
         r = this.target();
      }
      String s = "#" + label.replaceFirst("^#", "");
      if (!s.matches("#\\d{1,6}(\\.\\d{1,6})?")) {
         throw new Stop("\"" + ref + "\" is not a waypoint number.");
      }
      if (r.size() == 0) {
         throw new Stop(r.name + " has no waypoints.");
      }
      for (int i = 0; i < r.size(); i++) {
         if (r.label(i).equals(s)) {
            return new At(r, i);
         }
      }
      throw new Stop("No waypoint " + s + ". The route has " + r.mains(false) + ".");
   }

   // ----- answering -----

   private static void say(String s) {
      Waypoints.tell(s, ChatFormatting.GRAY);
   }

   private static void say(Route r, String s) {
      Waypoints.tell(Component.literal(r.name).withStyle(ChatFormatting.GREEN).append(Component.literal(" · " + s).withStyle(ChatFormatting.GRAY)));
   }

   private void saved(Route r) {
      r.version++;
      this.library.edited(r);
      this.library.changed();
      this.library.refresh();
   }

   /** The chat closes after a command, so a menu opens just after that. */
   private void open(Screen s) {
      this.mc.schedule(() -> this.mc.gui.setScreen(s));
   }

   // ----- the commands -----

   private void run(Words w) {
      String c = w.low("");
      switch (c) {
         case "help" -> this.help(w.low(""));
         case "gui" -> this.gui(w.rest());
         case "settings" -> this.open(new SettingsScreen(null, null));
         case "editmode" -> this.editMode();
         case "edit" -> {
            if (w.peek().equalsIgnoreCase("mode")) {
               this.editMode();
            } else {
               Route r = w.isEmpty() ? this.target() : this.route(w.rest());
               this.open(new RouteScreen(new ListScreen(null), r));
            }
         }
         case "appearance" -> this.appearance(w);
         case "list" -> this.list();
         case "target" -> this.pin(w.rest());
         case "waypoints" -> this.waypoints(w.isEmpty() ? this.target() : this.route(w.rest()));
         case "route" -> this.route(w);
         case "folder" -> this.folders(w);
         case "show", "hide" -> this.show(w, c.equals("show"));
         case "clear" -> this.clear(w.take("confirm"));
         case "add" -> this.add(null, w);
         case "insert" -> this.insert(w);
         case "remove" -> {
            String ref = w.next("Specify a waypoint number, such as 3.");
            if (ref.startsWith("@") && ref.indexOf('#') < 0) {
               this.delete(this.route(ref), w.take("confirm"), "/wp remove " + ref + " confirm");
            } else {
               this.remove(this.waypoint(ref, null));
            }
         }
         case "move" -> this.move(w);
         case "waypoint" -> this.waypoint(w);
         case "skip" -> this.stepped(this.feature.skip(), "Skipped to ", "No shown route has a waypoint to skip.");
         case "unskip" -> this.stepped(this.feature.back(), "Back to ", "No route can move back a waypoint.");
         case "skipto" -> this.jump(this.waypoint(w.next("Specify a waypoint number, such as 3."), null));
         case "reset" -> this.reset(this.target());
         case "addtemp" -> this.temporary(w);
         case "coords" -> this.coords(w.rest());
         case "visible" -> this.visible(w);
         case "chattemp" -> this.fromChat(w);
         case "blacklist" -> this.blacklist(w);
         case "export" -> this.export(w);
         case "import" -> this.importCode(w);
         case "importfile" -> this.importFile(w.rest());
         case "importchat" -> {
            String id = w.next("That import button has expired.");
            String code = id.matches("\\d{1,8}") ? this.feature.chat.code(Integer.parseInt(id)) : null;
            if (code == null) {
               throw new Stop("That import button has expired.");
            }
            Importing.start(() -> Import.read(code), "chat", null, null);
         }
         default -> throw new Stop("Unknown command \"" + c + "\". See /wp help.");
      }
   }

   private void help(String section) {
      if (!section.isEmpty() && !section.equals("all") && !HELP.containsKey(section)) {
         throw new Stop("Unknown help section: '" + section + "'. Try " + String.join(", ", HELP.keySet()) + ".");
      }
      Waypoints.tell(Component.literal(section.isEmpty() || section.equals("all") ? "Waypoints help" : "Waypoints help: " + section)
         .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
      if (section.isEmpty()) {
         MutableComponent line = Component.literal("sections: ").withStyle(ChatFormatting.GRAY);
         List<String> names = new ArrayList<>(HELP.keySet());
         names.add("all");
         for (String s : names) {
            line.append(Component.literal("[" + s + "] ").withStyle(st -> st.withColor(ChatFormatting.AQUA).withClickEvent(new ClickEvent.RunCommand("/wp help " + s))));
         }
         Waypoints.tell(line);
      }
      HELP.forEach((name, rows) -> {
         if (section.equals("all") || section.equals(name) || section.isEmpty() && name.equals("basics")) {
            for (Help h : rows) {
               String start = "/wp " + h.use.replaceAll("[ ]*[<\\[].*", "");
               Waypoints.tell(Component.literal("/wp " + h.use).withStyle(s -> s.withColor(ChatFormatting.YELLOW).withClickEvent(new ClickEvent.SuggestCommand(start + " "))
                  .withHoverEvent(new HoverEvent.ShowText(Component.literal(h.what)))).append(Component.literal("  " + h.what).withStyle(ChatFormatting.GRAY)));
            }
         }
      });
   }

   private void gui(String ref) {
      if (ref.isEmpty() || ref.equalsIgnoreCase("dungeon")) {
         ListScreen s = new ListScreen(null);
         this.mc.schedule(() -> {
            this.mc.gui.setScreen(s);
            if (!ref.isEmpty()) {
               s.show(ZoneList.ROOMS);
            }
         });
         return;
      }
      if (ref.startsWith("@") && ref.indexOf('#') > 0) {
         At at = this.waypoint(ref, null);
         RouteScreen s = new RouteScreen(new ListScreen(null), at.route);
         s.select(at.i);
         this.open(s);
      } else {
         this.open(new RouteScreen(new ListScreen(null), this.route(ref)));
      }
   }

   private void editMode() {
      this.feature.editing.toggle(null);
   }

   private void appearance(Words w) {
      String what = w.low("");
      this.open(switch (what) {
         case "", "route" -> new SettingsScreen(null, Scope.route(w.isEmpty() ? this.target() : this.route(w.rest())));
         case "waypoint" -> {
            At at = this.waypoint(w.next("Specify a waypoint number, such as 3."), null);
            yield new SettingsScreen(null, Scope.point(at.route, at.point()));
         }
         case "zone" -> new SettingsScreen(null, Scope.zone(w.isEmpty() ? this.knownZone() : this.zone(w.rest())));
         case "everywhere" -> SettingsScreen.appearance(null);
         default -> throw new Stop("Use route, waypoint, zone or everywhere.");
      });
   }

   private String zone(String name) {
      if (name.equalsIgnoreCase("current")) {
         return this.knownZone();
      }
      String z = Zones.byName(name);
      if (!Zones.known(z) && !RoomRoutes.isRoom(z) && !Scope.WIDE.contains(z)) {
         z = Zones.fromShortName(name.strip().toLowerCase(Locale.ROOT));
      }
      if (!Zones.known(z) && !RoomRoutes.isRoom(z) && !Scope.WIDE.contains(z)) {
         throw new Stop("Unknown zone \"" + name + "\".");
      }
      return z;
   }

   private void list() {
      List<Route> all = this.listed();
      if (all.isEmpty()) {
         say("No routes in " + this.zoneName() + " yet.");
         return;
      }
      Route target = this.library.target() == null ? null : Editing.saved(this.library.target());
      say("Routes in " + this.zoneName());
      for (int i = 0; i < all.size(); i++) {
         Route r = all.get(i);
         boolean at = r == target;
         String id = this.library.reference(r);
         MutableComponent row = Component.literal(at ? " ▶ " : "   ").withStyle(ChatFormatting.GREEN).append(Component.literal(i + 1 + ". ").withStyle(ChatFormatting.DARK_GRAY))
            .append(Component.literal(r.name).withStyle(at ? ChatFormatting.GREEN : r.enabled ? ChatFormatting.WHITE : ChatFormatting.DARK_GRAY));
         if (id != null) {
            row.append(Component.literal("  " + id).withStyle(ChatFormatting.DARK_GRAY));
         }
         row.append(Component.literal("  " + Texts.count(r.size(), "waypoint")).withStyle(ChatFormatting.GRAY));
         if (!r.enabled) {
            row.append(Component.literal(" · hidden").withStyle(ChatFormatting.DARK_GRAY));
         }
         String ref = id == null ? r.id : id;
         row.withStyle(s -> s.withClickEvent(new ClickEvent.RunCommand("/wp target " + ref)).withHoverEvent(new HoverEvent.ShowText(Component.literal(
            at ? "Target route: commands and new waypoints use this route" : "Click to make this the target route"))));
         Waypoints.tell(row);
      }
   }

   private void pin(String ref) {
      if (ref.equalsIgnoreCase("auto")) {
         this.library.pin(null);
         say("The target route now follows the route you last edited.");
         return;
      }
      if (!ref.isEmpty()) {
         Route r = this.route(ref);
         if (!r.enabled) {
            throw new Stop("\"" + r.name + "\" is hidden.");
         }
         this.library.pin(r);
         say(r, "Pinned as the target route.");
         return;
      }
      Route r = this.target();
      say("Target route: " + r.name + (r == this.library.pinned() ? " (pinned)" : ""));
   }

   private Component line(Route r, int i) {
      Point p = r.get(i);
      int now = r.walk.index();
      ChatFormatting tone = !p.on() ? ChatFormatting.DARK_GRAY : i < now ? ChatFormatting.GRAY : i == now ? ChatFormatting.YELLOW : ChatFormatting.WHITE;
      String id = this.library.reference(r);
      String full = (id == null ? "" : id) + r.label(i);
      MutableComponent line = Component.literal("  " + full + "  ").withStyle(s -> s.withColor(ChatFormatting.DARK_GRAY)
         .withClickEvent(new ClickEvent.SuggestCommand("/wp waypoint " + full + " ")).withHoverEvent(new HoverEvent.ShowText(Component.literal("Edit " + full))));
      line.append(Component.literal(p.coords()).withStyle(tone));
      if (!p.name.isBlank()) {
         line.append(Component.literal("  " + p.name).withStyle(ChatFormatting.GRAY));
      }
      return i == now ? line.append(Component.literal("  current").withStyle(ChatFormatting.YELLOW)) : line;
   }

   private void waypoints(Route r) {
      say(r, Texts.count(r.size(), "waypoint"));
      for (int i = 0; i < Math.min(20, r.size()); i++) {
         Waypoints.tell(this.line(r, i));
      }
      if (r.size() > 20) {
         Waypoints.tell("  … " + (r.size() - 20) + " more", ChatFormatting.DARK_GRAY);
      }
   }

   private void route(Words w) {
      String word = w.peek();
      boolean command = List.of("new", "rename", "delete", "mode", "radius", "icon", "skipahead", "colormode", "color", "gradient", "zone", "move", "folder")
         .contains(word.toLowerCase(Locale.ROOT));
      Route r = null;
      String at = "/wp route ";
      if (!command) {
         String ref = w.next("That command needs more. See /wp help routes.");
         r = this.route(ref);
         at += (ref.indexOf(' ') < 0 ? ref : "\"" + ref + "\"") + " ";
      }
      String c = w.low("Specify what to do with the route. See /wp help routes.");
      if (c.equals("new")) {
         String name = Texts.clean(w.rest()).strip();
         if (name.isEmpty()) {
            throw new Stop("Specify a name.");
         }
         r = this.library.create(name, this.knownZone());
         this.library.pin(r);
         this.saved(r);
         say(r, "Created in " + this.zoneName() + ".");
         return;
      }
      r = r == null ? this.target() : r;
      String done = switch (c) {
         case "rename" -> {
            String name = Texts.clean(w.rest()).strip();
            if (name.isEmpty()) {
               throw new Stop("Specify a name.");
            }
            String old = r.name;
            r.name = name;
            yield "Renamed from \"" + old + "\".";
         }
         case "mode" -> {
            String mode = w.low("Use sequence or static.");
            if (!mode.equals("static") && !mode.equals("sequence")) {
               throw new Stop("Invalid mode \"" + mode + "\". Use sequence or static.");
            }
            r.all = mode.equals("static");
            yield "Mode: " + mode + ".";
         }
         case "radius" -> {
            r.radius(number(w.next("Specify the radius in blocks.")));
            r.radiusFrom = "CUSTOM";
            yield "Radius: " + Texts.number(r.radius()) + " blocks.";
         }
         case "icon" -> {
            String item = w.low("Specify an item, or none.");
            if (item.equals("none")) {
               r.icon = "";
               yield "Icon: the zone's.";
            }
            if (ItemIcons.item(item) == null) {
               throw new Stop("\"" + item + "\" is not a Minecraft item.");
            }
            String id = ItemIcons.id(ItemIcons.item(item));
            r.icon = id + (item.endsWith("*") || w.take("glint") ? "*" : "");
            yield "Icon: " + id + ".";
         }
         case "skipahead" -> {
            r.skipAhead = state(w, r.skipAhead);
            yield "Skip ahead: " + (r.skipAhead ? "on" : "off") + ".";
         }
         case "colormode" -> {
            String mode = w.low("Use static, auto or manual.");
            Route.Colors colors = Route.pick(Route.Colors.class, mode.toUpperCase(Locale.ROOT), null);
            if (colors == null) {
               throw new Stop("Invalid mode \"" + mode + "\". Use static, auto or manual.");
            }
            r.colors(colors);
            yield "Color: " + mode + ".";
         }
         case "color" -> {
            r.single = color(w.next("Specify a color, such as 58C878."));
            r.colors(Route.Colors.STATIC);
            yield "One color: " + ColorScreen.code(r.single) + ".";
         }
         case "gradient" -> {
            int start = color(w.next("Specify a start and an end color."));
            int end = color(w.next("Specify a start and an end color."));
            r.start = start;
            r.end = end;
            r.colors(Route.Colors.AUTO);
            yield "Gradient: " + ColorScreen.code(start) + " to " + ColorScreen.code(end) + ".";
         }
         case "zone" -> {
            String z = this.zone(w.isEmpty() ? "current" : w.rest());
            if (r.dungeon || r.temporary || RoomRoutes.isRoom(z) || Scope.WIDE.contains(z) && !z.equals("crystal_hollows")) {
               throw new Stop("\"" + r.name + "\" cannot move to " + Zones.name(z) + ".");
            }
            this.library.put(r, null, null);
            r.moveTo(z);
            yield "Moved to " + Zones.name(z) + ".";
         }
         case "move" -> {
            String way = w.low("Use up or down.");
            if (!way.equals("up") && !way.equals("down")) {
               throw new Stop("Use up or down.");
            }
            if (!this.library.step(r, way.equals("up") ? -1 : 1)) {
               throw new Stop("That route can't move further.");
            }
            yield "Now number " + (this.listed().indexOf(r) + 1) + ".";
         }
         case "folder" -> {
            String name = w.rest();
            if (name.equalsIgnoreCase("none")) {
               if (this.library.folder(r) == null) {
                  throw new Stop("That route is not in a folder.");
               }
               this.library.put(r, null, null);
               yield "Taken out of its folder.";
            }
            Folder f = this.folder(name);
            this.library.put(r, f, null);
            if (this.library.folder(r) != f) {
               throw new Stop("\"" + r.name + "\" cannot go in that folder.");
            }
            yield "Moved into folder \"" + f.name + "\".";
         }
         case "delete" -> {
            this.delete(r, w.take("confirm"), at + "delete confirm");
            yield null;
         }
         case "add" -> {
            this.add(r, w);
            yield null;
         }
         case "skip" -> {
            r.walk.skip(this.prefs.all.restartRouteWhenComplete);
            yield where(r, "Skipped to ");
         }
         case "unskip" -> {
            if (!r.walk.back()) {
               throw new Stop("No route can move back a waypoint.");
            }
            yield where(r, "Back to ");
         }
         case "reset" -> {
            this.reset(r);
            yield null;
         }
         default -> throw new Stop("Expected a route command. See /wp help routes.");
      };
      if (done != null) {
         w.end();
         this.saved(r);
         say(r, done);
      }
   }

   private static String where(Route r, String before) {
      return r.walk.finished() || r.walk.index() >= r.size() ? "Route complete." : before + r.label(r.walk.index()) + ".";
   }

   private void delete(Route r, boolean sure, String confirm) {
      if (r.temporary) {
         throw new Stop(r.name + " has no route ID. Delete it from /wp gui.");
      }
      if (!sure) {
         say("Delete " + r.name + " and its " + Texts.count(r.size(), "waypoint") + "? Run " + confirm + ".");
         return;
      }
      this.library.remove(r);
      this.library.refresh();
      say("Deleted route \"" + r.name + "\"");
   }

   private void folders(Words w) {
      String c = w.low("Use new, rename, color or delete.");
      String zone = this.knownZone();
      switch (c) {
         case "new" -> {
            String name = Texts.clean(w.rest()).strip();
            if (name.isEmpty() || RoomRoutes.isRoom(zone) || this.library.folderByName(zone, name) != null) {
               throw new Stop("Could not create folder \"" + name + "\".");
            }
            this.library.add(Folder.create(name, zone), List.of());
            say("Created folder \"" + name + "\" in " + this.zoneName() + ".");
         }
         case "rename" -> {
            Folder f = this.folder(w.next("Specify a folder name."));
            String name = Texts.clean(w.rest()).strip();
            if (name.isEmpty()) {
               throw new Stop("Specify a name.");
            }
            say("Renamed folder \"" + f.name + "\" to \"" + name + "\".");
            f.name = name;
            this.library.changed();
         }
         case "color" -> {
            Folder f = this.folder(w.next("Specify a folder name."));
            f.color = color(w.next("Specify a color, such as 58C878."));
            this.library.changed();
            say("Folder \"" + f.name + "\" color: " + ColorScreen.code(f.color) + ".");
         }
         case "delete" -> {
            Folder f = this.folder(w.next("Specify a folder name."));
            if (!w.take("confirm")) {
               say("Delete folder \"" + f.name + "\"? Its routes stay in the list. Run /wp folder delete \"" + f.name + "\" confirm.");
               return;
            }
            this.library.remove(f);
            say("Deleted folder \"" + f.name + "\". Its routes stay in the list.");
         }
         default -> throw new Stop("Use new, rename, color or delete.");
      }
   }

   private void show(Words w, boolean on) {
      if (w.peek().equalsIgnoreCase("all")) {
         List<Route> all = this.listed().stream().filter(r -> r.enabled != on).toList();
         all.forEach(r -> r.enabled = on);
         this.library.changed();
         this.library.refresh();
         say((on ? "Showed " : "Hid ") + Texts.count(all.size(), "route") + " in " + this.zoneName() + ".");
         return;
      }
      if (on && w.isEmpty()) {
         throw new Stop("Specify a route name or number.");
      }
      Route r = w.isEmpty() ? this.target() : this.route(w.rest());
      r.enabled = on;
      this.library.changed();
      this.library.refresh();
      say(r, on ? "Shown." : "Hidden.");
   }

   private void clear(boolean sure) {
      List<Route> all = this.library.in(this.knownZone());
      if (all.isEmpty()) {
         throw new Stop("Nothing to clear in " + this.zoneName());
      }
      String n = Texts.count(all.size(), "route");
      if (!sure) {
         say("Delete " + n + " in " + this.zoneName() + "? Run /wp clear confirm.");
         return;
      }
      all.forEach(this.library::remove);
      this.library.refresh();
      say("Deleted " + n + " in " + this.zoneName() + ".");
   }

   // ----- waypoints -----

   private void placeable(Route r) {
      if (!Editing.canPlace(this.library, r)) {
         throw new Stop("Enter this route's dungeon room to add or move waypoints.");
      }
   }

   private void add(Route given, Words w) {
      w.take("at");
      int[] at = this.place(w, false);
      if (at == null) {
         if (given != null && !given.dungeon && !Zones.same(given.zone(), this.zone())) {
            throw new Stop(given.name + " is in " + Zones.name(given.zone()) + ". Go there to add a waypoint where you stand, or use add at with coordinates.");
         }
         BlockPos here = this.here();
         at = new int[]{here.getX(), here.getY(), here.getZ()};
      }
      Route r = given == null ? this.library.targetOrNew(this.prefs.all.skipAheadMechanicEnabled) : given;
      r = Editing.saved(r);
      this.placeable(r);
      Waypoints.add(r, at[0], at[1], at[2], w.rest(), Editing.newFlags(this.mc, r, null), false);
      this.library.refresh();
   }

   private Point fresh(Route r, int[] at, String name) {
      Point p = new Point(at[0], at[1], at[2]);
      p.name = Texts.clean(name).strip();
      p.color = p.picked = this.prefs.all.defaultWaypointColor;
      p.flags = Editing.newFlags(this.mc, r, null);
      Editing.store(this.library, r, p);
      return p;
   }

   private int[] placeOrHere(Words w) {
      int[] at = this.place(w, false);
      BlockPos here = at == null ? this.here() : null;
      return at != null ? at : new int[]{here.getX(), here.getY(), here.getZ()};
   }

   private void insert(Words w) {
      At before = this.waypoint(w.next("Specify a waypoint number, such as 3."), null);
      Route r = before.route;
      this.placeable(r);
      w.take("at");
      int[] at = this.placeOrHere(w);
      Point p = this.fresh(r, at, w.rest());
      p.set(Point.SUB, before.point().sub());
      r.insert(before.i, p);
      this.saved(r);
      say(r, "Added " + r.label(r.indexOf(p)) + " at " + p.coords() + ".");
   }

   private void remove(At at) {
      String label = at.label();
      String coords = at.point().coords();
      at.route.remove(at.i);
      this.saved(at.route);
      say(at.route, "Removed " + label + " (" + coords + ").");
   }

   private void move(Words w) {
      String from = w.next("Specify two waypoint numbers, such as 4 2.");
      At a = this.waypoint(from, null);
      String to = w.next("Specify two waypoint numbers, such as 4 2.");
      At b = this.waypoint(to, a.route);
      if (a.route != b.route) {
         throw new Stop("Both waypoints must be in the same route. Use IDs from that route or a local destination number.");
      }
      Point p = a.point();
      String label = a.label();
      int target = b.i > a.i && !p.sub() ? a.route.blockEnd(a.route.main(b.i)) - 1 : b.i;
      a.route.move(a.i, target);
      if (a.route.indexOf(p) == a.i) {
         throw new Stop(label + " was not moved. Subwaypoints can only move within their own waypoint.");
      }
      this.saved(a.route);
      say(a.route, "Moved " + label + " to " + a.route.label(a.route.indexOf(p)) + ".");
   }

   private void jump(At at) {
      at.route.walk.jump(at.i);
      this.library.changed();
      this.library.refresh();
      say(at.route, "Current waypoint: " + at.label() + ".");
   }

   private void reset(Route r) {
      r.walk.restart();
      this.library.changed();
      this.library.refresh();
      say(r, "Progress reset.");
   }

   private void stepped(boolean any, String before, String none) {
      if (!any) {
         throw new Stop(none);
      }
      for (Route r : this.library.active()) {
         if (r.size() > 0 && !r.all) {
            say(r, where(r, before));
         }
      }
   }

   private void waypoint(Words w) {
      At at = this.waypoint(w.next("Specify a waypoint number, such as 3."), null);
      Route r = at.route;
      Point p = at.point();
      String label = at.label();
      String c = w.low("");
      String done = switch (c) {
         case "" -> {
            Waypoints.tell(Component.literal(r.name).withStyle(ChatFormatting.GREEN).append(Component.literal(" ›").withStyle(ChatFormatting.DARK_GRAY)).append(this.line(r, at.i)));
            yield null;
         }
         case "rename" -> {
            p.name = Texts.clean(w.rest());
            yield p.name.isBlank() ? "Cleared the name of " + label + "." : "Renamed " + label + " to \"" + p.name + "\".";
         }
         case "here", "at" -> {
            this.placeable(r);
            int[] to;
            if (c.equals("at")) {
               to = this.place(w, true);
            } else {
               BlockPos here = this.here();
               to = new int[]{here.getX(), here.getY(), here.getZ()};
            }
            p.block(to[0], to[1], to[2]);
            Editing.store(this.library, r, p);
            r.changed();
            yield label + " moved to " + to[0] + " " + to[1] + " " + to[2] + ".";
         }
         case "up", "down" -> {
            if (r.step(at.i, c.equals("up") ? -1 : 1) == at.i) {
               throw new Stop(label + " cannot move further that way.");
            }
            yield "Moved " + label + " to " + r.label(r.indexOf(p)) + ".";
         }
         case "color" -> {
            String hex = w.next("Specify a color, such as 58C878, or reset.");
            if (hex.equalsIgnoreCase("reset")) {
               r.unpick(p);
               yield label + " follows the route color again.";
            }
            r.pick(p, color(hex));
            yield label + " color: " + ColorScreen.code(p.color) + ".";
         }
         case "radius" -> {
            double radius = number(w.next("Specify the radius in blocks."));
            if (radius < 0 || radius != 0 && Point.cleanRadius(radius) != radius) {
               throw new Stop("A waypoint radius is 0 for the route's radius, or a number of blocks up to 100.");
            }
            p.radius = radius;
            yield radius == 0 ? label + " uses the route radius again." : label + " radius: " + Texts.number(radius) + " blocks.";
         }
         case "current" -> {
            this.jump(at);
            yield null;
         }
         case "enable", "disable" -> {
            if (p.on() != c.equals("enable")) {
               r.toggle(at.i);
            }
            yield label + " " + c + "d.";
         }
         case "sub" -> {
            if (at.i == 0) {
               throw new Stop("The first waypoint can't be a subwaypoint.");
            }
            p.set(Point.SUB, !p.sub());
            if (p.sub()) {
               r.skipAhead = false;
            } else {
               p.set(Point.SUB_LOOK, false);
            }
            r.changed();
            yield "Waypoint " + r.label(at.i) + " is now a " + (p.sub() ? "subwaypoint" : "main waypoint");
         }
         case "addsub" -> {
            this.placeable(r);
            Point s = this.fresh(r, this.placeOrHere(w), w.rest());
            s.set(Point.SUB, true);
            r.skipAhead = false;
            r.insert(r.blockEnd(r.main(at.i)), s);
            yield "Added " + r.label(r.indexOf(s)) + " at " + s.coords() + ".";
         }
         case "flag" -> {
            String name = w.low("Specify a flag. Press Tab to list flags.");
            Integer flag = FLAGS.get(name);
            if (flag == null) {
               throw new Stop("Unknown flag \"" + name + "\". Press Tab to list flags.");
            }
            if ((flag & Point.ACTIONS) != 0 && !r.dungeon && !Zones.isFloor(r.zone())) {
               throw new Stop(name + " only applies to dungeon room routes.");
            }
            if ((flag & Point.SUB_LOOK) != 0 && !p.sub()) {
               throw new Stop(name + " only applies to subwaypoints, not " + label + ".");
            }
            boolean on = state(w, p.has(flag));
            if (on && (flag & Point.ACTIONS) != 0) {
               p.set(Point.ACTIONS, false);
            }
            p.set(flag, on);
            r.changed();
            yield label + ": " + name + (on ? " on." : " off.");
         }
         case "type" -> {
            String name = w.low("Specify a type. Press Tab to list types.");
            Integer flag = TYPES.get(name);
            if (flag == null && !name.equals("none")) {
               throw new Stop("Unknown type \"" + name + "\". Press Tab to list types.");
            }
            if (!r.dungeon) {
               throw new Stop("Types only apply to dungeon room routes.");
            }
            for (Kinds k : Kinds.values()) {
               p.set(k.flag, false);
            }
            if (flag != null) {
               p.set(flag, true);
            }
            r.changed();
            yield flag == null ? label + " has no type now." : label + " type: " + name + ".";
         }
         case "appearance" -> {
            this.open(new SettingsScreen(null, Scope.point(r, p)));
            yield null;
         }
         case "remove" -> {
            this.remove(at);
            yield null;
         }
         default -> throw new Stop("Unknown waypoint command \"" + c + "\". See /wp help waypoints.");
      };
      if (done != null) {
         w.end();
         this.saved(r);
         say(r, done);
      }
   }

   // ----- chat -----

   private void temporary(Words w) {
      w.take("at");
      int[] at = this.placeOrHere(w);
      this.feature.addTemporary(at[0], at[1], at[2], w.rest(), "");
      say("Added temporary waypoint, " + at[0] + ", " + at[1] + ", " + at[2]);
   }

   private void coords(String label) {
      if (this.mc.player == null) {
         throw new Stop("Not in a world.");
      }
      BlockPos p = this.mc.player.blockPosition();
      String text = "x: " + p.getX() + ", y: " + p.getY() + ", z: " + p.getZ();
      String clean = label.replaceAll("§.", "").replace("§", "").strip();
      text = clean.isEmpty() ? text : text + " " + clean;
      this.mc.player.connection.sendChat(text.substring(0, Math.min(256, text.length())));
   }

   private void fromChat(Words w) {
      int[] at = this.place(w, true);
      String sender = w.next("");
      String label = "";
      try {
         label = new String(HexFormat.of().parseHex(w.next("")), StandardCharsets.UTF_8);
      } catch (IllegalArgumentException e) {
         // typed by hand
      }
      Route temp = this.library.temporary(false);
      if (temp != null) {
         for (Point p : temp.points()) {
            if (p.at(at[0], at[1], at[2])) {
               this.library.focus(temp, p);
               say("Focused temporary waypoint at " + at[0] + ", " + at[1] + ", " + at[2]);
               return;
            }
         }
      }
      this.feature.addTemporary(at[0], at[1], at[2], label, sender.equals("-") ? "" : sender);
      Look l = this.prefs.all;
      String gone = switch (l.tempMode()) {
         case TIME -> "expires after " + l.tempDefaultDurationSec + " sec";
         case REACHED -> "expires when reached";
         default -> "expires on disconnect";
      };
      say("Added temp waypoint to \"" + Zones.name(this.zone()) + "\" at " + at[0] + ", " + at[1] + ", " + at[2] + " (" + gone + ")");
   }

   private void blacklist(Words w) {
      List<String> names = this.prefs.all.chatCoordSenderBlacklist;
      String c = w.low("");
      if (c.isEmpty()) {
         say(names.isEmpty() ? "No chat waypoint senders are blacklisted." : "Chat waypoint blacklist: " + String.join(", ", names));
         return;
      }
      String name = w.next("Specify a name.");
      boolean there = names.stream().anyMatch(name::equalsIgnoreCase);
      if (c.equals("add")) {
         int gone = this.library.removeTemporary(p -> name.equalsIgnoreCase(p.sender));
         if (there) {
            throw new Stop(name + " is already blacklisted.");
         }
         names.add(name);
         say(gone > 0 ? "Blocked " + name + " and removed " + Texts.count(gone, "temporary waypoint") + "." : "Blacklisted " + name + " for chat waypoints");
      } else if (c.equals("remove")) {
         if (!there) {
            throw new Stop(name + " is not blacklisted.");
         }
         names.removeIf(name::equalsIgnoreCase);
         say("Removed " + name + " from the chat waypoint blacklist");
      } else {
         throw new Stop("Use add or remove.");
      }
      this.prefs.save();
   }

   private void visible(Words w) {
      String c = w.low("Use previous, current or next.");
      Look l = this.prefs.all;
      if (c.equals("current")) {
         l.showCurrentSequenceWaypoint = state(w, l.showCurrentSequenceWaypoint);
         say("Current waypoint: " + (l.showCurrentSequenceWaypoint ? "on" : "off"));
      } else if (c.equals("previous") || c.equals("next")) {
         String n = w.low("Specify a number from 0 to 32, or all.");
         int count = n.equals("all") ? 33 : (int)number(n);
         if (count < 0 || count > 33) {
            throw new Stop("Specify a number from 0 to 32, or all.");
         }
         if (c.equals("next")) {
            l.sequenceNextWaypointCount = count;
         } else {
            l.sequencePreviousWaypointCount = count;
         }
         say(this.feature.shownText(c.equals("next")));
      } else {
         throw new Stop("Use previous, current or next.");
      }
      this.prefs.save();
      this.library.refresh();
   }

   // ----- sharing -----

   private void export(Words w) {
      Share.With with = Share.With.of(this.prefs.all);
      List<Route> routes;
      String what;
      if (w.take("routes")) {
         routes = this.library.all().stream().filter(r -> !r.dungeon && r.size() > 0).toList();
         what = Texts.count(routes.size(), "route");
      } else if (w.take("dungeon")) {
         routes = this.library.all().stream().filter(r -> r.dungeon && r.size() > 0).toList();
         what = Texts.count(routes.size(), "room");
      } else if (w.peek().startsWith("@")) {
         routes = this.byIds(w);
         what = routes.size() == 1 ? "\"" + routes.getFirst().name + "\"" : Texts.count(routes.size(), "route");
      } else {
         Route r = this.target();
         routes = List.of(r);
         what = "\"" + r.name + "\"";
         String c = w.low("");
         with = switch (c) {
            case "" -> with;
            case "bare" -> new Share.With(false, false, false, false, false, false);
            case "names" -> new Share.With(true, with.colors(), with.radii(), with.flags(), with.meta(), with.island());
            case "nonames" -> new Share.With(false, with.colors(), with.radii(), with.flags(), with.meta(), with.island());
            default -> throw new Stop("Use routes, dungeon, bare, names, nonames or route IDs.");
         };
      }
      if (routes.isEmpty()) {
         throw new Stop("No saved routes are available to export.");
      }
      String code;
      try {
         code = Export.write(routes, Export.Target.OWN, with, this.prefs, this.library);
      } catch (IllegalArgumentException e) {
         throw new Stop("Export failed: " + e.getMessage());
      }
      this.mc.keyboardHandler.setClipboard(code);
      Waypoints.tell("Exported " + what + " (" + code.length() + " characters). Copied to clipboard.", ChatFormatting.GREEN);
   }

   /** Whole routes, or only the waypoints named, in the order they were typed. */
   private List<Route> byIds(Words w) {
      Map<Route, Route> out = new LinkedHashMap<>();
      while (!w.isEmpty()) {
         String id = w.next("");
         if (id.indexOf('#') < 0) {
            Route r = this.route(id);
            out.put(r, r);
            continue;
         }
         At at = this.waypoint(id, null);
         Route part = out.computeIfAbsent(at.route, r -> {
            Route c = r.copy();
            c.replaceAll(List.of());
            return c;
         });
         if (part != at.route) {
            Point p = at.point().copy();
            p.set(Point.SUB, p.sub() && part.size() > 0);
            part.add(p);
         }
      }
      return new ArrayList<>(out.values());
   }

   private void importCode(Words w) {
      boolean relative = w.take("relative");
      String given = w.rest();
      String text = given.isEmpty() ? this.mc.keyboardHandler.getClipboard() : given;
      if (text == null || text.isBlank()) {
         throw new Stop("No route code on the clipboard.");
      }
      BlockPos at = relative ? this.here() : null;
      Importing.start(() -> relative ? Import.readRelative(text, at.getX(), at.getY(), at.getZ()) : Import.read(text), given.isEmpty() ? "the clipboard" : "the command", null, null);
   }

   private void importFile(String name) {
      if (name.isBlank()) {
         throw new Stop("Usage: /wp importfile <path>");
      }
      Path file = null;
      try {
         Path typed = Path.of(name.startsWith("~") ? System.getProperty("user.home") + name.substring(1) : name);
         FabricLoader loader = FabricLoader.getInstance();
         for (Path base : List.of(loader.getGameDir(), loader.getConfigDir().resolve("waypointer"), loader.getConfigDir())) {
            Path p = base.resolve(typed);
            if (file == null && Files.isRegularFile(p) && Files.isReadable(p)) {
               file = p;
            }
         }
      } catch (InvalidPathException e) {
         throw new Stop("Invalid file path: " + name);
      }
      if (file == null) {
         throw new Stop("No readable file at " + name);
      }
      Path found = file;
      Importing.start(() -> {
         try {
            long size = Files.size(found);
            if (size > FILE_MAX) {
               throw new IllegalArgumentException("File is too large (" + size + " bytes, max " + FILE_MAX + ").");
            }
            return Import.read(Files.readString(found));
         } catch (IOException e) {
            throw new IllegalArgumentException("Could not read " + found.getFileName() + ": " + e.getMessage());
         }
      }, found.getFileName().toString(), null, null);
   }

   // ----- tab -----

   private CompletableFuture<Suggestions> suggest(SuggestionsBuilder b) {
      String text = b.getRemaining();
      int cut = text.lastIndexOf(' ') + 1;
      String word = text.substring(cut).toLowerCase(Locale.ROOT);
      SuggestionsBuilder out = b.createOffset(b.getStart() + cut);
      try {
         for (String s : this.options(text.substring(0, cut).strip().split("\\s+"))) {
            if (s.toLowerCase(Locale.ROOT).startsWith(word) || s.startsWith("minecraft:") && s.startsWith(word, 10)) {
               out.suggest(s);
            }
         }
      } catch (Stop e) {
         // A route that isn't there has nothing to suggest.
      }
      return out.buildFuture();
   }

   private List<String> routes(String... more) {
      List<String> out = new ArrayList<>(List.of(more));
      List<Route> all = this.listed();
      for (int i = 0; i < all.size(); i++) {
         String id = this.library.reference(all.get(i));
         out.add(id == null ? String.valueOf(i + 1) : id);
      }
      return out;
   }

   private List<String> labels() {
      Route r = this.library.target();
      List<String> out = new ArrayList<>();
      for (int i = 0; r != null && i < Math.min(r.size(), 200); i++) {
         out.add(r.label(i).substring(1));
      }
      return out;
   }

   private List<String> folderNames(String... more) {
      List<String> out = new ArrayList<>(List.of(more));
      this.library.foldersIn(this.zone()).forEach(f -> out.add(f.name.indexOf(' ') < 0 ? f.name : "\"" + f.name + "\""));
      return out;
   }

   private static List<String> zones(String... more) {
      List<String> out = new ArrayList<>(List.of(more));
      out.addAll(Zones.all());
      return out;
   }

   private static List<String> items() {
      List<String> out = new ArrayList<>(List.of("none"));
      BuiltInRegistries.ITEM.keySet().forEach(k -> out.add(k.toString()));
      return out;
   }

   private List<String> options(String[] w) {
      int n = w[0].isEmpty() ? 0 : w.length;
      if (n == 0) {
         TreeSet<String> all = new TreeSet<>();
         HELP.values().forEach(l -> l.forEach(h -> all.add(h.use.split(" ")[0])));
         return List.copyOf(all);
      }
      String c = w[0].toLowerCase(Locale.ROOT);
      String second = n > 1 ? w[1].toLowerCase(Locale.ROOT) : "";
      return switch (c) {
         case "help" -> n > 1 ? List.of() : java.util.stream.Stream.concat(HELP.keySet().stream(), java.util.stream.Stream.of("all")).toList();
         case "gui" -> n > 1 ? List.of() : this.routes("dungeon");
         case "target" -> n > 1 ? List.of() : this.routes("auto");
         case "edit", "waypoints" -> n > 1 ? List.of() : this.routes();
         case "show", "hide" -> n > 1 ? List.of() : this.routes("all");
         case "clear" -> n > 1 ? List.of() : List.of("confirm");
         case "skipto", "insert", "remove" -> n > 1 ? List.of() : this.labels();
         case "move" -> n > 2 ? List.of() : this.labels();
         case "appearance" -> n == 1 ? List.of("route", "waypoint", "zone", "everywhere") : n > 2 ? List.of()
            : second.equals("route") ? this.routes() : second.equals("waypoint") ? this.labels() : second.equals("zone") ? zones(Scope.WIDE.toArray(String[]::new)) : List.of();
         case "addtemp" -> n > 1 ? List.of() : List.of("at");
         case "visible" -> n == 1 ? List.of("previous", "current", "next") : n > 2 ? List.of() : second.equals("current") ? List.of("on", "off") : List.of("all", "0", "1", "2", "3");
         case "blacklist" -> n == 1 ? List.of("add", "remove") : n > 2 ? List.of() : second.equals("remove") ? this.prefs.all.chatCoordSenderBlacklist
            : this.mc.getConnection() == null ? List.of() : this.mc.getConnection().getOnlinePlayers().stream().map(p -> p.getProfile().name()).toList();
         case "export" -> n == 1 ? this.routes("routes", "dungeon", "bare", "names", "nonames") : second.startsWith("@") ? this.routes() : List.of();
         case "import" -> n > 1 ? List.of() : List.of("relative");
         case "folder" -> n == 1 ? List.of("new", "rename", "color", "delete") : n == 2 && !second.equals("new") ? this.folderNames()
            : n == 3 && second.equals("delete") ? List.of("confirm") : List.of();
         case "route" -> this.routeOptions(w, n);
         case "waypoint" -> n == 1 ? this.labels() : n == 2 ? List.of("rename", "here", "at", "up", "down", "color", "radius", "current", "enable", "disable", "sub", "addsub",
            "flag", "type", "appearance", "remove") : switch (w[2].toLowerCase(Locale.ROOT)) {
               case "color" -> n == 3 ? List.of("reset") : List.of();
               case "flag" -> n == 3 ? List.copyOf(FLAGS.keySet()) : n == 4 ? SWITCH : List.of();
               case "type" -> n == 3 ? java.util.stream.Stream.concat(TYPES.keySet().stream(), java.util.stream.Stream.of("none")).toList() : List.of();
               default -> List.of();
            };
         default -> List.of();
      };
   }

   private List<String> routeOptions(String[] w, int n) {
      List<String> all = List.of("rename", "delete", "mode", "radius", "icon", "skipahead", "colormode", "color", "gradient", "zone", "move", "folder");
      if (n == 1) {
         List<String> out = this.routes("new");
         out.addAll(all);
         return out;
      }
      int at = 1;
      if (!all.contains(w[1].toLowerCase(Locale.ROOT)) && !w[1].equalsIgnoreCase("new")) {
         if (n == 2) {
            List<String> out = new ArrayList<>(all);
            out.addAll(List.of("add", "skip", "unskip", "reset"));
            return out;
         }
         at = 2;
      }
      boolean first = n == at + 1;
      return switch (w[at].toLowerCase(Locale.ROOT)) {
         case "delete" -> first ? List.of("confirm") : List.of();
         case "mode" -> first ? List.of("sequence", "static") : List.of();
         case "icon" -> first ? items() : n == at + 2 ? List.of("glint") : List.of();
         case "skipahead" -> first ? SWITCH : List.of();
         case "colormode" -> first ? List.of("static", "auto", "manual") : List.of();
         case "zone" -> first ? zones("current") : List.of();
         case "move" -> first ? List.of("up", "down") : List.of();
         case "folder" -> first ? this.folderNames("none") : List.of();
         default -> List.of();
      };
   }
}

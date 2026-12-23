package com.fluffyaddons.features.waypoints;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

/** Puts imported routes into the library and tells you about it. */
final class Importing {
   private Importing() {
   }

   /** What was added. */
   record Done(List<Route> routes, List<Folder> folders, String from, String zone, int moved) {
   }

   /** Reads what is on the clipboard. */
   static void clipboard(String zone, Consumer<Done> then) {
      String text = Minecraft.getInstance().keyboardHandler.getClipboard();
      if (text == null || text.isBlank()) {
         failed("The clipboard is empty.");
         return;
      }
      start(() -> Import.read(text), "the clipboard", zone, then);
   }

   /**
    * Reading a big code takes a moment, so it isn't done on the game's thread.
    *
    * @param zone where routes without an island go, or null for where you are
    */
   static void start(Supplier<Share.Read> read, String origin, String zone, Consumer<Done> then) {
      Minecraft mc = Minecraft.getInstance();
      CompletableFuture.supplyAsync(read).whenComplete((result, error) -> mc.execute(() -> {
         if (error != null) {
            Throwable why = error.getCause() == null ? error : error.getCause();
            if (!(why instanceof IllegalArgumentException) && !(why instanceof IllegalStateException)) {
               Prefs.LOG.warn("[Fluffy-Addons] Import failed", why);
            }
            failed(why.getMessage() == null || why.getMessage().isBlank() ? "That is not a route." : why.getMessage());
            return;
         }
         if (result.routes().isEmpty()) {
            failed("No waypoints found.");
            return;
         }
         Done done = install(result, zone);
         tell(done, origin);
         if (then != null) {
            then.accept(done);
         }
      }));
   }

   private static void failed(String why) {
      toast("Import failed", why);
      Waypoints.tell("Import failed: " + why, ChatFormatting.RED);
   }

   static void toast(String title, String body) {
      SystemToast.addOrUpdate(Minecraft.getInstance().gui.toastManager(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION, Component.literal(title), Component.literal(body));
   }

   private static Done install(Share.Read read, String zone) {
      Library library = Waypoints.INSTANCE.library;
      Look look = Waypoints.INSTANCE.prefs.all;
      String here = zone != null ? zone : library.island();
      int moved = 0;
      Set<String> rooms = new HashSet<>();
      for (Route r : read.routes()) {
         if (r.dungeon) {
            rooms.add(r.zone());
         } else if (!Zones.UNKNOWN.equals(here) && Zones.moveImported(r.zone(), here)) {
            r.moveTo(here);
            moved++;
         }
         if (read.folders().isEmpty()) {
            if (look.importedRouteColorMode == Route.Colors.STATIC) {
               r.single = look.importedRouteDefaultColor;
            }
            r.colors(look.importedRouteColorMode);
         }
      }
      // One route per dungeon room shows at a time: the new one.
      for (Route r : library.all()) {
         if (r.dungeon && rooms.contains(r.zone())) {
            r.enabled = false;
         }
      }
      read.routes().forEach(library::add);
      List<Folder> folders = new ArrayList<>();
      for (Folder f : read.folders()) {
         List<Route> inside = read.routes().stream().filter(r -> read.filed().get(r) == f).toList();
         String home = inside.isEmpty() ? f.zone : inside.getFirst().zone();
         Folder to = home.equals(f.zone) ? f : new Folder(f.id, f.name, home, f.collapsed, f.color);
         library.add(to, inside);
         folders.add(to);
      }
      library.changed();
      library.refresh();
      return new Done(read.routes(), folders, read.from(), here, moved);
   }

   private static void tell(Done d, String origin) {
      int n = d.routes.size();
      MutableComponent line = Component.literal("Imported " + n + (n == 1 ? " route" : " routes") + " from " + origin + " (format: " + d.from + ")").withStyle(ChatFormatting.GREEN);
      if (d.moved > 0) {
         line.append(Component.literal(" · " + d.moved + (d.moved == 1 ? " route" : " routes") + " assigned to " + Zones.name(d.zone)).withStyle(ChatFormatting.GRAY));
      }
      Route first = d.routes.getFirst();
      line.append(Component.literal(" · ").withStyle(ChatFormatting.GRAY)).append(Component.literal("[Open]").withStyle(s -> s.withColor(ChatFormatting.AQUA).withUnderlined(true)
         .withClickEvent(new ClickEvent.RunCommand("/wp gui " + first.id)).withHoverEvent(new HoverEvent.ShowText(Component.literal("Open in the menu")))));
      Waypoints.tell(line);
      toast("Import OK (" + origin.replace("the ", "") + ")", n == 1 ? "\"" + first.name + "\" -> " + Texts.count(first.size(), "waypoint") : n + " routes added");
   }
}

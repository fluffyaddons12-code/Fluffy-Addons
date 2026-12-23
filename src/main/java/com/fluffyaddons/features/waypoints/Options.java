package com.fluffyaddons.features.waypoints;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/** The settings menu: what each setting is called, its range or choices, and when it does something. */
final class Options {
   enum Kind {
      SWITCH, NUMBER, WHOLE, COLOR, CHOICE, CAPTION
   }

   /**
    * @param own whether a zone, route or waypoint can have its own value
    * @param values what the choices are saved as
    */
   record Option(String key, String label, Kind kind, double min, double max, String[] choices, Object[] values, boolean own,
                 Predicate<Look> when, String hint, String under) {
      /** The switch this one is folded under, or null. */
      Option parent() {
         return this.under.isEmpty() ? null : get(this.under);
      }

      /** Whether what is folded under this one shows. */
      boolean unfolds(Look l) {
         return switch (l.get(this.key)) {
            case Boolean b -> b;
            case Look.Beam b -> b != Look.Beam.OFF;
            case Object o -> o == Route.Colors.STATIC;
         };
      }

      boolean heads() {
         return HEADS.contains(this.key);
      }
   }

   static final class Page {
      final String name;
      final String icon;
      final List<Option> options = new ArrayList<>();
      private boolean own;
      private String under = "";
      private Predicate<Look> when = l -> true;

      Page(String name, String icon) {
         this.name = name;
         this.icon = icon;
         PAGES.add(this);
      }

      private Page own(boolean own) {
         this.own = own;
         return this;
      }

      /** The settings after this are folded under the last one. */
      private Page fold() {
         this.under = this.options.getLast().key;
         HEADS.add(this.under);
         return this;
      }

      private Page end() {
         this.under = "";
         return this;
      }

      /** The settings from here on only do something then. */
      private Page when(Predicate<Look> when) {
         this.when = when;
         return this;
      }

      private Page add(String key, String label, Kind kind, double min, double max, String[] choices, Object[] values, String hint) {
         Option o = new Option(key, label, kind, min, max, choices, values, this.own, this.when, hint, this.under);
         this.options.add(o);
         if (kind != Kind.CAPTION) {
            BY_KEY.put(key, o);
         }
         return this;
      }

      private Page caption(String label) {
         this.when = l -> true;
         this.under = "";
         return this.add("", label, Kind.CAPTION, 0, 0, null, null, "");
      }

      private Page toggle(String key, String label) {
         return this.add(key, label, Kind.SWITCH, 0, 1, null, null, "");
      }

      private Page hinted(String key, String label, String hint) {
         return this.add(key, label, Kind.SWITCH, 0, 1, null, null, hint);
      }

      private Page color(String key, String label) {
         return this.add(key, label, Kind.COLOR, 0, 0xFFFFFF, null, null, "");
      }

      private Page number(String key, String label, double min, double max) {
         return this.add(key, label, Kind.NUMBER, min, max, null, null, "");
      }

      private Page whole(String key, String label, double min, double max, String hint) {
         return this.add(key, label, Kind.WHOLE, min, max, null, null, hint);
      }

      private Page choice(String key, String label, String[] choices, Object... values) {
         return this.add(key, label, Kind.CHOICE, 0, Integer.MAX_VALUE, choices, values, "");
      }
   }

   static final List<Page> PAGES = new ArrayList<>();
   private static final Map<String, Option> BY_KEY = new HashMap<>();
   private static final Set<String> HEADS = new HashSet<>();
   private static final double FAR = 100000;

   static {
      Predicate<Look> outline = l -> l.boxStyle.lines();
      Predicate<Look> label = Look::anyLabel;
      Predicate<Look> roles = l -> l.colorSequenceWaypointsByRole;

      new Page("Waypoints", "pin")
         .toggle("placeNewWaypointsBelowPlayer", "Add new waypoints below player")
         .number("editModePlacementReach", "Edit mode placement reach (blocks)", 1, 64)
         .own(true).number("maxStaticWaypointRenderDistance", "Static waypoint render distance (blocks, 0 = unlimited)", 0, Double.MAX_VALUE).own(false)
         .caption("Temporary waypoints")
         .choice("tempDefaultMode", "Temp waypoint expiry", new String[]{"Timed", "Until reached", "Until leaving"}, 1, 2, 3)
         .when(l -> l.tempDefaultMode == 1).whole("tempDefaultDurationSec", "Temp duration (sec)", 1, 86400, "").when(l -> true)
         .toggle("focusTempWaypoints", "Focus mode for temporary waypoints");

      new Page("Appearance", "look").own(true)
         .caption("Waypoint")
         .own(false).toggle("renderAntialiasing", "Antialiasing").own(true)
         .choice("boxStyle", "Box style", new String[]{"Outlined", "Filled", "Filled + Outline"}, Look.Box.OUTLINED, Look.Box.FILLED, Look.Box.FILLED_OUTLINED)
         .number("waypointMarkerScale", "Waypoint size (0.25-3)", 0.25, 3)
         .color("defaultWaypointColor", "Default waypoint color")
         .when(l -> l.boxStyle.fill()).number("beaconOpacity", "Waypoint fill opacity (0-1)", 0, 1)
         .when(outline).toggle("matchWaypointOutlineToWaypointColor", "Outline inherits waypoint color")
         .when(l -> l.boxStyle.lines() && !l.matchWaypointOutlineToWaypointColor).color("waypointOutlineColor", "Outline color")
         .when(outline).number("waypointOutlineOpacity", "Outline opacity (0-1)", 0, 1)
         .number("waypointOutlineThickness", "Outline thickness (px)", 1, 12)
         .when(l -> true).toggle("lineOfSightOnly", "Line of sight only")
         .caption("Previous & next")
         .whole("waypointSkipFadeMs", "Waypoint fade time (ms)", 0, 5000, "0 turns fading off.")
         .own(false)
         .whole("sequencePreviousWaypointCount", "Previous waypoints", 0, 33, "0-32, or All.")
         .toggle("showCurrentSequenceWaypoint", "Current waypoint")
         .whole("sequenceNextWaypointCount", "Next waypoints", 0, 33, "0-32, or All.")
         .own(true)
         .toggle("dimSequenceContextWaypoints", "Dim prev/next waypoints")
         .when(l -> l.dimSequenceContextWaypoints).number("sequencePreviousOpacity", "Previous waypoint opacity", 0, 1)
         .number("sequenceContextOpacity", "Next waypoint opacity", 0, 1)
         .when(l -> true).toggle("colorSequenceWaypointsByRole", "Color waypoints by sequence role")
         .when(roles).color("sequencePreviousWaypointColor", "Previous waypoint color")
         .color("sequenceCurrentWaypointColor", "Current waypoint color")
         .color("sequenceNextWaypointColor", "Next waypoint color")
         .caption("Labels")
         .toggle("showLabels", "Show labels")
         .when(label).number("labelMaxDistance", "Label draw distance (blocks, 0 = unlimited)", 0, FAR)
         .when(l -> l.showLabels).toggle("showWaypointNames", "Show waypoint names")
         .when(l -> l.showLabels && l.showWaypointNames).toggle("numberUnnamedWaypoints", "Number unnamed waypoints")
         .when(l -> l.showLabels).toggle("showWaypointDistances", "Show waypoint distances")
         .toggle("showRouteProgress", "Show route progress")
         .when(l -> l.showLabels && l.showWaypointNames).toggle("matchWaypointTextToWaypointColor", "Waypoint text inherits color")
         .when(label).color("labelTextColor", "Label color")
         .toggle("labelColorForAllText", "Label color for all text")
         .own(false).toggle("inWorldLabels", "In-world labels").own(true)
         .toggle("showLabelBackdrop", "Show label backdrop")
         .toggle("showLabelTextShadow", "Show text shadows")
         .toggle("scaleWaypointTextWithDistance", "Scale text with distance")
         .own(false).toggle("labelFollowCameraEffects", "Follow camera effects").own(true)
         .number("labelOpacity", "Label opacity", 0, 1)
         .number("labelScale", "Label scale (0.25-4)", 0.25, 4)
         .number("labelHeightOffset", "Label height offset (blocks)", -FAR, FAR)
         .own(false).whole("maxWaypointLabels", "Max waypoint labels (0 = unlimited)", 0, Integer.MAX_VALUE, "").own(true)
         .toggle("hideWaypointLabelsNearPlayer", "Hide labels when near").fold()
         .when(l -> l.anyLabel() && l.hideWaypointLabelsNearPlayer).number("hideWaypointLabelsNearRadius", "Label near radius (blocks)", 0.5, 100)
         .caption("Tracers")
         .toggle("showTracer", "Show tracers").fold()
         .when(l -> l.showTracer).number("tracerOpacity", "Tracer opacity (0-1)", 0, 1)
         .number("tracerThickness", "Tracer thickness (px)", 1, 12)
         .toggle("matchTracerToWaypointColor", "Tracer inherits waypoint color")
         .when(l -> l.showTracer && !l.matchTracerToWaypointColor).color("tracerColor", "Tracer color")
         .when(l -> l.showTracer).toggle("hideTracerOnStaticRoutes", "Hide tracer on static routes")
         .own(false).hinted("inWorldTracers", "In-world tracers", "Draw tracers in the world instead of on the HUD. Smoother with HUD caching.").own(true)
         .caption("Beacon beams")
         .choice("beaconBeamMode", "Beacon beams", new String[]{"Off", "Current", "All visible"}, Look.Beam.OFF, Look.Beam.CURRENT, Look.Beam.ALL_VISIBLE).fold()
         .when(l -> l.beaconBeamMode != Look.Beam.OFF).toggle("useBeaconBeamTextures", "Use beacon textures")
         .toggle("beaconBeamExtendsBelowWaypoint", "Beam extends below waypoint")
         .caption("Route lines")
         .toggle("showRouteLines", "Show route connector lines").fold()
         .toggle("useEtherwarpHeight", "Use Etherwarp height")
         .color("routeLineColor", "Route line color")
         .number("routeLineOpacity", "Route line opacity (0-1)", 0, 1);

      new Page("Routes & progression", "route")
         .own(true).number("routeMinRenderDistance", "Minimum route distance (blocks)", 0, FAR)
         .number("routeMaxRenderDistance", "Maximum route distance (blocks)", 0, FAR).own(false)
         .number("defaultReachRadius", "Default reach radius (blocks)", 0.5, 100)
         .hinted("routesFollowDefaultReachRadius", "Apply default reach radius to routes", "Routes with a manually set radius are not changed.")
         .toggle("resetProgressOnWorldJoin", "Reset progress when joining a world")
         .toggle("restartRouteWhenComplete", "Restart route after last waypoint")
         .hinted("allowBackwardProgress", "Allow stepping back", "Turns off waypoint skipping. /wp skip still works.")
         .toggle("showRouteIndicesInGui", "Show route indices")
         .hinted("showRouteIdsInMenus", "Show route IDs in menus", "Show route IDs such as @mod1 in route lists and editors.")
         .toggle("keepSubwaypointsVisibleUntilNextWaypoint", "Keep subwaypoints until next waypoint")
         .toggle("hideReachedStaticWaypointsUntilCycleComplete", "Hide reached static waypoints")
         .hinted("skipAheadMechanicEnabled", "Enable waypoint skipping", "Turns off stepping back. /wp unskip still works.").fold()
         .when(l -> l.skipAheadMechanicEnabled).toggle("skipAheadOnlyVisibleWaypoints", "Only skip to visible waypoints")
         .when(l -> true).end().own(true).toggle("hideWaypointsNearPlayer", "Hide waypoints when near").fold()
         .when(l -> l.hideWaypointsNearPlayer).number("hideWaypointsNearRadius", "Near hide radius (blocks)", 0.5, 100);

      new Page("Dungeons", "skull")
         .toggle("enabled", "Dungeon features").fold()
         .when(l -> l.enabled)
         .toggle("hideCompletedRooms", "Hide completed rooms")
         .toggle("secretCompletionSound", "Secret completion sound")
         .toggle("roomTimes", "Room times")
         .toggle("showDungeonRouteLines", "Route connector lines")
         .toggle("showDungeonTracers", "Tracers");

      new Page("Chat", "chat")
         .toggle("chatCoordDetection", "Chat coord detection").fold()
         .when(l -> l.chatCoordDetection).toggle("showChatCoordBlockButton", "Show [Block] button")
         .toggle("autoAddChatTempWaypoints", "Create waypoints from chat messages")
         .when(l -> true).end().toggle("showWaypointChatShareButtons", "Chat share buttons")
         .toggle("chatCodecDetection", "Chat codec detection (imports)");

      new Page("Sharing", "share")
         .choice("importedRouteColorMode", "Imported route colors", new String[]{"One color", "Gradient", "Manual"}, Route.Colors.STATIC, Route.Colors.AUTO, Route.Colors.MANUAL).fold()
         .when(l -> l.importedRouteColorMode == Route.Colors.STATIC).color("importedRouteDefaultColor", "Imported color")
         .caption("Exports")
         .toggle("exportIncludeNames", "Include names")
         .toggle("exportIncludeColors", "Include colors")
         .toggle("exportIncludeRadii", "Include reach radii")
         .toggle("exportIncludeWaypointFlags", "Include waypoint flags")
         .toggle("exportIncludeGroupMeta", "Include route metadata")
         .toggle("exportIncludeZone", "Include island");

      new Page("System", "gear")
         .toggle("editSounds", "Edit mode sounds")
         .whole("soundVolume", "Sound volume (0-200%)", 0, 200, "")
         .whole("soundPitch", "Sound pitch (50-200%)", 50, 200, "")
         .toggle("showEditModeSubtitle", "Show EDIT MODE subtitle")
         .number("menuOpacity", "Menu opacity (0.2-1)", 0.2, 1);
   }

   private Options() {
   }

   static Option get(String key) {
      return BY_KEY.get(key);
   }

   static double[] range(String key) {
      if (key.equals("visibleSecretStages")) {
         return new double[]{1, 5};
      }
      if (key.endsWith("Opacity")) {
         return new double[]{0, 1};
      }
      Option o = BY_KEY.get(key);
      return o == null || o.kind != Kind.NUMBER && o.kind != Kind.WHOLE ? null : new double[]{o.min, o.max};
   }
}

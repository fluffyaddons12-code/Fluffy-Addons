package com.fluffyaddons.features.waypoints;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every setting, under the name it has in the saved file. A zone, route or waypoint can have its own value for the ones
 * about looks; {@link Prefs#look} puts those layers on top of each other.
 */
final class Look implements Cloneable {
   enum Box {
      OUTLINED, FILLED, FILLED_OUTLINED, PAINT;

      boolean fill() {
         return this != OUTLINED;
      }

      boolean lines() {
         return this != FILLED;
      }
   }

   enum Beam {
      OFF, CURRENT, ALL_VISIBLE
   }

   // Waypoints
   boolean placeNewWaypointsBelowPlayer = true;
   double editModePlacementReach = 5;
   double maxStaticWaypointRenderDistance;
   /** 1 timed, 2 until reached, 3 until leaving. */
   int tempDefaultMode = 1;
   int tempDefaultDurationSec = 60;
   boolean focusTempWaypoints;

   // The box
   boolean renderAntialiasing = true;
   Box boxStyle = Box.FILLED_OUTLINED;
   double waypointMarkerScale = 1;
   int defaultWaypointColor = Point.GREEN;
   double beaconOpacity = 0.33;
   boolean matchWaypointOutlineToWaypointColor = true;
   int waypointOutlineColor = Point.GREEN;
   double waypointOutlineOpacity = 1;
   double waypointOutlineThickness = 5;
   boolean lineOfSightOnly;

   // Before and after the current one
   int waypointSkipFadeMs;
   int sequencePreviousWaypointCount = 1;
   boolean showCurrentSequenceWaypoint = true;
   int sequenceNextWaypointCount = 1;
   boolean dimSequenceContextWaypoints = true;
   double sequencePreviousOpacity = 0.35;
   double sequenceContextOpacity = 0.35;
   double completedWaypointOpacity = 0.25;
   double currentWaypointOpacity = 1;
   double upcomingWaypointOpacity = 0.65;
   boolean colorSequenceWaypointsByRole;
   int sequencePreviousWaypointColor = 0x808080;
   int sequenceCurrentWaypointColor = Point.GREEN;
   int sequenceNextWaypointColor = 0x00BFFF;

   // Labels
   boolean showLabels = true;
   double labelMaxDistance;
   boolean showWaypointNames = true;
   boolean numberUnnamedWaypoints = true;
   boolean showWaypointDistances = true;
   boolean showRouteProgress;
   boolean labelShowRouteName;
   boolean labelShowCoordinates;
   boolean labelDetailOnDemand;
   double labelDetailDistance = 16;
   boolean preventLabelOverlap;
   boolean showWaypointRoleBadge;
   String waypointIcon = "NONE";
   boolean matchWaypointTextToWaypointColor = true;
   int labelTextColor = 0xFFFFFF;
   boolean labelColorForAllText;
   boolean inWorldLabels;
   boolean showLabelBackdrop = true;
   double labelBackdropOpacity = 1;
   boolean showLabelTextShadow = true;
   boolean scaleWaypointTextWithDistance;
   boolean labelFollowCameraEffects = true;
   double labelOpacity = 1;
   double labelScale = 1;
   double labelHeightOffset;
   int maxWaypointLabels = 32;
   boolean hideWaypointLabelsNearPlayer;
   double hideWaypointLabelsNearRadius = 5;

   // Tracers
   boolean showTracer = true;
   double tracerOpacity = 0.95;
   double tracerThickness = 3;
   double tracerCenterGap;
   boolean tracerEdgeArrow;
   boolean matchTracerToWaypointColor = true;
   int tracerColor = Point.GREEN;
   boolean hideTracerOnStaticRoutes = true;
   boolean inWorldTracers;

   // Beams
   Beam beaconBeamMode = Beam.OFF;
   boolean useBeaconBeamTextures = true;
   boolean beaconBeamExtendsBelowWaypoint;
   double beaconWidthScale = 1;
   double beaconMotionSpeed = 1;

   // Route lines
   boolean showRouteLines;
   boolean useEtherwarpHeight;
   int routeLineColor = 0x00FF00;
   double routeLineWidth;
   double routeLineOpacity = 1;
   boolean routeLineDashed;

   // Routes
   double routeMinRenderDistance;
   double routeMaxRenderDistance;
   double defaultReachRadius = 3;
   boolean routesFollowDefaultReachRadius = true;
   boolean resetProgressOnWorldJoin = true;
   boolean restartRouteWhenComplete = true;
   boolean allowBackwardProgress;
   boolean showRouteIndicesInGui;
   boolean showRouteIdsInMenus;
   boolean keepSubwaypointsVisibleUntilNextWaypoint = true;
   boolean hideReachedStaticWaypointsUntilCycleComplete;
   boolean skipAheadMechanicEnabled = true;
   boolean skipAheadOnlyVisibleWaypoints = true;
   boolean hideWaypointsNearPlayer;
   double hideWaypointsNearRadius = 5;

   // Chat
   boolean chatCoordDetection = true;
   boolean showChatCoordBlockButton;
   boolean autoAddChatTempWaypoints;
   boolean showWaypointChatShareButtons = true;
   boolean chatCodecDetection = true;
   List<String> chatCoordSenderBlacklist = new ArrayList<>();

   // Sharing
   Route.Colors importedRouteColorMode = Route.Colors.STATIC;
   int importedRouteDefaultColor = 0x00FF00;
   boolean exportIncludeNames = true;
   boolean exportIncludeColors = true;
   boolean exportIncludeRadii = true;
   boolean exportIncludeWaypointFlags = true;
   boolean exportIncludeGroupMeta = true;
   boolean exportIncludeZone = true;

   // System
   boolean editSounds = true;
   int soundVolume = 100;
   int soundPitch = 100;
   boolean showEditModeSubtitle = true;
   double menuOpacity = 1;
   String preferredStyleId = "";

   // Dungeons (their own file)
   boolean enabled = true;
   boolean hideCompletedRooms = true;
   boolean secretCompletionSound = true;
   boolean showDungeonRouteLines = true;
   boolean showDungeonTracers;
   int visibleSecretStages = 1;
   boolean roomTimes = true;

   /** The ones that live in dungeon.json. */
   static final List<String> DUNGEON = List.of("enabled", "hideCompletedRooms", "secretCompletionSound", "showDungeonRouteLines",
      "showDungeonTracers", "visibleSecretStages", "roomTimes");
   private static final Map<String, Field> FIELDS = new LinkedHashMap<>();
   static final Look DEFAULTS = new Look();

   static {
      for (Field f : Look.class.getDeclaredFields()) {
         if (!Modifier.isStatic(f.getModifiers())) {
            FIELDS.put(f.getName(), f);
         }
      }
   }

   static Iterable<String> names() {
      return FIELDS.keySet();
   }

   static boolean has(String name) {
      return FIELDS.containsKey(name);
   }

   Object get(String name) {
      try {
         return FIELDS.get(name).get(this);
      } catch (IllegalAccessException e) {
         throw new IllegalStateException(e);
      }
   }

   /** Takes a value from a file. One that makes no sense is skipped. */
   void set(String name, JsonElement v) {
      Field f = FIELDS.get(name);
      if (f == null || v == null) {
         return;
      }
      try {
         Class<?> type = f.getType();
         if (type == boolean.class) {
            f.setBoolean(this, v.getAsBoolean());
         } else if (type == int.class) {
            f.setInt(this, (int)Math.clamp(limit(name, v.getAsDouble()), Integer.MIN_VALUE, Integer.MAX_VALUE));
         } else if (type == double.class) {
            double d = v.getAsDouble();
            if (Double.isFinite(d)) {
               f.setDouble(this, limit(name, d));
            }
         } else if (type == String.class) {
            f.set(this, v.getAsString());
         } else if (type == List.class) {
            List<String> list = new ArrayList<>();
            v.getAsJsonArray().forEach(e -> list.add(e.getAsString()));
            f.set(this, list);
         } else {
            for (Object option : type.getEnumConstants()) {
               if (((Enum<?>)option).name().equalsIgnoreCase(v.getAsString())) {
                  f.set(this, option);
               }
            }
         }
      } catch (RuntimeException | IllegalAccessException ignored) {
      }
   }

   private static double limit(String name, double v) {
      double[] range = Options.range(name);
      return range == null ? v : Math.clamp(v, range[0], range[1]);
   }

   JsonElement json(String name) {
      Object v = this.get(name);
      if (v instanceof Boolean b) {
         return new JsonPrimitive(b);
      }
      if (v instanceof Number n) {
         return new JsonPrimitive(n);
      }
      if (v instanceof List<?> list) {
         JsonArray out = new JsonArray();
         list.forEach(e -> out.add((String)e));
         return out;
      }
      return v == null ? JsonNull.INSTANCE : new JsonPrimitive(v.toString());
   }

   void apply(JsonObject values) {
      if (values != null) {
         values.entrySet().forEach(e -> this.set(e.getKey(), e.getValue()));
      }
   }

   Look copy() {
      try {
         return (Look)this.clone();
      } catch (CloneNotSupportedException e) {
         throw new IllegalStateException(e);
      }
   }

   boolean isDefault(String name) {
      return this.json(name).equals(DEFAULTS.json(name));
   }

   // ----- what goes together -----

   Walk.Shown shown() {
      return new Walk.Shown(this.sequencePreviousWaypointCount, this.showCurrentSequenceWaypoint, this.sequenceNextWaypointCount);
   }

   Walk.Rules rules() {
      return new Walk.Rules(this.skipAheadMechanicEnabled, this.skipAheadOnlyVisibleWaypoints, this.restartRouteWhenComplete,
         this.hideReachedStaticWaypointsUntilCycleComplete, this.allowBackwardProgress, this.shown());
   }

   Point.Until tempMode() {
      return this.tempDefaultMode == 2 ? Point.Until.REACHED : this.tempDefaultMode == 3 ? Point.Until.LEFT : Point.Until.TIME;
   }

   /** Anything on the label besides the box. */
   boolean anyLabel() {
      return this.showLabels && (this.showWaypointNames || this.showWaypointDistances || this.showRouteProgress || this.labelShowRouteName
         || this.labelShowCoordinates || this.showWaypointRoleBadge || !this.waypointIcon.equals("NONE"));
   }
}

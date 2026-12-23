package com.fluffyaddons.features.tunnelmaps;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/**
 * Where Tunnel Maps is taking you. You choose a name; of its points the nearest one on foot becomes the target. A point you
 * reached is left out for a minute and one that was only suggested for five seconds, so "next spot" goes round all of them.
 */
final class TunnelGuide {
   private static final long REACHED_REST = 60_000L, SUGGESTED_REST = 5_000L, NEXT_WAIT = 500L, WARP_WAIT = 2_000L;
   /** A move this far within one tick is a warp. */
   private static final double WARP = 20.0;
   private static final double THERE = 6.0, AT_CAMPFIRE = 15.0;
   private static final int NOWHERE = -1;

   /** What is drawn: the points still ahead of you, and how far it is. */
   record Route(int[] points, double distance) {
      int last() {
         return this.points[this.points.length - 1];
      }
   }

   private static TunnelNet net = new TunnelNet(new JsonObject());
   /** Until when each point is left out. */
   private static long[] restsUntil = {};
   /** The name you chose, "" for none. */
   private static String chosen = "";
   /** Whether a commission chose it. */
   private static boolean byCommission;
   private static int target = NOWHERE;
   private static int near = NOWHERE;
   private static boolean arrived;
   private static TunnelNet.Ways ways;
   private static Route route;
   /** The target changed since the route was made. */
   private static boolean rerouting;
   private static Vec3 lastPosition;
   private static int chooseAgainIn;
   private static long nextAllowed, warpAllowed;

   private TunnelGuide() {
   }

   static void load() {
      try (InputStream in = TunnelGuide.class.getResourceAsStream("/assets/fluffyaddons/tunnelmaps/GLACITE_TUNNELS.json")) {
         if (in == null) return;
         net = new TunnelNet(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
         restsUntil = new long[net.at.length];
      } catch (Exception e) {
         TunnelMapsFeature.LOGGER.warn("Couldn't load the Glacite Tunnels map", e);
      }
   }

   static TunnelNet net() {
      return net;
   }

   static String chosen() {
      return chosen;
   }

   static Route route() {
      return route;
   }

   /** Going to the campfire first, on the way to something else. */
   static boolean detour() {
      return target >= 0 && target == net.campfire && !chosen.equals(net.name[target]);
   }

   static boolean active() {
      return TunnelMapsFeature.INSTANCE.isEnabled() && Minecraft.getInstance().player != null && Area.inTunnels();
   }

   // ---- choosing

   static void choose(String name, boolean commission) {
      byCommission = commission;
      locate();
      chosen = name;
      chooseSpot();
   }

   /** A commission menu without anything to collect ends what an earlier one started. */
   static void noCommission() {
      if (!byCommission) return;
      byCommission = false;
      chosen = "";
      stop();
   }

   static void stop() {
      aim(NOWHERE);
   }

   /** Picks one of the chosen name's points. */
   static void chooseSpot() {
      int spot = pick();
      if (spot != NOWHERE) arrived = false;
      aim(spot);
   }

   static boolean hasMoreSpots() {
      int[] points = net.places.get(chosen);
      return points != null && points.length > 1;
   }

   static void nextSpot() {
      long now = System.currentTimeMillis();
      if (now < nextAllowed) return;
      nextAllowed = now + NEXT_WAIT;
      chooseSpot();
   }

   static void toCampfire() {
      arrived = false;
      aim(net.campfire);
   }

   /** The campfire key: warps with the travel scroll, else shows the way. */
   static void campfireKey() {
      long now = System.currentTimeMillis();
      if (now < warpAllowed) return;
      warpAllowed = now + WARP_WAIT;
      var connection = Minecraft.getInstance().getConnection();
      if (TunnelMapsConfig.get().travelScroll && connection != null) connection.sendCommand("warp basecamp");
      else toCampfire();
   }

   private static void aim(int point) {
      if (point != target) rerouting = true;
      target = point;
      if (point == NOWHERE) route = null;
   }

   /** The menus can be used before the first tick in the tunnels. */
   private static void locate() {
      var player = Minecraft.getInstance().player;
      if (near == NOWHERE && player != null) near = net.nearest(player.getX(), player.getY(), player.getZ());
   }

   private static int pick() {
      int[] points = net.places.get(chosen);
      if (points == null) return NOWHERE;
      if (net.fairies.contains(chosen)) return points[0];
      if (near == NOWHERE) return NOWHERE;
      long now = System.currentTimeMillis();
      double[] distance = ways().distance;
      int free = NOWHERE, soonest = points[0];
      for (int p : points) {
         if (restsUntil[p] <= now && distance[p] < (free == NOWHERE ? Double.POSITIVE_INFINITY : distance[free])) free = p;
         if (restsUntil[p] < restsUntil[soonest]) soonest = p;
      }
      int spot = free == NOWHERE ? soonest : free;
      if (restsUntil[spot] <= now) restsUntil[spot] = now + SUGGESTED_REST;
      return spot;
   }

   private static TunnelNet.Ways ways() {
      if (ways == null || ways.from != near) ways = net.new Ways(near);
      return ways;
   }

   // ---- on the way

   static void tick(Minecraft mc) {
      if (mc.player == null) return;
      Vec3 me = mc.player.position();
      if (target != NOWHERE && lastPosition != null && me.distanceToSqr(lastPosition) > WARP * WARP) chooseAgainIn = 2;
      lastPosition = me;
      // Not right after a warp: the nearest point is only known a tick later.
      if (chooseAgainIn > 0 && --chooseAgainIn == 0) chooseSpot();

      if (!active()) {
         if (near != NOWHERE) forget();
         return;
      }
      if (arrived || target != NOWHERE && reached(me)) return;
      Vec3 eye = mc.player.getEyePosition();
      int before = near;
      near = net.nearest(Math.floor(eye.x), Math.floor(eye.y), Math.floor(eye.z));
      if (near == NOWHERE || target == NOWHERE) return;
      if (near != before || rerouting || route == null) {
         rerouting = false;
         route = makeRoute(me);
      }
   }

   /** You left the tunnels. */
   private static void forget() {
      near = NOWHERE;
      ways = null;
      arrived = false;
      stop();
      Arrays.fill(restsUntil, 0L);
   }

   private static boolean reached(Vec3 me) {
      double close = target == net.campfire ? AT_CAMPFIRE : THERE;
      if (net.at[target].distanceToSqr(me) >= close * close) return false;
      arrived = true;
      if (detour()) {
         chooseSpot();
      } else {
         restsUntil[target] = System.currentTimeMillis() + REACHED_REST;
         stop();
      }
      return true;
   }

   private static Route makeRoute(Vec3 me) {
      double onFoot = ways().distance[target];
      if (Double.isInfinite(onFoot)) return null;
      int[] points = ways.to(target);
      double toFirst = me.distanceTo(centre(points[0]));
      if (points.length > 1) {
         // The nearest point can lie behind you: leave it out if going straight to the second is shorter.
         double toSecond = me.distanceTo(centre(points[1])), between = ways.distance[points[1]];
         if (toSecond < toFirst + between) return new Route(Arrays.copyOfRange(points, 1, points.length), onFoot - between + toSecond);
      }
      return new Route(points, onFoot + toFirst);
   }

   static Vec3 centre(int point) {
      return net.at[point].add(0.5, 0.5, 0.5);
   }
}

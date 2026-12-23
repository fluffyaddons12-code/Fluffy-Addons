package com.fluffyaddons.features.tunnelmaps;

import com.fluffyaddons.core.render.WorldBoxes;
import java.util.Arrays;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Draws the way through the tunnels: a line with rounded corners, a box at its end, names and the distance. */
final class RouteDraw {
   /** How far before and after a corner its curve starts and ends. */
   private static final double CORNER = 2.0;
   /** Straight pieces a curve is made of. */
   private static final int PIECES = 30;
   /** Numbers for one straight line: from x, y, z to x, y, z. */
   private static final int LINE = 6;
   /** What one more point adds: a straight line and a curve. */
   private static final int PER_POINT = (1 + PIECES) * LINE;
   private static final double NEAREST_TEXT = 5.0, FARTHEST_TEXT = 50.0;

   private static TunnelGuide.Route drawn;
   /** The whole line. Only its start moves with you, the rest stays as long as the route does. */
   private static double[] line = {};
   private static AABB end;
   private static int endRgb;

   private RouteDraw() {
   }

   static void draw(LevelRenderContext ctx) {
      TunnelGuide.Route route = TunnelGuide.route();
      Minecraft mc = Minecraft.getInstance();
      if (route == null || mc.player == null || !TunnelGuide.active()) return;
      TunnelNet net = TunnelGuide.net();
      TunnelMapsConfig cfg = TunnelMapsConfig.get();
      var camera = ctx.levelState().cameraRenderState;
      if (route != drawn) prepare(route, net);

      Vector3f ahead = camera.orientation.transform(new Vector3f(0.0F, 0.0F, -2.0F));
      start(route, camera.pos.add(ahead.x, ahead.y, ahead.z));
      // The renderer reads it later in the frame.
      WorldBoxes.lines(ctx, line, color(cfg, net.name[route.last()]), cfg.pathWidth, true);

      double fade = Math.clamp(0.1 + 0.005 * net.at[route.last()].distanceToSqr(camera.pos), 0.2, 1.0);
      WorldBoxes.filled(ctx, end, (int)(fade * 255.0) << 24 | endRgb, true);

      if (cfg.showLandmarks) {
         for (int p : route.points()) {
            if (net.name[p] != null && !net.name[p].isEmpty()) label(ctx, mc, net.at[p], net.name[p], cfg.textSize, 0.0F);
         }
      }
      Vec3 at = net.at[cfg.distanceFirst ? route.points()[0] : route.last()];
      label(ctx, mc, at, "§e" + Math.round(route.distance()) + "m", cfg.textSize, 10.0F);
   }

   /** RGB of the first colour in a name, or -1. */
   private static int rgb(String name) {
      for (int i = name == null ? -1 : name.indexOf('§'); i >= 0 && i + 1 < name.length(); i = name.indexOf('§', i + 1)) {
         ChatFormatting f = ChatFormatting.getByCode(name.charAt(i + 1));
         TextColor c = f == null ? null : TextColor.fromLegacyFormat(f);
         if (c != null) return c.getValue();
      }
      return -1;
   }

   private static int color(TunnelMapsConfig cfg, String goal) {
      int rgb = cfg.dynamicPathColor ? rgb(goal) : -1;
      return 0xFF000000 | (rgb == -1 || rgb == 0xFFFFFF ? cfg.pathColor : rgb);
   }

   // ---- the line

   private static void prepare(TunnelGuide.Route route, TunnelNet net) {
      drawn = route;
      int[] p = route.points();
      line = new double[p.length * PER_POINT - PIECES * LINE];
      // From the second point on nothing depends on where you stand.
      for (int i = 1; i < p.length; i++) {
         Vec3 from = TunnelGuide.centre(p[i - 1]), to = TunnelGuide.centre(p[i]);
         straight(i, from, to, true, i + 1 < p.length);
         if (i + 1 < p.length) curve(i, from, to, TunnelGuide.centre(p[i + 1]));
      }
      Vec3 last = net.at[route.last()];
      end = new AABB(last.x, last.y, last.z, last.x + 1.0, last.y + 1.0, last.z + 1.0).inflate(0.002);
      int rgb = rgb(net.name[route.last()]) & 0xFFFFFF;
      endRgb = (int)((rgb >> 16) * 0.9) << 16 | (int)((rgb >> 8 & 255) * 0.9) << 8 | (int)((rgb & 255) * 0.9);
   }

   private static void start(TunnelGuide.Route route, Vec3 from) {
      int[] p = route.points();
      Vec3 first = TunnelGuide.centre(p[0]);
      // A frame that isn't drawn yet may still hold the old one.
      line = Arrays.copyOf(line, line.length);
      straight(0, from, first, false, p.length > 1);
      if (p.length > 1) curve(0, from, first, TunnelGuide.centre(p[1]));
   }

   private static Vec3 towards(Vec3 from, Vec3 to) {
      return to.subtract(from).normalize().scale(CORNER);
   }

   /** The straight part before point i, leaving room for the curves at its ends. */
   private static void straight(int i, Vec3 from, Vec3 to, boolean curveBefore, boolean curveAfter) {
      Vec3 cut = towards(from, to);
      put(i * PER_POINT, curveBefore ? from.add(cut) : from, curveAfter ? to.subtract(cut) : to);
   }

   /** The curve around point i: from the corner, each end pulls with the square of how near it is. */
   private static void curve(int i, Vec3 before, Vec3 corner, Vec3 after) {
      Vec3 in = towards(corner, before), out = towards(corner, after);
      Vec3 last = corner.add(in);
      for (int k = 1; k <= PIECES; k++) {
         double done = (double)k / PIECES, left = 1.0 - done;
         double a = left * left, b = done * done;
         Vec3 next = corner.add(in.x * a + out.x * b, in.y * a + out.y * b, in.z * a + out.z * b);
         put(i * PER_POINT + k * LINE, last, next);
         last = next;
      }
   }

   private static void put(int at, Vec3 from, Vec3 to) {
      line[at] = from.x;
      line[at + 1] = from.y;
      line[at + 2] = from.z;
      line[at + 3] = to.x;
      line[at + 4] = to.y;
      line[at + 5] = to.z;
   }

   // ---- names

   /**
    * Text that stays readable from afar: beyond 50 blocks it is drawn at 50, on the line to its point, and the farther the
    * point the higher it floats.
    */
   private static void label(LevelRenderContext ctx, Minecraft mc, Vec3 point, String text, float size, float down) {
      var camera = ctx.levelState().cameraRenderState;
      Vec3 from = camera.pos.add(0.0, mc.player.getEyeHeight(mc.player.getPose()), 0.0);
      double far = Math.max(from.distanceTo(point), NEAREST_TEXT);
      double shownAt = Math.min(far, FARTHEST_TEXT);
      Vec3 at = from.add(point.add(0.5, far / 15.0, 0.5).subtract(from).scale(shownAt / far));
      float scale = (float)(shownAt / 6.0 * size);
      if (down != 0.0F) {
         Vector3f lower = camera.orientation.transform(new Vector3f(0.0F, -down * scale * 0.025F, 0.0F));
         at = at.add(lower.x, lower.y, lower.z);
      }
      WorldBoxes.text(ctx, at, text, scale, true);
   }
}

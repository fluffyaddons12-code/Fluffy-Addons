package com.fluffyaddons.features.waypoints;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.Vec3;

/** Names, distances and so on above the waypoints. */
final class Labels {
   private static final int GREY = 0xCCCCCC;
   private static final double LIFT = 1.1;
   private static final int ROW = 10;
   private static final int KEPT = 1024;

   private static final class Label {
      Scene.Mark mark;
      double wx, wy, wz;
      double x, y;
      double distance;
      float scale;
      double alpha;
      boolean aimed;
      boolean named;
      final List<FormattedCharSequence> rows = new ArrayList<>(3);

      double width(Font font) {
         int w = 0;
         for (FormattedCharSequence row : this.rows) {
            w = Math.max(w, font.width(row) + 4);
         }
         return Math.max(w, this.icon() ? 9 : 0) * this.scale;
      }

      boolean icon() {
         return !this.mark.look.waypointIcon.equals("NONE");
      }
   }

   /** Laid out text, so it isn't built again every frame. */
   private static final Map<String, FormattedCharSequence> TEXTS = new LinkedHashMap<>(256, 0.75F, true) {
      @Override
      protected boolean removeEldestEntry(Map.Entry<String, FormattedCharSequence> e) {
         return this.size() > KEPT;
      }
   };

   private Labels() {
   }

   static FormattedCharSequence text(String s) {
      FormattedCharSequence t = TEXTS.get(s);
      if (t == null) {
         t = Texts.styled(s).getVisualOrderText();
         TEXTS.put(s, t);
      }
      return t;
   }

   private static List<Label> collect(Minecraft mc, Prefs prefs, Scene scene, Eye eye) {
      Vec3 cam = mc.gameRenderer.mainCamera().position();
      Vec3 feet = mc.player == null ? cam : mc.player.position();
      List<Label> out = new ArrayList<>();
      for (Scene.Part part : scene.parts) {
         int first = out.size();
         for (Scene.Mark m : part.marks) {
            Label l = label(mc, part, m, eye, cam, feet);
            if (l != null) {
               out.add(l);
            }
         }
         if (!part.route.all) {
            onePerPlace(out, first, part.route.walk.index());
         }
      }
      boolean tidy = out.stream().anyMatch(l -> l.mark.look.preventLabelOverlap);
      Comparator<Label> near = Comparator.comparingDouble(l -> l.distance);
      out.sort(tidy ? Comparator.<Label>comparingInt(l -> (l.mark.state == Scene.State.NOW ? 0 : 2) + (l.aimed ? 0 : 1)).thenComparing(near) : near);
      int most = prefs.all.maxWaypointLabels <= 0 ? Integer.MAX_VALUE : prefs.all.maxWaypointLabels;
      List<Label> chosen = new ArrayList<>();
      for (Label l : out) {
         if (chosen.size() >= most) {
            break;
         }
         if (!l.mark.seen(mc, cam)) {
            continue;
         }
         rows(l);
         if (l.mark.look.preventLabelOverlap && chosen.stream().anyMatch(o -> overlap(mc.font, l, o))) {
            continue;
         }
         chosen.add(l);
      }
      chosen.sort(near.reversed());
      return chosen;
   }

   private static Label label(Minecraft mc, Scene.Part part, Scene.Mark m, Eye eye, Vec3 cam, Vec3 feet) {
      Look look = m.look;
      Point p = m.point;
      if (!look.anyLabel() || p.has(Point.NO_NAME)
         || look.hideWaypointLabelsNearPlayer && p.distanceSq(feet.x, feet.y, feet.z) <= look.hideWaypointLabelsNearRadius * look.hideWaypointLabelsNearRadius
         || part.route.source != null && !inFocus(part.route, m.index) && part.tracers == null) {
         return null;
      }
      Label l = new Label();
      l.mark = m;
      Vec3 middle = look.waypointMarkerScale == 1 ? m.middle() : Scene.box(mc.level, p, 1).getCenter();
      l.wx = middle.x;
      l.wy = middle.y + LIFT + look.labelHeightOffset;
      l.wz = middle.z;
      l.distance = Math.sqrt(cam.distanceToSqr(l.wx, l.wy, l.wz));
      if (look.labelMaxDistance > 0 && l.distance > look.labelMaxDistance || !eye.find(l.wx, l.wy, l.wz) || !eye.near(200)) {
         return null;
      }
      l.x = eye.x;
      l.y = eye.y;
      l.alpha = m.alpha * look.labelOpacity;
      if (l.alpha < 0.016 && (!look.showLabelBackdrop || m.alpha * look.labelBackdropOpacity < 0.016)) {
         return null;
      }
      double scale = Math.clamp(look.labelScale, 0.25, 4);
      if (look.scaleWaypointTextWithDistance) {
         double depth = eye.depth(l.wx, l.wy, l.wz);
         double zoom = Math.tan(Math.toRadians(35)) / Math.tan(Math.toRadians(Math.clamp(eye.fov(), 1, 179)) / 2);
         scale = Math.clamp(scale * Math.min(1, zoom * 24 / depth), 0.25, 4);
      }
      l.scale = (float)scale;
      l.aimed = Math.abs(l.x - mc.getWindow().getGuiScaledWidth() / 2.0) <= 16 && Math.abs(l.y - mc.getWindow().getGuiScaledHeight() / 2.0) <= 16;
      return l;
   }

   /** In dungeon rooms: the point you go to, the one before it, and named ones of the step you are in. */
   private static boolean inFocus(Route r, int i) {
      int now = r.walk.index();
      if (i == now || r.all || r.walk.showAll) {
         return true;
      }
      if (i == r.mainUpTo(now - 1)) {
         return true;
      }
      int open = r.walk.openIndex() >= 0 ? r.walk.openIndex() : r.walk.main();
      return open >= 0 && !r.get(i).name.isEmpty() && r.main(i) == open;
   }

   /** A route that comes by the same place twice shows one label there: the one closest to where you are on it. */
   private static void onePerPlace(List<Label> all, int first, int now) {
      for (int i = first; i < all.size(); i++) {
         for (int k = all.size() - 1; k > i; k--) {
            Scene.Mark a = all.get(i).mark;
            Scene.Mark b = all.get(k).mark;
            if (a.point.cx() == b.point.cx() && a.point.cy() == b.point.cy() && a.point.cz() == b.point.cz()) {
               if (Math.abs(b.index - now) < Math.abs(a.index - now)) {
                  all.set(i, all.get(k));
               }
               all.remove(k);
            }
         }
      }
   }

   private static boolean overlap(Font font, Label a, Label b) {
      double wa = a.width(font) / 2 + 2;
      double wb = b.width(font) / 2 + 2;
      double topA = a.y - (a.icon() ? 12 * a.scale : 0) - 2;
      double topB = b.y - (b.icon() ? 12 * b.scale : 0) - 2;
      return Math.abs(a.x - b.x) < wa + wb && topA < b.y + b.rows.size() * ROW * b.scale + 2 && a.y + a.rows.size() * ROW * a.scale + 2 > topB;
   }

   private static void rows(Label l) {
      Route r = l.mark.route;
      Look look = l.mark.look;
      Point p = l.mark.point;
      int i = l.mark.index;
      String far = (int)l.distance + "m";
      l.named = look.showWaypointNames && (!p.name.isEmpty() || look.numberUnnamedWaypoints && r.source == null);
      if (l.named) {
         String name = p.name.isEmpty() ? r.label(i) : p.name;
         if (name.indexOf('{') >= 0) {
            String number = r.label(r.main(i)).substring(1);
            name = name.replace("{distance}", far).replace("{index}", number).replace("{total}", String.valueOf(r.mains(false))).replace("{route}", r.name);
         }
         l.rows.add(text(name));
      }
      if (look.showWaypointRoleBadge) {
         l.rows.add(text(p.sub() ? "Subwaypoint" : switch (l.mark.state) {
            case NOW -> "Current";
            case DONE -> "Completed";
            case LATER -> i == r.mainFrom(r.walk.index() + 1) ? "Next" : "Upcoming";
         }));
      }
      if (look.labelDetailOnDemand && !l.aimed && l.distance > look.labelDetailDistance) {
         return;
      }
      if (look.labelShowRouteName) {
         l.rows.add(text(r.name));
      }
      if (look.showRouteProgress && !r.temporary) {
         l.rows.add(text(progress(r, i)));
      }
      if (look.showWaypointDistances) {
         l.rows.add(text(far));
      }
      if (look.labelShowCoordinates) {
         l.rows.add(text(p.coords()));
      }
   }

   /** How much of the route lies before this point. */
   private static String progress(Route r, int i) {
      int total = r.mains(true);
      int until = r.all ? 0 : i == r.walk.index() ? r.walk.main() < 0 ? r.size() : r.walk.main() : r.main(i);
      int done = 0;
      for (int k = 0; k < until; k++) {
         if (!r.get(k).sub() && r.get(k).on()) {
            done++;
         }
      }
      if (r.all) {
         for (int k = 0; k < r.size(); k++) {
            if (!r.get(k).sub() && r.get(k).on() && r.walk.isDone(k)) {
               done++;
            }
         }
      }
      return String.format(java.util.Locale.ROOT, "%.1f%%", total == 0 ? 0 : done * 100.0 / total);
   }

   private static int color(Label l, int row) {
      Look look = l.mark.look;
      if (row == 0 && l.named || look.labelColorForAllText) {
         return look.matchWaypointTextToWaypointColor && look.showWaypointNames ? l.mark.rgb : look.labelTextColor;
      }
      return GREY;
   }

   static void draw(Minecraft mc, GuiGraphicsExtractor g, Eye eye, Prefs prefs, Scene scene) {
      for (Label l : collect(mc, prefs, scene, eye)) {
         Look look = l.mark.look;
         g.pose().pushMatrix();
         g.pose().translate((float)l.x, (float)l.y);
         g.pose().scale(l.scale, l.scale);
         if (l.icon()) {
            g.pose().pushMatrix();
            g.pose().translate(0, -8);
            icon(g, look.waypointIcon, Scene.argb(look.matchWaypointTextToWaypointColor && look.showWaypointNames ? l.mark.rgb : look.labelTextColor, l.alpha));
            g.pose().popMatrix();
         }
         for (int row = 0; row < l.rows.size(); row++) {
            FormattedCharSequence text = l.rows.get(row);
            int width = mc.font.width(text);
            g.pose().pushMatrix();
            g.pose().translate(-width / 2F, row * ROW);
            if (look.showLabelBackdrop) {
               g.fill(-2, -1, width + 2, mc.font.lineHeight, Scene.argb(0, 176 / 255.0 * l.mark.alpha * look.labelBackdropOpacity));
            }
            if (l.alpha >= 0.016) {
               g.text(mc.font, text, 0, 0, Scene.argb(color(l, row), l.alpha), look.showLabelTextShadow);
            }
            g.pose().popMatrix();
         }
         g.pose().popMatrix();
      }
   }

   /** The same labels as signs in the world. */
   static void drawInWorld(Minecraft mc, LevelRenderContext ctx, Eye eye, Prefs prefs, Scene scene) {
      var cam = ctx.levelState().cameraRenderState;
      List<Label> labels = collect(mc, prefs, scene, eye);
      for (int pass = 0; pass < 2; pass++) {
         boolean faint = pass == 0;
         for (Label l : labels) {
            if (faint && l.mark.behind) {
               continue;
            }
            Look look = l.mark.look;
            double strength = faint ? 0.3 : 1;
            float s = 0.025F * (float)Math.clamp(look.labelScale, 0.25, 4);
            PoseStack pose = ctx.poseStack();
            pose.pushPose();
            pose.translate(l.wx - cam.pos.x, l.wy - cam.pos.y, l.wz - cam.pos.z);
            pose.mulPose(cam.orientation);
            pose.scale(s, -s, s);
            for (int row = 0; row < l.rows.size(); row++) {
               FormattedCharSequence text = l.rows.get(row);
               ctx.submitNodeCollector().submitText(pose, -mc.font.width(text) / 2F, (row - l.rows.size()) * ROW, text, false,
                  faint ? Font.DisplayMode.SEE_THROUGH : Font.DisplayMode.NORMAL, 15728880, Scene.argb(color(l, row), l.alpha * strength),
                  look.showLabelBackdrop ? Scene.argb(0, 176 / 255.0 * l.mark.alpha * look.labelBackdropOpacity * strength) : 0, 0);
            }
            pose.popPose();
         }
      }
   }

   /** Small pictures of 9x9 pixels around 0, 0. Own ones are a row of 81 zeros and ones. */
   static void icon(GuiGraphicsExtractor g, String icon, int argb) {
      for (int y = -4; y <= 4; y++) {
         int from = -5;
         for (int x = -4; x <= 5; x++) {
            boolean on = x < 5 && pixel(icon, x, y);
            if (on && from == -5) {
               from = x;
            } else if (!on && from != -5) {
               g.fill(from, y, x, y + 1, argb);
               from = -5;
            }
         }
      }
   }

   static boolean pixel(String icon, int x, int y) {
      int ax = Math.abs(x);
      int ay = Math.abs(y);
      return switch (icon) {
         case "DIAMOND" -> ax + ay == 4;
         case "CIRCLE" -> Math.round(Math.sqrt(x * x + y * y)) == 4 && x * x + y * y <= 20;
         case "SQUARE" -> Math.max(ax, ay) == 4;
         case "STAR" -> ax == 0 || ay == 0 || ax == ay && ax <= 2;
         default -> {
            int at = icon.length() - 81 + (y + 4) * 9 + x + 4;
            yield icon.length() > 81 && icon.charAt(at) == '1';
         }
      };
   }
}

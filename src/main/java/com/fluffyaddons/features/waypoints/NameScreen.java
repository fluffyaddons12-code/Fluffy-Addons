package com.fluffyaddons.features.waypoints;

import com.fluffyaddons.core.ui.Ui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Asks for the name of a new waypoint; for one where you look also whether it is a small or a sub one. */
final class NameScreen extends Menu {
   /** The type chosen last, kept while you add more in the same room. */
   private static Kinds lastKind;
   private static String lastRoom = "";

   private final Route route;
   private final BlockPos at;
   /** Where exactly you look, or null when it goes where you stand. */
   private final Vec3 exact;
   private final int flags;
   private String name = "";
   private boolean sub;
   private boolean small;
   private EditBox box;

   NameScreen(Screen parent, Route route, BlockPos at, Vec3 exact) {
      super("Add a point", parent, 236, exact == null ? 98 : Editing.saved(route).dungeon ? 204 : 142);
      this.route = Editing.saved(route);
      this.at = at;
      this.exact = exact;
      this.flags = Editing.newFlags(net.minecraft.client.Minecraft.getInstance(), this.route, exact == null ? null : at);
      if (this.kinds() && !lastRoom.equals(this.route.zone())) {
         lastRoom = this.route.zone();
         lastKind = null;
      }
   }

   private boolean kinds() {
      return this.exact != null && this.route.dungeon;
   }

   private boolean canSub() {
      return this.route.mains(false) > 0;
   }

   @Override
   protected void init() {
      super.init();
      this.box = this.box("Its name", this.name, 64, s -> {
         this.name = s;
         this.preview();
      });
      this.setInitialFocus(this.box);
      this.preview();
   }

   private Point point() {
      Point p = new Point(this.at.getX(), this.at.getY(), this.at.getZ());
      p.name = Texts.clean(this.name).strip();
      p.color = p.picked = this.prefs.all.defaultWaypointColor;
      p.flags = this.flags;
      if (this.sub) {
         p.set(Point.SUB, true);
         if (this.small) {
            p.set(Point.TINY, true);
            p.fine((int)Math.floor(this.exact.x * 16 + 1.0E-4), (int)Math.floor(this.exact.y * 16 + 1.0E-4), (int)Math.floor(this.exact.z * 16 + 1.0E-4));
         }
      }
      if (this.kinds() && lastKind != null) {
         p.set(lastKind.flag, true);
      }
      return p;
   }

   /** Shows it in the world before it is there. */
   private void preview() {
      if (this.exact == null) {
         return;
      }
      Route r = Route.create("", this.route.zone());
      r.temporary = true;
      r.all = true;
      r.colors = this.route.colors;
      r.single = this.route.single;
      r.start = this.route.start;
      r.end = this.route.end;
      r.preset = this.route.preset;
      r.style = this.route.style;
      Point p = this.point();
      int looks = p.flags;
      r.add(p);
      p.flags = looks;
      this.feature.scene.preview = r;
   }

   private void done() {
      if (!Editing.canPlace(this.library, this.route)) {
         this.say("Go into this route's dungeon room first.", Ui.BAD, SHORT);
         return;
      }
      if (this.parent instanceof RouteEditor editor) {
         editor.beforeNamed();
      }
      Point p = Waypoints.add(this.route, this.point(), false);
      this.onClose();
      if (p != null && this.parent instanceof RouteEditor editor) {
         editor.addedNamed(p);
      }
   }

   @Override
   public void removed() {
      this.feature.scene.preview = null;
      super.removed();
   }

   @Override
   protected void draw(GuiGraphicsExtractor g) {
      int x = this.left();
      int w = this.right() - x;
      int y = this.top();
      this.rightText(g, this.at.getX() + ", " + this.at.getY() + ", " + this.at.getZ(), this.right(), this.y + 15, DIM);
      this.field(g, this.box, x, y, w, 19);
      y += 24;
      if (this.exact != null) {
         if (this.canSub()) {
            this.toggle(g, x, y, w, "Sub point of the last one", this.sub, v -> {
               this.sub = v;
               this.small &= v;
               this.preview();
            });
         } else {
            this.fit(g, "The first point of " + Texts.styled(this.route.name).getString(), x, y + 7, w, DIM);
         }
         if (this.sub) {
            this.toggle(g, x, y + 20, w, "Tiny, exactly where I look", this.small, v -> {
               this.small = v;
               this.preview();
            });
         }
         y += 43;
         if (this.kinds()) {
            this.label(g, lastKind == null ? "What it is" : lastKind.label, x, y);
            for (Kinds k : Kinds.values()) {
               int cell = (w - 21) / 8;
               this.small(g, x + k.ordinal() * (cell + 3), y + 13, cell, k.icon, k.label, true, k == lastKind, () -> {
                  lastKind = lastKind == k ? null : k;
                  this.preview();
               });
            }
         }
      }
      int half = (w - 6) / 2;
      int by = this.bottom() - 19;
      this.button(g, x, by, half, 19, "Cancel", null, false, this::onClose);
      this.button(g, x + w - half, by, half, 19, "Add", null, true, this::done);
      this.drawSaid(g);
   }

   @Override
   boolean key(KeyEvent e, boolean typing) {
      if (enter(e)) {
         this.done();
         return true;
      }
      return false;
   }

   /** You have to see where it goes. */
   @Override
   protected void drawBehind(GuiGraphicsExtractor g) {
      if (this.exact == null) {
         super.drawBehind(g);
      }
   }
}

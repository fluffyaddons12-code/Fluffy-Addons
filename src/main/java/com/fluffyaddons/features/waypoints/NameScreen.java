package com.fluffyaddons.features.waypoints;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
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
   private Knob smallBox;
   private String error = "";

   NameScreen(Screen parent, Route route, BlockPos at, Vec3 exact) {
      super(exact == null ? "Create Named Waypoint" : "Create Waypoint", parent);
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
      this.dialog(280, this.kinds() ? 174 : this.exact != null ? 158 : 98);
      int x = this.px + EDGE;
      EditBox box = this.field(x, this.py + 34, this.pw - EDGE * 2, this.name, "", 64);
      box.setResponder(s -> {
         this.name = s;
         this.preview();
      });
      this.setInitialFocus(box);
      if (this.exact != null) {
         int bx = x + this.font.width("Subwaypoint") + 4;
         this.add(new Knob(bx, this.py + 66, BUTTON, "Subwaypoint", () -> {
            this.sub = !this.sub;
            this.small &= this.sub;
            this.smallBox.active = this.sub;
            this.preview();
         }).tick(() -> this.sub).on(this.canSub()));
         this.smallBox = this.add(new Knob(bx + BUTTON + EDGE + this.font.width("Small") + 4, this.py + 66, BUTTON, "Small", () -> {
            this.small = !this.small;
            this.preview();
         }).tick(() -> this.small).on(this.sub));
      }
      int right = this.px + this.pw - EDGE;
      int y = this.py + this.ph - BUTTON - GAP;
      this.add(new Knob(right - 148, y, 70, "Cancel", this::onClose));
      this.add(new Knob(right - 70, y, 70, "Confirm", this::confirm));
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

   private void confirm() {
      if (!Editing.canPlace(this.library, this.route)) {
         this.error = "Enter this route's dungeon room to add or move waypoints.";
         return;
      }
      if (this.parent instanceof RouteScreen editor) {
         editor.beforeNamed();
      }
      Point p = Waypoints.add(this.route, this.point(), false);
      this.onClose();
      if (p != null && this.parent instanceof RouteScreen editor) {
         editor.addedNamed(p);
      }
   }

   @Override
   public void removed() {
      this.feature.scene.preview = null;
      super.removed();
   }

   private int cellX(int i) {
      return this.px + EDGE + i * (this.pw - EDGE * 2 - 20) / 7;
   }

   private Kinds over(double mx, double my) {
      for (Kinds k : Kinds.values()) {
         if (this.kinds() && in(mx, my, this.cellX(k.ordinal()), this.py + 104, 20, 20)) {
            return k;
         }
      }
      return null;
   }

   @Override
   void paint(GuiGraphicsExtractor g, int mx, int my) {
      int x = this.px + EDGE;
      g.text(this.font, this.title, x, this.py + EDGE, TEXT, false);
      int y = this.py + this.ph + GAP;
      for (var line : this.font.split(Component.literal(this.error), this.pw - EDGE * 2)) {
         g.text(this.font, line, x, y, RED, false);
         y += 9;
      }
      if (this.exact == null) {
         return;
      }
      g.text(this.font, "Subwaypoint", x, this.py + 72, this.canSub() ? TEXT : MUTED, false);
      g.text(this.font, "Small", x + this.font.width("Subwaypoint") + 4 + BUTTON + EDGE, this.py + 72, this.sub ? TEXT : MUTED, false);
      if (this.kinds()) {
         g.text(this.font, "Waypoint type: " + (lastKind == null ? "None" : lastKind.label), x, this.py + 91, DIM, false);
         Kinds over = this.over(mx, my);
         for (Kinds k : Kinds.values()) {
            boolean on = k == lastKind;
            int cx = this.cellX(k.ordinal());
            g.fill(cx, this.py + 104, cx + 20, this.py + 124, on ? 0xFF2D6B3E : k == over ? 0xFF2C2540 : 0xFF221D30);
            g.outline(cx, this.py + 104, 20, 20, k == over ? BORDER_STRONG : BORDER);
            k.icon.draw(g, cx, this.py + 104, 20, 20, on ? TEXT : DIM);
         }
         if (over != null) {
            g.requestCursor(CursorTypes.POINTING_HAND);
            g.setTooltipForNextFrame(this.font, Component.literal(over.label), mx, my);
         }
      }
   }

   @Override
   boolean press(MouseButtonEvent e, boolean twice) {
      Kinds k = this.over(e.x(), e.y());
      if (k != null) {
         click();
         lastKind = lastKind == k ? null : k;
         this.preview();
      }
      return k != null;
   }

   @Override
   boolean key(KeyEvent e, boolean typing) {
      if (typing && (e.key() == InputConstants.KEY_RETURN || e.key() == InputConstants.KEY_NUMPADENTER)) {
         this.confirm();
         return true;
      }
      return false;
   }

   /** You have to see where it goes. */
   @Override
   public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float dt) {
      if (this.exact == null) {
         super.extractBackground(g, mx, my, dt);
      }
   }
}

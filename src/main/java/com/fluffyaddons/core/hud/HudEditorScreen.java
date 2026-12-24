package com.fluffyaddons.core.hud;

import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.PixelIcons;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.Ui;
import com.fluffyaddons.core.ui.WindowScreen;
import com.fluffyaddons.core.util.Keys;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.lwjgl.glfw.GLFW;

/**
 * Edit GUI: every on-screen element at once, over the game. Drag to move, scroll to resize, right-click to put one
 * back, double-click for its module's settings. Esc or Done saves.
 * A slim bar at the top holds the list of HUDs, the grid and snapping; the selected HUD has a small panel beside it.
 * The list shows or hides HUDs in this view only (the module itself stays on).
 * While dragging, elements snap to the middle of the screen and to the edges and centres of other elements
 * (hold Shift to place freely), with a guide line showing what they snapped to.
 */
public class HudEditorScreen extends WindowScreen {
   private static final double SNAP = 4.0;
   private static final int BAR_Y = 8;
   private static final int BAR_H = 28;
   private static final int INSPECT_W = 164;
   private static final int INSPECT_H = 78;

   private final Screen parent;
   private static String query = "";
   /** The elements on screen, read once a frame. */
   private List<Movable> all = List.of();
   private final List<Entry> entries = new ArrayList<>();
   private Movable selected;
   private Movable dragging;
   private double grabX;
   private double grabY;
   /** Active snap guide lines while dragging (screen coordinates), NaN = none. */
   private double guideX = Double.NaN;
   private double guideY = Double.NaN;
   private boolean list;
   private EditBox search;
   private final Scroll scroll = new Scroll();
   /** Entry of the list under the mouse: its HUDs light up. */
   private Entry pointed;

   /** One line of the list: a module, or a core element without one. */
   private record Entry(Feature feature, Movable loose, String name, String category, String key) {
      boolean owns(Movable m) {
         return this.feature != null ? HudLayout.owner(m) == this.feature : m == this.loose;
      }
   }

   public HudEditorScreen(Screen parent) {
      super("Edit GUI", parent, 0, 0);
      this.parent = parent;
   }

   @Override
   protected void init() {
      super.init();
      this.search = this.box("Search HUDs", query, 60, v -> {
         query = v;
         this.scroll.top();
      });
      this.entries.clear();
      for (Movable m : HudLayout.all()) {
         Feature f = HudLayout.owner(m);
         if (this.entries.stream().noneMatch(e -> e.owns(m))) {
            this.entries.add(f != null ? new Entry(f, null, Draw.title(f.name), f.category.displayName, f.id)
               : new Entry(null, m, Draw.title(m.name()), "Always there", "el:" + m.name()));
         }
      }
      this.entries.sort(Comparator.comparing(Entry::name, String.CASE_INSENSITIVE_ORDER));
   }

   // ---- which HUDs show

   /** Whether an element was switched off in the list (hidden from this view, still on in game). */
   private static boolean hidden(Movable m) {
      Feature f = HudLayout.owner(m);
      return HudConfig.get().editorHidden(f != null ? f.id : "el:" + m.name());
   }

   private static void show(Entry e, boolean on) {
      if (HudConfig.get().editorHidden(e.key) == on) {
         HudConfig.get().toggleEditorHidden(e.key);
      }
   }

   private int[] rect(Movable m) {
      return new int[]{m.x(this.width, this.height), m.y(this.width, this.height), Math.round(m.baseWidth() * m.scale()), Math.round(m.baseHeight() * m.scale())};
   }

   private Movable at(double mx, double my) {
      Movable hit = null;
      for (Movable m : this.all) {
         if (hidden(m)) {
            continue;
         }
         int[] b = this.rect(m);
         if (mx >= b[0] - 3 && mx < b[0] + b[2] + 3 && my >= b[1] - 3 && my < b[1] + b[3] + 3) {
            hit = m; // last drawn wins
         }
      }
      return hit;
   }

   // ---- drawing

   @Override
   protected void drawBehind(GuiGraphicsExtractor g) {
      g.fill(0, 0, this.width, this.height, Theme.fade(Theme.sunken(), 0.45F));
      if (HudConfig.get().editorGrid) {
         for (int gx = 20; gx < this.width; gx += 20) {
            g.fill(gx, 0, gx + 1, this.height, 0x10E4DCFF);
         }
         for (int gy = 20; gy < this.height; gy += 20) {
            g.fill(0, gy, this.width, gy + 1, 0x10E4DCFF);
         }
         g.fill(this.width / 2, 0, this.width / 2 + 1, this.height, Theme.accent(0.30F));
         g.fill(0, this.height / 2, this.width, this.height / 2 + 1, Theme.accent(0.30F));
      }
   }

   /** No window: the bar and the panels float over the HUDs. */
   @Override
   protected void drawFrame(GuiGraphicsExtractor g) {
   }

   private boolean overPanels(double mx, double my) {
      return Ui.in(mx, my, this.barX, BAR_Y, this.barW, BAR_H)
         || this.list && Ui.in(mx, my, this.listX, this.listY, this.listW, this.listH)
         || this.inspecting() && Ui.in(mx, my, this.inX, this.inY, INSPECT_W, INSPECT_H);
   }

   @Override
   protected void draw(GuiGraphicsExtractor g) {
      this.all = HudLayout.all();
      if (this.selected != null && (hidden(this.selected) || !this.all.contains(this.selected))) {
         this.selected = null;
      }
      Movable hover = this.dragging != null ? this.dragging : this.overPanels(this.mx, this.my) ? null : this.at(this.mx, this.my);
      Entry lit = this.list ? this.pointed : null;
      int r = Math.min(Theme.radius(), 5);
      for (Movable m : this.all) {
         if (hidden(m)) {
            continue;
         }
         int[] b = this.rect(m);
         boolean on = m == this.selected || lit != null && lit.owns(m);
         if (m == hover || on) {
            Draw.roundFill(g, b[0] - 3, b[1] - 3, b[2] + 6, b[3] + 6, r, Theme.accent(on ? 0.16F : 0.10F));
         }
         Draw.roundOutline(g, b[0] - 3, b[1] - 3, b[2] + 6, b[3] + 6, r, on ? Theme.accent() : m == hover ? Theme.accent(0.55F) : 0x24E4DCFF);
         g.pose().pushMatrix();
         g.pose().translate(b[0], b[1]);
         g.pose().scale(m.scale(), m.scale());
         boolean before = Fonts.ownPass(true);
         try {
            m.drawPreview(g);
         } finally {
            Fonts.ownPass(before);
         }
         g.pose().popMatrix();
      }
      if (this.dragging != null) {
         if (!Double.isNaN(this.guideX)) {
            int gx = (int)Math.round(this.guideX);
            g.fill(gx, 0, gx + 1, this.height, FluffyScreen.ACCENT);
         }
         if (!Double.isNaN(this.guideY)) {
            int gy = (int)Math.round(this.guideY);
            g.fill(0, gy, this.width, gy + 1, FluffyScreen.ACCENT);
         }
      }
      // The panels go on top of everything.
      g.nextStratum();
      if (hover != null && hover != this.selected || this.dragging != null) {
         this.drawTag(g, hover);
      }
      String help = this.list ? "Click one to show or hide it here (the module stays on), right-click for its settings" : "Drag to move, scroll to resize, hold Shift for no snapping";
      help = FluffyScreen.fit(this.font, help, this.width - 12);
      Fonts.text(g, this.font, help, (this.width - Fonts.width(this.font, help)) / 2, this.height - 12, 0xFFD9D2EA, true);
      if (this.inspecting()) {
         this.drawInspector(g);
      }
      this.drawBar(g);
      if (this.list) {
         this.drawList(g);
      }
   }

   private void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      this.block(x, y, w, h);
      int r = Math.min(Theme.radius() + 2, 10);
      Theme.shadow(g, x, y, w, h, r);
      Draw.roundFill(g, x, y, w, h, r, Theme.bg());
      Draw.roundOutline(g, x, y, w, h, r, Theme.line());
   }

   /** Name and size of the HUD under the mouse. */
   private void drawTag(GuiGraphicsExtractor g, Movable m) {
      int[] b = this.rect(m);
      String name = Draw.title(m.name());
      String size = Math.round(m.scale() * 100) + "%";
      int nw = Fonts.width(this.font, name);
      int tw = nw + Fonts.width(this.font, size) + 16;
      int tx = Math.max(2, Math.min(this.width - tw - 2, b[0] - 3));
      int ty = b[1] - 20 < 0 ? b[1] + b[3] + 6 : b[1] - 20;
      Draw.roundFill(g, tx, ty, tw, 15, Math.min(Theme.radius(), 5), Theme.bg());
      this.text(g, name, tx + 5, ty + 4, FluffyScreen.TEXT);
      this.text(g, size, tx + 11 + nw, ty + 4, FluffyScreen.ACCENT);
   }

   private int barX;
   private int barW;

   private int barButton(GuiGraphicsExtractor g, int x, PixelIcons icon, String text, boolean on, Runnable run) {
      int w = 24 + (this.width < 380 ? 0 : Fonts.width(this.font, text) + 4);
      boolean over = this.over(x, BAR_Y + 4, w, 20);
      if (on || over) {
         Draw.roundFill(g, x, BAR_Y + 4, w, 20, Math.min(Theme.radius(), 5), on ? Theme.cardHover() : 0x14E4DCFF);
      }
      icon.centered(g, x + 7, BAR_Y + 4, 10, 20, on ? FluffyScreen.ACCENT : FluffyScreen.TEXT_DIM);
      if (w > 24) {
         this.text(g, text, x + 21, BAR_Y + 11, on || over ? FluffyScreen.TEXT : FluffyScreen.TEXT_DIM);
      }
      this.hit(x, BAR_Y + 4, w, 20, run);
      return x + w + 2;
   }

   private void drawBar(GuiGraphicsExtractor g) {
      HudConfig c = HudConfig.get();
      int title = 24 + Fonts.titleWidth(this.font, "Edit GUI", 1.1F) + 8;
      int done = this.buttonW("Done", null) + 6;
      if (this.barW == 0) {
         this.barW = title + 200; // measured from the second frame on
      }
      this.barX = (this.width - this.barW) / 2;
      this.panel(g, this.barX, BAR_Y, this.barW, BAR_H);
      PixelIcons.CAT.draw(g, this.barX + 8, BAR_Y + 9, Theme.accent());
      Fonts.title(g, this.font, "Edit GUI", this.barX + 25, BAR_Y + 10, 1.1F, FluffyScreen.TEXT);
      int bx = this.barX + title;
      bx = this.barButton(g, bx, PixelIcons.LAYOUT, "HUDs", this.list, () -> {
         this.list = !this.list;
         this.selected = null;
      });
      bx = this.barButton(g, bx, PixelIcons.ALL, "Grid", c.editorGrid, () -> c.editorGrid = !c.editorGrid);
      bx = this.barButton(g, bx, PixelIcons.PIN, "Snap", c.editorSnap, () -> c.editorSnap = !c.editorSnap);
      this.icon(g, bx + 1, BAR_Y + 5, Ui.ICON, PixelIcons.UNDO, "Put every HUD back", false, () ->
         this.confirm("Put every HUD back?", "All HUDs you see here go back to their first place and size.", "Put back", () -> {
            for (Movable m : HudLayout.all()) {
               if (!hidden(m)) {
                  m.reset();
               }
            }
         }));
      bx += Ui.ICON + 5;
      this.button(g, bx, BAR_Y + 5, done, 18, "Done", null, true, this::onClose);
      this.barW = bx + done + 5 - this.barX;
   }

   private int listX;
   private int listY;
   private int listW;
   private int listH;

   private void drawList(GuiGraphicsExtractor g) {
      this.listW = Math.min(270, this.width - 16);
      this.listX = (this.width - this.listW) / 2;
      this.listY = BAR_Y + BAR_H + 6;
      String q = query.trim().toLowerCase(Locale.ROOT);
      List<Entry> shown = this.entries.stream().filter(e -> q.isEmpty() || e.name.toLowerCase(Locale.ROOT).contains(q) || e.category.toLowerCase(Locale.ROOT).contains(q)).toList();
      int rows = (Math.max(1, shown.size()) + 1) / 2;
      int max = this.height - this.listY - 24 - 40;
      int vh = Math.max(28, Math.min(rows * 30 - 3, max));
      this.listH = 8 + 20 + 7 + vh + 8;
      this.panel(g, this.listX, this.listY, this.listW, this.listH);
      int ix = this.listX + 8;
      int iw = this.listW - 16;
      int on = this.buttonW("All on", null);
      int off = this.buttonW("All off", null);
      this.searchField(g, this.search, ix, this.listY + 8, iw - on - off - 8, 20);
      this.button(g, ix + iw - on - off - 4, this.listY + 8, on, 20, "All on", null, false, () -> shown.forEach(e -> show(e, true)));
      this.button(g, ix + iw - off, this.listY + 8, off, 20, "All off", null, false, () -> shown.forEach(e -> show(e, false)));
      int top = this.listY + 35;
      this.pointed = null;
      if (shown.isEmpty()) {
         this.centerText(g, this.entries.isEmpty() ? "No HUDs yet: turn on a module that shows one" : "No HUD is called that", ix, top + 10, iw, FluffyScreen.TEXT_DIM);
         return;
      }
      int tw = (iw - 4) / 2;
      int ty = this.beginScroll(g, this.scroll, ix, top, iw, vh);
      for (int i = 0; i < shown.size(); i++) {
         Entry e = shown.get(i);
         int ex = ix + i % 2 * (tw + 4);
         int ey = ty + i / 2 * 30;
         if (ey + 27 < top || ey > top + vh) {
            continue;
         }
         boolean vis = !HudConfig.get().editorHidden(e.key);
         boolean over = this.over(ex, ey, tw, 27);
         if (over) {
            this.pointed = e;
         }
         Draw.roundFill(g, ex, ey, tw, 27, Math.min(Theme.radius(), 6), over ? Theme.cardHover() : vis ? Theme.card() : Theme.side());
         this.fit(g, e.name, ex + 7, ey + 5, tw - 40, vis ? FluffyScreen.TEXT : 0xFFC6BFD6);
         this.fit(g, e.category, ex + 7, ey + 16, tw - 40, FluffyScreen.TEXT_DIM);
         Theme.toggle(g, ex + tw - 7 - Theme.SWITCH_W, ey + 8, this.anim(e.key, vis, 16.0F));
         this.hitAny(ex, ey, tw, 27, b -> {
            if (b == 1) {
               this.openSettings(e.feature);
            } else if (b == 0) {
               show(e, !vis);
            }
         });
      }
      this.endScroll(g, this.scroll, rows * 30 - 3);
   }

   private int inX;
   private int inY;

   private boolean inspecting() {
      return this.selected != null && this.dragging == null && !this.list;
   }

   /** Size, settings, reset and hide for the selected HUD, beside it. */
   private void drawInspector(GuiGraphicsExtractor g) {
      Movable m = this.selected;
      int[] b = this.rect(m);
      if (!this.sizing) {
         int right = b[0] + b[2] + 9;
         this.inX = right + INSPECT_W < this.width - 4 ? right : b[0] - 9 - INSPECT_W >= 4 ? b[0] - 9 - INSPECT_W : Math.max(4, Math.min(this.width - INSPECT_W - 4, b[0]));
         boolean beside = this.inX == right || this.inX == b[0] - 9 - INSPECT_W;
         int want = beside ? b[1] + b[3] / 2 - INSPECT_H / 2 : b[1] + b[3] + 9 + INSPECT_H < this.height - 16 ? b[1] + b[3] + 9 : b[1] - 9 - INSPECT_H;
         this.inY = Math.max(BAR_Y + BAR_H + 6, Math.min(this.height - INSPECT_H - 18, want));
      }
      this.panel(g, this.inX, this.inY, INSPECT_W, INSPECT_H);
      int ix = this.inX + 8;
      int iw = INSPECT_W - 16;
      Fonts.title(g, this.font, FluffyScreen.fit(this.font, Draw.title(m.name()), iw - 18), ix, this.inY + 9, 1.0F, FluffyScreen.TEXT);
      this.icon(g, this.inX + INSPECT_W - 20, this.inY + 4, 16, PixelIcons.X, null, false, () -> this.selected = null);
      int sy = this.inY + 23;
      this.slider(g, ix, sy, iw, "Size", Math.round(m.scale() * 100) + "%", 0.5, 3.0, 0.05, m::scale, v -> {
         this.sizing = true;
         int[] now = this.rect(m);
         this.resize(m, (float)v, now[0], now[1]);
      });
      int by = this.inY + INSPECT_H - 24;
      Feature f = HudLayout.owner(m);
      // Each button as wide as its word, plus an equal share of what's left.
      int n = f != null ? 3 : 2;
      int sw = f != null ? Fonts.width(this.font, "Settings") : 0;
      int rw = Fonts.width(this.font, "Reset");
      int hw = Fonts.width(this.font, "Hide");
      int share = (iw - 4 * (n - 1) - sw - rw - hw) / n;
      int bx = ix;
      if (f != null) {
         this.button(g, bx, by, sw + share, 17, "Settings", null, false, () -> this.openSettings(f));
         bx += sw + share + 4;
      }
      this.button(g, bx, by, rw + share, 17, "Reset", null, false, m::reset);
      bx += rw + share + 4;
      this.button(g, bx, by, ix + iw - bx, 17, "Hide", null, false, () -> {
         HudConfig.get().toggleEditorHidden(f != null ? f.id : "el:" + m.name());
         this.selected = null;
      });
   }

   /** The size slider is held: the panel stays where it is until it's let go. */
   private boolean sizing;

   private void resize(Movable m, float scale, int x, int y) {
      int w = Math.round(m.baseWidth() * scale);
      int h = Math.round(m.baseHeight() * scale);
      m.set(Math.max(0, Math.min(this.width - w, x)), Math.max(0, Math.min(this.height - h, y)), scale, this.width, this.height);
   }

   /** Saves every element's spot and opens a module's settings, coming back here after. */
   private void openSettings(Feature f) {
      Screen s = f == null ? null : f.createSettingsScreen(this);
      if (s != null) {
         this.minecraft.gui.setScreen(s);
      }
   }

   // ---- input

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
      if (super.mouseClicked(e, doubleClick)) {
         return true;
      }
      Movable m = this.at(e.x(), e.y());
      int button = Keys.button(e);
      if (m == null) {
         this.selected = null;
         this.list = false;
         return false;
      }
      if (button == 1) {
         m.reset();
      } else if (button == 0 && doubleClick && HudLayout.owner(m) != null) {
         this.openSettings(HudLayout.owner(m));
      } else if (button == 0) {
         this.list = false;
         this.selected = m;
         this.dragging = m;
         this.grabX = e.x() - m.x(this.width, this.height);
         this.grabY = e.y() - m.y(this.width, this.height);
      }
      return true;
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
      if (this.dragging == null) {
         return super.mouseDragged(e, dx, dy);
      }
      Movable m = this.dragging;
      int[] b = this.rect(m);
      double rx = Math.max(0, Math.min(this.width - b[2], e.x() - this.grabX));
      double ry = Math.max(0, Math.min(this.height - b[3], e.y() - this.grabY));
      this.guideX = Double.NaN;
      this.guideY = Double.NaN;
      if (HudConfig.get().editorSnap && (e.modifiers() & GLFW.GLFW_MOD_SHIFT) == 0) {
         // Lines to snap to: screen centre, plus the left/centre/right (top/middle/bottom) of every other element.
         List<Double> xs = new ArrayList<>();
         List<Double> ys = new ArrayList<>();
         xs.add(this.width / 2.0);
         ys.add(this.height / 2.0);
         for (Movable o : this.all) {
            if (o == m || hidden(o)) {
               continue;
            }
            int[] ob = this.rect(o);
            xs.add((double)ob[0]);
            xs.add(ob[0] + ob[2] / 2.0);
            xs.add((double)(ob[0] + ob[2]));
            ys.add((double)ob[1]);
            ys.add(ob[1] + ob[3] / 2.0);
            ys.add((double)(ob[1] + ob[3]));
         }
         double[] sx = snap(rx, b[2], xs, this.width);
         double[] sy = snap(ry, b[3], ys, this.height);
         if (sx != null) {
            rx = sx[0];
            this.guideX = sx[1];
         }
         if (sy != null) {
            ry = sy[0];
            this.guideY = sy[1];
         }
      }
      int x = (int)Math.round(Math.max(0, Math.min(this.width - b[2], rx)));
      int y = (int)Math.round(Math.max(0, Math.min(this.height - b[3], ry)));
      m.set(x, y, m.scale(), this.width, this.height);
      return true;
   }

   /** Closest line within SNAP of the element's start, middle or end: {new start, line}, or null. */
   private static double[] snap(double pos, int size, List<Double> lines, int screen) {
      double[] offs = {0.0, size / 2.0, size};
      double best = SNAP + 0.001;
      double[] out = null;
      for (double line : lines) {
         for (double off : offs) {
            double d = Math.abs(pos + off - line);
            if (d < best && line - off >= 0 && line - off + size <= screen) {
               best = d;
               out = new double[]{line - off, line};
            }
         }
      }
      return out;
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent e) {
      this.dragging = null;
      this.sizing = false;
      this.guideX = Double.NaN;
      this.guideY = Double.NaN;
      return super.mouseReleased(e);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      if (this.dragging == null && (this.popupOpen() || this.overPanels(mx, my))) {
         return super.mouseScrolled(mx, my, sx, sy);
      }
      Movable m = this.dragging != null ? this.dragging : this.at(mx, my);
      if (m == null) {
         return false;
      }
      // Scale around the mouse so the point under the cursor stays put.
      float old = m.scale();
      float next = Math.max(0.5F, Math.min(3.0F, Math.round((old + (float)sy * 0.1F) * 10.0F) / 10.0F));
      double lx = (mx - m.x(this.width, this.height)) / old;
      double ly = (my - m.y(this.width, this.height)) / old;
      m.set((int)Math.round(mx - lx * next), (int)Math.round(my - ly * next), next, this.width, this.height);
      return true;
   }

   @Override
   public boolean keyPressed(KeyEvent e) {
      if (this.list && !this.popupOpen() && e.key() == InputConstants.KEY_ESCAPE) {
         this.list = false;
         this.search.setFocused(false);
         this.setFocused(null);
         return true;
      }
      return super.keyPressed(e);
   }

   @Override
   protected void save() {
      for (Movable m : HudLayout.all()) {
         m.save();
      }
      HudConfig.get().save();
   }

   @Override
   public void onClose() {
      this.minecraft.gui.setScreen(this.parent);
   }
}

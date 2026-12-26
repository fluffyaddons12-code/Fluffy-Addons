package com.fluffyaddons.features.diana;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.HudEditorScreen;
import com.fluffyaddons.core.hud.HudLayout;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.HudSpacing;
import com.fluffyaddons.core.hud.HudStyle;
import com.fluffyaddons.core.hud.PosElement;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.Guard;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

/**
 * The clean box the Diana HUDs (and Worm Farming) share: an optional title, an optional progress bar, then rows
 * with the label on the left and the value on the right. Contents are rebuilt a few times a second, not every frame.
 * With your inventory or chat open, the view badge and the Reset button show up and can be clicked.
 */
public final class PanelHud {
   public static final int LABEL = 0xFFA9A1BA;
   public static final int VALUE = 0xFFF2EEF9;
   public static final int DIM = 0xFF857D99;
   public static final int GOOD = 0xFF5BE584;
   public static final int WARN = 0xFFFFD166;
   private static final int ROW = 10;
   private static final int GAP = 10;
   private static final long REBUILD_MS = 200L;

   public static final class Panel {
      final String title;
      public String badge;
      /** 0-1, or negative for no bar. */
      public double bar = -1.0;
      public String barText = "";
      final List<Object[]> rows = new ArrayList<>();

      /** @param title "" when the rows say it all */
      public Panel(String title) {
         this.title = title;
      }

      public Panel row(String label, String value) {
         return this.row(label, value, null, VALUE);
      }

      public Panel row(String label, String value, String extra) {
         return this.row(label, value, extra, VALUE);
      }

      /** One line: grey label, coloured value and a dim extra after it. */
      public Panel row(String label, String value, String extra, int color) {
         this.rows.add(new Object[]{label, value, extra, color});
         return this;
      }

      public Panel note(String text, int color) {
         this.rows.add(new Object[]{text, null, null, color});
         return this;
      }
   }

   /** Saved positions of every Diana HUD (diana_huds.json). */
   static final class Positions {
      Map<String, HudPos> huds = new HashMap<>();
   }

   private static Positions positions;
   private static final List<PanelHud> ALL = new ArrayList<>();
   private static boolean ready;

   private final String id;
   /** The names of its settings, read every frame. */
   private final String hudKey;
   private final String boxKey;
   private final String opacityKey;
   private final String accentKey;
   private final Feature feature;
   private final HudPos defaults;
   private final Function<Boolean, Panel> build;
   private final BooleanSupplier shown;
   private final int accent;
   private Runnable badgeClick;
   private Runnable resetClick;
   /** The inventory or chat is open, so the view badge can be clicked. It is only drawn then. */
   private boolean open;
   private Panel cached;
   private long cachedAt;
   private int[] cachedSize;
   /** Where the box was drawn last, for clicks and to keep the others clear of it. */
   private int drawnX;
   private int drawnY;
   private int drawnW;
   private int drawnH;
   private long drawnAt;
   /** The spot found when the usual place was full, or null; and which rebuild it was found for. */
   private int[] spot;
   private long spotAt;
   private int[] badgeBox;
   private int[] resetBox;
   /** Asks once more before a reset wipes the numbers. */
   private long confirmUntil;

   private PanelHud(Feature feature, String id, HudPos defaults, int accent, BooleanSupplier shown, Function<Boolean, Panel> build) {
      this.feature = feature;
      this.id = id;
      this.hudKey = id + "Hud";
      this.boxKey = id + "Box";
      this.opacityKey = id + "Opacity";
      this.accentKey = id + "Accent";
      this.defaults = defaults;
      this.accent = accent;
      this.shown = shown;
      this.build = build;
   }

   /**
    * @param x pixels from the left edge, or from the right edge when negative
    * @param y pixels from the top edge
    * @param build gets true for the Edit GUI preview; null hides the HUD.
    */
   public static PanelHud register(Feature feature, String name, String id, int x, int y, int accent, BooleanSupplier shown, Function<Boolean, Panel> build) {
      HudPos def = new HudPos(x < 0 ? 0.8F : 0.01F, 0.01F);
      def.ax = x < 0 ? 2 : 0;
      def.ay = 0;
      def.ox = Math.abs(x);
      def.oy = y;
      def.ew = 140.0F;
      PanelHud h = new PanelHud(feature, id, def, accent, shown, build);
      ALL.add(h);
      HudLayout.register(new PosElement(name, h::pos, def, () -> fit(h.pos(), h.size(h.preview()))[0], () -> fit(h.pos(), h.size(h.preview()))[1],
         g -> h.draw(g, h.preview(), false, -1, -1), PanelHud::savePositions, h::on).asPanel());
      Guard.hudAfter(VanillaHudElements.OVERLAY_MESSAGE, FluffyAddons.id(id), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!h.on() || !h.shown.getAsBoolean() || mc.player == null) return;
         // With the inventory open it is drawn on top of it instead, see below.
         if (mc.gui.screen() instanceof HudEditorScreen || mc.gui.screen() instanceof InventoryScreen) return;
         h.drawPlaced(g, mc.gui.screen() instanceof ChatScreen, -1, -1);
      });
      if (!ready) {
         ready = true;
         ContainerHooks.OVERLAYS.add((s, g, mx, my) -> {
            if (!(s instanceof InventoryScreen)) return;
            for (PanelHud p : ALL) if (p.on() && p.shown.getAsBoolean()) p.drawPlaced(g, true, mx, my);
         });
         ScreenEvents.AFTER_INIT.register((mc, screen, w, height) -> {
            if (!(screen instanceof InventoryScreen) && !(screen instanceof ChatScreen)) return;
            ScreenMouseEvents.allowMouseClick(screen).register((s, e) -> {
               for (PanelHud p : ALL) if (p.on() && p.shown.getAsBoolean() && p.click(e.x(), e.y())) return false;
               return true;
            });
         });
      }
      return h;
   }

   public PanelHud onBadge(Runnable r) {
      this.badgeClick = r;
      return this;
   }

   public PanelHud onReset(Runnable r) {
      this.resetClick = r;
      return this;
   }

   /** Shows changed numbers right away. */
   public void refresh() {
      this.cachedAt = 0L;
   }

   private boolean on() {
      return this.feature.isEnabled() && Opts.b(this.feature.id, this.hudKey, true);
   }

   HudPos pos() {
      if (positions == null) {
         positions = JsonConfig.load("diana_huds", Positions.class, Positions::new);
         if (positions.huds == null) positions.huds = new HashMap<>();
      }
      HudPos p = positions.huds.get(this.id);
      if (p == null) {
         p = new HudPos();
         p.copy(this.defaults);
         positions.huds.put(this.id, p);
      }
      return p;
   }

   private static void savePositions() {
      if (positions != null) JsonConfig.save("diana_huds", positions);
   }

   /** Settings rows every panel has. accent = the default title color, or 0 for a panel without a title. */
   public static void options(OptsScreen s, String id, int accent) {
      s.toggle(id + "Hud", "Show the HUD", true);
      if (accent != 0) s.color(id + "Accent", "Title color", accent);
      s.toggle(id + "Box", "Background", true)
         .slider(id + "Opacity", "Background opacity", 10, 100, 5, 60, v -> Math.round(v) + "%");
   }

   /** A settings row that opens the inventory, where the HUD can be clicked. */
   public static void clickRow(OptsScreen s, String label) {
      s.button(label, "Open inventory", () -> {
         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null) mc.gui.setScreen(new InventoryScreen(mc.player));
      });
   }

   private Panel preview() {
      this.open(false);
      Panel p = this.build.apply(true);
      return p == null ? new Panel("Diana") : p;
   }

   private void open(boolean now) {
      if (this.open == now) return;
      this.open = now;
      this.cachedSize = null;
   }

   /** The view badge, or null while it can't be clicked. */
   private String badge(Panel p) {
      return this.open ? p.badge : null;
   }

   private Panel current() {
      long now = System.currentTimeMillis();
      if (now - this.cachedAt >= REBUILD_MS) {
         this.cachedAt = now;
         try {
            this.cached = this.build.apply(false);
         } catch (RuntimeException e) {
            this.cached = null;
         }
         this.cachedSize = null;
      }
      return this.cached;
   }

   private void drawPlaced(GuiGraphicsExtractor g, boolean clickable, int mx, int my) {
      Panel p = this.current();
      this.open(clickable && this.badgeClick != null);
      this.badgeBox = null;
      this.resetBox = null;
      if (p == null) return;
      Minecraft mc = Minecraft.getInstance();
      HudPos pos = this.pos();
      int w = mc.getWindow().getGuiScaledWidth();
      int h = mc.getWindow().getGuiScaledHeight();
      int[] sz = fit(pos, this.sizeOf(p));
      this.drawnX = pos.x(w);
      this.drawnY = pos.y(h);
      this.drawnW = Math.round(sz[0] * pos.scale);
      this.drawnH = Math.round(sz[1] * pos.scale);
      if (this.unmoved(pos)) {
         this.stepAside(w, h);
         // The default place is for a box of usual size on a usual screen.
         this.drawnX = Math.max(0, Math.min(this.drawnX, w - this.drawnW - 4));
         this.drawnY = Math.max(0, Math.min(this.drawnY, h - this.drawnH - 4));
      }
      this.drawnAt = System.currentTimeMillis();
      int x = this.drawnX;
      int y = this.drawnY;
      g.pose().pushMatrix();
      g.pose().translate(x, y);
      g.pose().scale(pos.scale, pos.scale);
      this.draw(g, p, clickable, mx < 0 ? -1 : (int)((mx - x) / pos.scale), my < 0 ? -1 : (int)((my - y) / pos.scale));
      g.pose().popMatrix();
   }

   private boolean unmoved(HudPos p) {
      HudPos d = this.defaults;
      return p.ax == d.ax && p.ay == d.ay && p.ox == d.ox && p.oy == d.oy && p.scale == d.scale;
   }

   /** A box nobody has moved yet makes room for the ones above and left of it, however big they get. */
   private void stepAside(int w, int h) {
      if (this.defaults.ax != 0) return;
      for (int round = 0; round < 3; round++) {
         for (PanelHud o : ALL) {
            if (o.spot != null || o.defaults.ax != 0 || !this.covers(o)) continue;
            if (o.defaults.ox < this.defaults.ox) {
               this.drawnX = o.drawnX + o.drawnW + 4;
            } else if (o.defaults.ox == this.defaults.ox && o.defaults.oy < this.defaults.oy) {
               this.drawnY = o.drawnY + o.drawnH + 4;
            }
         }
      }
      boolean full = this.drawnX + this.drawnW > w || this.drawnY + this.drawnH > h;
      for (PanelHud o : ALL) full |= o.defaults.ax != 0 && this.covers(o);
      if (!full) {
         this.spot = null;
         return;
      }
      // No room left there: take the nearest free spot. It is looked for again only when the box is rebuilt.
      if (this.spot == null || this.spotAt != this.cachedAt) {
         this.spotAt = this.cachedAt;
         this.spot = this.freeSpot(w, h);
      }
      this.drawnX = this.spot[0];
      this.drawnY = this.spot[1];
   }

   /** The free spot nearest to where the box would be, next to or under another box; the bottom right corner when there is none. */
   private int[] freeSpot(int w, int h) {
      int fromX = this.drawnX;
      int fromY = this.drawnY;
      List<PanelHud> others = new ArrayList<>();
      int me = ALL.indexOf(this);
      long now = System.currentTimeMillis();
      for (int i = 0; i < ALL.size(); i++) {
         PanelHud o = ALL.get(i);
         // Boxes without a place of their own give way to the ones before them, so two never chase each other.
         if (i != me && now - o.drawnAt < 250L && (o.spot == null || i < me)) others.add(o);
      }
      int[] best = null;
      boolean bestClear = false;
      int far = Integer.MAX_VALUE;
      for (PanelHud a : others) {
         for (int c = 0; c < others.size() + 2; c++) {
            for (int side = 0; side < 2; side++) {
               PanelHud b = c < others.size() ? others.get(c) : null;
               int x = side == 0 ? a.drawnX + a.drawnW + 4 : a.drawnX;
               int y = b != null ? b.drawnY + b.drawnH + 4 : c == others.size() ? 8 : a.drawnY;
               int d = Math.abs(x - fromX) + Math.abs(y - fromY);
               if (bestClear && d >= far || x + this.drawnW > w || y + this.drawnH > h) continue;
               this.drawnX = x;
               this.drawnY = y;
               boolean free = true;
               for (PanelHud o : others) free &= !this.covers(o);
               if (!free) continue;
               // A spot that covers none of the other HUDs either beats a nearer one that does.
               boolean clear = !HudSpacing.covered(this.feature, x, y, this.drawnW, this.drawnH);
               if (clear && !bestClear || clear == bestClear && d < far) {
                  best = new int[]{x, y};
                  bestClear = clear;
                  far = d;
               }
            }
         }
      }
      return best != null ? best : new int[]{w - this.drawnW - 4, h - this.drawnH - 4};
   }

   /** Whether the two boxes are on screen and closer than two pixels. */
   private boolean covers(PanelHud o) {
      return o != this && System.currentTimeMillis() - o.drawnAt < 250L
         && this.drawnX < o.drawnX + o.drawnW + 2 && o.drawnX < this.drawnX + this.drawnW + 2
         && this.drawnY < o.drawnY + o.drawnH + 2 && o.drawnY < this.drawnY + this.drawnH + 2;
   }

   private boolean click(double mx, double my) {
      HudPos pos = this.pos();
      double x = (mx - this.drawnX) / pos.scale;
      double y = (my - this.drawnY) / pos.scale;
      if (this.badgeClick != null && in(this.badgeBox, x, y)) {
         this.badgeClick.run();
         this.refresh();
         return true;
      }
      if (this.resetClick != null && in(this.resetBox, x, y)) {
         if (System.currentTimeMillis() < this.confirmUntil) {
            this.confirmUntil = 0L;
            this.resetClick.run();
            this.refresh();
         } else {
            this.confirmUntil = System.currentTimeMillis() + 3000L;
         }
         return true;
      }
      return false;
   }

   private static boolean in(int[] b, double x, double y) {
      return b != null && x >= b[0] && x < b[0] + b[2] && y >= b[1] && y < b[1] + b[3];
   }

   private String resetLabel() {
      return System.currentTimeMillis() < this.confirmUntil ? "Click again to reset" : "Reset";
   }

   /** On the right or bottom edge the box keeps that edge and grows away from it, so it never leaves the screen. */
   private static int[] fit(HudPos pos, int[] sz) {
      if (pos.ax == 2) pos.ew = sz[0] * pos.scale;
      if (pos.ay == 2) pos.eh = sz[1] * pos.scale;
      return sz;
   }

   /** The live panel's size is measured once per rebuild. */
   private int[] sizeOf(Panel p) {
      if (p != this.cached) return this.size(p);
      if (this.cachedSize == null) this.cachedSize = this.size(p);
      return this.cachedSize;
   }

   private int[] size(Panel p) {
      Font f = Minecraft.getInstance().font;
      String badge = this.badge(p);
      boolean head = !p.title.isEmpty() || badge != null;
      int w = Fonts.width(f, p.title) + (badge == null ? 0 : Fonts.width(f, badge) + 14);
      for (Object[] r : p.rows) {
         int rw = Fonts.width(f, (String)r[0]);
         if (r[1] != null) rw += GAP + Fonts.width(f, (String)r[1]);
         if (r[2] != null) rw += 4 + Fonts.width(f, (String)r[2]);
         w = Math.max(w, rw);
      }
      int h = head ? 8 : -2;
      if (p.bar >= 0.0) {
         w = Math.max(w, 60 + Fonts.width(f, p.barText));
         h += ROW + 1;
      }
      h += p.rows.size() * ROW + (p.rows.isEmpty() || !head ? 0 : 3);
      return new int[]{w + HudStyle.padX() * 2, h + HudStyle.padY() * 2};
   }

   private void draw(GuiGraphicsExtractor g, Panel p, boolean clickable, int mx, int my) {
      Font f = Minecraft.getInstance().font;
      int[] sz = this.sizeOf(p);
      String fid = this.feature.id;
      boolean box = Opts.b(fid, this.boxKey, true);
      if (box || HudStyle.themed()) HudStyle.box(g, sz[0], sz[1], box ? Opts.i(fid, this.opacityKey, 60) : 0, box);
      int accent = Palette.argb(Opts.color(fid, this.accentKey, this.accent));
      int px = HudStyle.padX();
      int right = sz[0] - px;
      int y = HudStyle.padY();
      String badge = this.badge(p);
      boolean head = !p.title.isEmpty() || badge != null;
      if (!p.title.isEmpty()) text(g, f, p.title, px, y, accent);
      if (badge != null) {
         int bw = Fonts.width(f, badge) + 6;
         int bx = right - bw;
         this.badgeBox = new int[]{bx, y - 2, bw, 12};
         boolean hover = clickable && in(this.badgeBox, mx, my);
         Draw.roundFill(g, bx, y - 2, bw, 12, 3, hover ? 0x50E4DCFF : 0x24E4DCFF);
         text(g, f, badge, bx + 3, y, hover ? 0xFFFFFFFF : VALUE);
      }
      if (head) y += ROW + 1;
      if (p.bar >= 0.0) {
         int tw = Fonts.width(f, p.barText);
         int bw = right - px - tw - 5;
         Draw.roundFill(g, px, y + 2, bw, 4, 2, 0x28E4DCFF);
         int fill = (int)Math.round(bw * Math.min(1.0, p.bar));
         if (fill > 0) Draw.roundFill(g, px, y + 2, fill, 4, Math.min(2, fill / 2), accent);
         text(g, f, p.barText, right - tw, y, VALUE);
         y += ROW + 1;
      }
      if (head) y += 1;
      for (Object[] r : p.rows) {
         String value = (String)r[1];
         text(g, f, (String)r[0], px, y, value == null ? (int)r[3] : LABEL);
         int end = right;
         if (r[2] != null) {
            String extra = (String)r[2];
            end -= Fonts.width(f, extra);
            text(g, f, extra, end, y, DIM);
            end -= 4;
         }
         if (value != null) text(g, f, value, end - Fonts.width(f, value), y, (int)r[3]);
         y += ROW;
      }
      if (clickable && this.resetClick != null) {
         // Under the box, so it never changes its size.
         String label = this.resetLabel();
         int bw = Fonts.width(f, label) + 8;
         this.resetBox = new int[]{0, sz[1] + 2, bw, 12};
         boolean hover = in(this.resetBox, mx, my);
         Draw.roundFill(g, 0, sz[1] + 2, bw, 12, 3, hover ? 0xE0552233 : com.fluffyaddons.core.ui.Theme.fade(com.fluffyaddons.core.ui.Theme.bg(), 0.9F));
         text(g, f, label, 4, sz[1] + 4, hover ? 0xFFFFFFFF : 0xFFFF7B7B);
      }
   }

   private static void text(GuiGraphicsExtractor g, Font f, String s, int x, int y, int color) {
      if (HudStyle.themed()) HudStyle.text(g, f, s, x, y, color);
      else Fonts.text(g, f, s, x, y, color, true);
   }
}

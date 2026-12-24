package com.fluffyaddons.features.npcfinder;

import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.PixelIcons;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.Ui;
import com.fluffyaddons.core.ui.WindowScreen;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.itemlist.ItemRepo;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.world.phys.Vec3;

/** Every NPC with a known place, closest first, and how the route to them looks. */
final class NpcScreen extends WindowScreen {
   private static final int ROW = 33;
   private static final String ID = NpcFinder.ID;
   private static String query = "";

   private final Scroll scroll = new Scroll();
   private final Scroll options = new Scroll();
   private List<NpcFinder.Npc> all;
   private List<NpcFinder.Npc> shown = List.of();
   private NpcFinder.Npc picked;
   private String island = "";
   private int wait;

   NpcScreen(Screen parent) {
      super("NPC Finder", parent, 500, 310);
   }

   @Override
   protected void init() {
      super.init();
      this.setInitialFocus(this.searchBox("Name of an NPC", query, s -> {
         query = s;
         this.scroll.top();
         this.picked = null;
         this.find();
      }));
      if (!ItemRepo.ready()) {
         ItemRepo.load(false);
      }
      NpcFinder.INSTANCE.load();
      this.find();
   }

   private void find() {
      this.all = NpcFinder.INSTANCE.npcs();
      this.island = NpcFinder.here();
      List<NpcFinder.Npc> out;
      if (query.isBlank()) {
         out = new ArrayList<>(this.all);
         Vec3 me = this.minecraft.player == null ? Vec3.ZERO : this.minecraft.player.position();
         // Sorting stays stable: the other islands keep the names in order.
         out.sort(Comparator.comparingDouble(n -> n.island().equals(this.island) ? n.pos().distanceToSqr(me) : Double.MAX_VALUE));
      } else {
         out = NpcFinder.INSTANCE.matches(query);
      }
      this.shown = out;
      if (this.picked == null || !out.contains(this.picked)) {
         this.picked = out.isEmpty() ? null : out.getFirst();
      }
   }

   private void start() {
      NpcFinder.Npc n = this.picked;
      if (n == null) {
         return;
      }
      NpcFinder.INSTANCE.setEnabled(true);
      // Still off without a license key.
      if (NpcFinder.INSTANCE.isEnabled()) {
         this.minecraft.gui.setScreen(null);
         NpcFinder.INSTANCE.go(n);
      }
   }

   @Override
   protected void draw(GuiGraphicsExtractor g) {
      if (this.all != NpcFinder.INSTANCE.npcs()) {
         this.find();
      } else if (this.all.isEmpty() && ++this.wait % 200 == 0) {
         // The list of items may still be downloading.
         NpcFinder.INSTANCE.load();
      }
      int side = this.w < 420 ? 140 : 164;
      int rx = this.right() - side;
      int lx = this.left();
      int lw = rx - 10 - lx;
      int top = this.top();
      int h = this.bottom() - top;
      NpcFinder.Npc going = NpcFinder.INSTANCE.target();
      if (going != null) {
         h -= 31;
         this.going(g, going, lx, this.bottom() - 25, lw);
      }
      if (this.shown.isEmpty()) {
         String s = !this.all.isEmpty() ? "No NPC with that name" : NpcFinder.INSTANCE.loading() || !ItemRepo.ready() ? "Loading the NPCs..." : "The list couldn't be loaded";
         this.centerText(g, s, lx, top + h / 2 - 4, lw, FluffyScreen.TEXT_DIM);
      }
      int y0 = this.beginScroll(g, this.scroll, lx, top, lw, h);
      Vec3 me = this.minecraft.player == null ? Vec3.ZERO : this.minecraft.player.position();
      for (int i = this.scroll.offset() / ROW; i < this.shown.size() && i * ROW - this.scroll.offset() < h; i++) {
         this.row(g, this.shown.get(i), lx, y0 + i * ROW, lw, me);
      }
      this.endScroll(g, this.scroll, this.shown.size() * ROW - 3);
      this.side(g, rx, top, side);
   }

   private void row(GuiGraphicsExtractor g, NpcFinder.Npc n, int x, int y, int w, Vec3 me) {
      int h = ROW - 3;
      boolean on = n == this.picked;
      int r = Math.min(Theme.radius(), 7);
      Draw.roundFill(g, x, y, w, h, r, on || this.over(x, y, w, h) ? Theme.raised() : Theme.card());
      if (on) {
         Draw.roundOutline(g, x, y, w, h, r, Theme.accent());
      }
      ItemRepo.Entry head = ItemRepo.ready() ? ItemRepo.get(n.id()) : null;
      if (head != null) {
         item(g, head.stack(), x + 7, y + 5, 20);
      } else {
         PixelIcons.PIN.centered(g, x + 7, y + 5, 20, 20, FluffyScreen.TEXT_DIM);
      }
      boolean here = n.island().equals(this.island);
      String far = here ? NpcFinder.blocks(me.distanceTo(n.pos())) + " away" : NpcFinder.hasWarp(n) ? "Warps you there" : "No warp";
      int fw = Fonts.width(this.font, far);
      this.fit(g, n.name(), x + 34, y + 6, w - 42, FluffyScreen.TEXT);
      this.fit(g, NpcFinder.islandName(n.island()), x + 34, y + 17, w - 52 - fw, here ? Ui.OK : FluffyScreen.TEXT_DIM);
      this.rightText(g, far, x + w - 8, y + 17, FluffyScreen.TEXT_DIM);
      this.hit(x, y, w, h, () -> {
         this.picked = n;
         if (this.doubleClick()) {
            this.start();
         }
      });
   }

   private void going(GuiGraphicsExtractor g, NpcFinder.Npc n, int x, int y, int w) {
      Draw.roundFill(g, x, y, w, 25, Math.min(Theme.radius(), 7), Theme.sunken());
      PixelIcons.PIN.draw(g, x + 9, y + 9, FluffyScreen.ACCENT);
      int bw = this.buttonW("Stop", null);
      double left = NpcFinder.INSTANCE.left();
      this.fit(g, "Going to " + n.name() + ", " + (left < 0 ? NpcFinder.islandName(n.island()) : NpcFinder.blocks(left)), x + 23, y + 9, w - 34 - bw, FluffyScreen.TEXT);
      this.button(g, x + w - bw - 4, y + 4, bw, 17, "Stop", null, false, NpcFinder.INSTANCE::stop);
   }

   private void side(GuiGraphicsExtractor g, int x, int y, int w) {
      int foot = this.bottom() - 21;
      this.button(g, x, foot, w, 21, "Show me the way", null, true, this::start);
      int segY = foot - 27;
      this.seg(g, x, segY, w, 20, w < 150 ? new String[]{"Ground", "Straight"} : new String[]{"Follow ground", "Straight"}, Opts.i(ID, "style", 0) == 0 ? 0 : 1, i -> Opts.set(ID, "style", i));
      int h = segY - 7 - y;
      this.card(g, x, y, w, h);
      int ix = x + 10;
      int iw = w - 20;
      int top = this.beginScroll(g, this.options, ix, y + 4, iw + 5, h - 8);
      int cy = top;
      cy = this.option(g, ix, cy, iw, "Warp by itself", "autowarp", true);
      cy = this.option(g, ix, cy, iw, "Travel scrolls", "scrolls", false);
      cy = this.option(g, ix, cy, iw, "Through walls", "walls", true);
      cy = this.option(g, ix, cy, iw, "Name and distance", "label", true);
      cy = this.option(g, ix, cy, iw, "Bar on screen", "bar", true);
      this.fit(g, "Line color", ix, cy + 7, iw - 30, FluffyScreen.TEXT);
      this.color(g, ix + iw - 20, cy + 3, 20, 14, true, () -> Opts.color(ID, "color", 0xFF55FFFF), c -> Opts.setColor(ID, "color", c));
      cy += 22;
      double width = Opts.n(ID, "width", 3);
      this.slider(g, ix, cy, iw, "Line width", width == Math.rint(width) ? String.valueOf((int)width) : String.valueOf(width), 1, 8, 0.5, () -> Opts.n(ID, "width", 3), v -> Opts.set(ID, "width", v));
      cy += 26;
      this.slider(g, ix, cy, iw, "Stop within", NpcFinder.blocks(Opts.n(ID, "arrive", 4)), 2, 10, 1, () -> Opts.n(ID, "arrive", 4), v -> Opts.set(ID, "arrive", v));
      cy += 26;
      this.endScroll(g, this.options, cy - top);
   }

   private int option(GuiGraphicsExtractor g, int x, int y, int w, String name, String key, boolean def) {
      this.toggle(g, x, y, w, name, Opts.b(ID, key, def), b -> Opts.setB(ID, key, b));
      return y + 20;
   }

   @Override
   public boolean keyPressed(KeyEvent e) {
      if (!this.popupOpen() && e.isConfirmation() && !e.isEscape()) {
         this.start();
         return true;
      }
      if (!this.popupOpen() && (e.isUp() || e.isDown()) && !this.shown.isEmpty()) {
         int i = Math.clamp(this.shown.indexOf(this.picked) + (e.isDown() ? 1 : -1), 0, this.shown.size() - 1);
         this.picked = this.shown.get(i);
         this.scroll.show(i * ROW, ROW);
         return true;
      }
      return super.keyPressed(e);
   }
}

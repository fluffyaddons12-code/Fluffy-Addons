package com.fluffyaddons.features.scrolltooltips;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.ContainerHooks;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTextTooltip;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.world.inventory.Slot;
import org.joml.Vector2i;
import org.joml.Vector2ic;

/**
 * Scrollable Tooltips: the mouse wheel moves any tooltip up and down, or left and right with Shift held, in any menu.
 * While the hide key is held the tooltip stays put and the wheel hides its lines from the top instead.
 * Idea from the Scrollable Tooltips mod (modrinth.com/mod/scrollabletips); written from scratch, no code copied.
 */
public final class ScrollableTooltips extends Feature {
   public static final ScrollableTooltips INSTANCE = new ScrollableTooltips();
   /** Gap kept between the tooltip and the screen edge (covers the frame drawn around the content). */
   private static final int MARGIN = 4;
   /** A tooltip not drawn for this long (ms) is gone. */
   private static final long STALE = 500;

   public static final class Config {
      /** Pixels moved per wheel notch. */
      public int speed = 12;
      public boolean invert = false;
      public boolean smooth = true;
      /** Hold to hide the lines scrolled past instead of moving the tooltip; -1 = none. */
      public int hideKey = InputConstants.KEY_LALT;
   }

   private static Config config;
   /** Target scroll in px up from vanilla's place, and the eased value actually drawn. */
   private double target;
   private double shown;
   /** The same sideways, in px left from vanilla's place. */
   private double targetX;
   private double shownX;
   private int minX;
   private int maxX;
   private long lastFrame;
   /** The tooltip the scroll belongs to (hovered slot, if any, and first line); another one resets it. */
   private Slot slot;
   private String title = "";
   /** Lines scrolled away from the top (fractions add up), their height, and how many the tooltip has in all. */
   private double hidden;
   private int hiddenHeight;
   private int lineCount;
   /** How far the last tooltip could scroll, whether it was taller than the screen, and when it was drawn. */
   private int minScroll;
   private int maxScroll;
   private boolean oversized;
   private long drawnAt;

   private ScrollableTooltips() {
      super("scrolltooltips", "Scrollable Tooltips", "Move any tooltip with the mouse wheel (Shift: sideways), or hold a key to scroll its lines away", Category.INVENTORY, false);
   }

   @Override
   public String icon() {
      return "↕";
   }

   @Override
   public int iconColor() {
      return 0xFFA8C8FF;
   }

   static Config c() {
      if (config == null) {
         config = JsonConfig.load("scrolltooltips", Config.class, Config::new);
      }
      return config;
   }

   @Override
   public void init() {
      c();
      ContainerHooks.CLOSE.add(this::reset);
   }

   @Override
   protected void onToggle(boolean enabled) {
      this.reset();
   }

   private void reset() {
      this.target = 0;
      this.shown = 0;
      this.targetX = 0;
      this.shownX = 0;
      this.minX = 0;
      this.maxX = 0;
      this.slot = null;
      this.title = "";
      this.hidden = 0;
      this.hiddenHeight = 0;
      this.minScroll = 0;
      this.maxScroll = 0;
      this.oversized = false;
      this.drawnAt = 0;
   }

   /**
    * The wheel moved with a menu open. Asked twice: before the menu hears of it, when only a tooltip taller than the
    * screen, a held hide key or Shift takes it, and again if the menu had no use for it, when any tooltip does. So lists and
    * pages keep scrolling. True if a tooltip took it.
    */
   public static boolean wheel(double amountX, double amountY, boolean unused) {
      ScrollableTooltips t = INSTANCE;
      boolean shift = InputConstants.isKeyDown(InputConstants.KEY_LSHIFT) || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
      // Some systems turn Shift + wheel into a sideways wheel themselves.
      double amount = shift && amountY == 0 ? amountX : amountY;
      if (amount == 0 || !t.isEnabled() || System.currentTimeMillis() - t.drawnAt > STALE) {
         return false;
      }
      boolean hide = c().hideKey > 0 && InputConstants.isKeyDown(c().hideKey);
      if (!unused && !hide && !shift && !t.oversized) {
         return false;
      }
      Options o = Minecraft.getInstance().options;
      double notches = (o.discreteMouseScroll().get() ? Math.signum(amount) : amount) * o.mouseWheelSensitivity().get();
      if (c().invert) {
         notches = -notches;
      }
      if (hide) {
         t.hidden = Math.clamp(t.hidden - notches * Math.max(1.0, c().speed / 12.0), 0.0, Math.max(0, t.lineCount - 1));
      } else if (shift) {
         t.targetX = Math.clamp(t.targetX - notches * c().speed, t.minX, t.maxX);
      } else {
         t.target = Math.clamp(t.target - notches * c().speed, t.minScroll, t.maxScroll);
      }
      return true;
   }

   /** The lines to draw for a tooltip: all of them, or without the ones scrolled away. Runs before position(). */
   public static List<ClientTooltipComponent> lines(Font font, List<ClientTooltipComponent> all) {
      Screen screen = Minecraft.getInstance().gui.screen();
      ScrollableTooltips t = INSTANCE;
      t.hiddenHeight = 0;
      if (screen == null || all.isEmpty()) {
         return all;
      }
      long now = System.currentTimeMillis();
      Slot h = screen instanceof AbstractContainerScreen<?> s ? ContainerHooks.hovered(s) : null;
      // SkyBlock menus resend their items every second or so; the first line stays the same, so keep the scroll.
      String title = title(all);
      if (h != t.slot || !title.equals(t.title) || now - t.drawnAt > STALE) {
         t.slot = h;
         t.title = title;
         t.target = 0;
         t.shown = 0;
         t.targetX = 0;
         t.shownX = 0;
         t.hidden = 0;
      }
      t.lineCount = all.size();
      int skip = Math.min((int)t.hidden, all.size() - 1);
      if (skip <= 0) {
         return all;
      }
      for (int i = 0; i < skip; i++) {
         t.hiddenHeight += all.get(i).getHeight(font);
      }
      return all.subList(skip, all.size());
   }

   /** Where to draw a tooltip instead of vanilla's place, which is worked out as if no lines were hidden. */
   public static Vector2ic position(ClientTooltipPositioner vanilla, int sw, int sh, int mx, int my, int tw, int th) {
      ScrollableTooltips t = INSTANCE;
      Vector2ic at = vanilla.positionTooltip(sw, sh, mx, my, tw, th + t.hiddenHeight);
      if (Minecraft.getInstance().gui.screen() == null) {
         return at;
      }
      long now = System.currentTimeMillis();
      boolean tall = th + t.hiddenHeight + MARGIN * 2 > sh;
      int base = tall ? MARGIN : at.y();
      // Between its bottom on the lower screen edge and its top on the upper one.
      int low = base + th + MARGIN - sh;
      int high = base - MARGIN;
      t.oversized = th + MARGIN * 2 > sh;
      t.minScroll = Math.min(0, Math.min(low, high));
      t.maxScroll = Math.max(0, Math.max(low, high));
      t.target = Math.clamp(t.target, t.minScroll, t.maxScroll);
      int right = at.x() + tw + MARGIN - sw;
      int left = at.x() - MARGIN;
      t.minX = Math.min(0, Math.min(right, left));
      t.maxX = Math.max(0, Math.max(right, left));
      t.targetX = Math.clamp(t.targetX, t.minX, t.maxX);
      if (c().smooth) {
         double dt = Math.min(100, now - t.lastFrame) / 1000.0;
         double k = 1 - Math.exp(-dt * 18);
         t.shown = ease(t.shown, t.target, k);
         t.shownX = ease(t.shownX, t.targetX, k);
      } else {
         t.shown = t.target;
         t.shownX = t.targetX;
      }
      t.lastFrame = now;
      t.drawnAt = now;
      return t.shown == 0 && t.shownX == 0 && !tall ? at : new Vector2i(at.x() - (int)Math.round(t.shownX), base - (int)Math.round(t.shown));
   }

   private static double ease(double from, double to, double k) {
      double v = from + (to - from) * k;
      return Math.abs(to - v) < 0.5 ? to : v;
   }

   /** The first line without its colours: names with moving colours are still the same item. */
   private static String title(List<ClientTooltipComponent> lines) {
      if (lines.isEmpty() || !(lines.getFirst() instanceof ClientTextTooltip line)) {
         return "";
      }
      StringBuilder sb = new StringBuilder();
      line.text.accept((i, style, cp) -> {
         sb.appendCodePoint(cp);
         return true;
      });
      return sb.toString();
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new FluffyScreen("Scrollable Tooltips", parent) {
         @Override
         protected void buildRows() {
            Config c = c();
            this.rows.add(new Toggle("Enabled", ScrollableTooltips.INSTANCE::isEnabled, ScrollableTooltips.INSTANCE::setEnabled));
            this.rows.add(new Slider("Scroll speed", 4.0, 40.0, 2.0, () -> c.speed, v -> c.speed = (int)Math.round(v), v -> Math.round(v) + " px"));
            this.rows.add(new Toggle("Smooth scrolling", () -> c.smooth, v -> c.smooth = v));
            this.rows.add(new Toggle("Invert scroll direction", () -> c.invert, v -> c.invert = v));
            this.rows.add(new KeyCapture("Hold to hide scrolled lines", () -> c.hideKey, v -> c.hideKey = v));
         }

         @Override
         protected boolean canReset() {
            return true;
         }

         @Override
         protected boolean reset() {
            JsonConfig.assign(c(), new Config());
            this.rebuild();
            return true;
         }

         @Override
         protected void save() {
            JsonConfig.save("scrolltooltips", c());
         }
      };
   }
}

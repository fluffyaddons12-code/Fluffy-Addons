package com.fluffyaddons.features.scrolltooltips;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.ContainerHooks;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTextTooltip;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.world.inventory.Slot;
import org.joml.Vector2i;
import org.joml.Vector2ic;

/**
 * Scrollable Tooltips: tooltips taller than the screen can be scrolled with the mouse wheel, in any menu.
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
   }

   private static Config config;
   /** Target scroll in px from the top, and the eased value actually drawn. */
   private double target;
   private double shown;
   private long lastFrame;
   /** The tooltip the scroll belongs to (hovered slot, if any, and first line); another one resets it. */
   private Slot slot;
   private String title = "";
   /** How far the last oversized tooltip could scroll, and when it was drawn. */
   private int maxScroll;
   private long drawnAt;

   private ScrollableTooltips() {
      super("scrolltooltips", "Scrollable Tooltips", "Scroll tooltips that are taller than the screen with the mouse wheel, in every menu", Category.MISC, false);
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
      this.slot = null;
      this.title = "";
      this.maxScroll = 0;
   }

   /**
    * The wheel moved with a menu open, before the menu itself hears of it (so the tooltip wins over Storage Overlay,
    * the Item List and the like). True if a tooltip taller than the screen took it.
    */
   public static boolean wheel(double amount) {
      ScrollableTooltips t = INSTANCE;
      if (amount == 0 || !t.isEnabled() || t.maxScroll <= 0 || System.currentTimeMillis() - t.drawnAt > STALE) {
         return false;
      }
      Options o = Minecraft.getInstance().options;
      double notches = (o.discreteMouseScroll().get() ? Math.signum(amount) : amount) * o.mouseWheelSensitivity().get();
      t.target = Math.clamp(t.target - (c().invert ? -notches : notches) * c().speed, 0.0, t.maxScroll);
      return true;
   }

   /** Called for every tooltip drawn, in any menu, with vanilla's chosen position. Returns where to draw it instead. */
   public static Vector2ic position(Vector2ic vanilla, int screenHeight, int tooltipHeight, List<ClientTooltipComponent> lines) {
      int max = tooltipHeight + MARGIN * 2 - screenHeight;
      Screen screen = Minecraft.getInstance().gui.screen();
      if (max <= 0 || screen == null) {
         return vanilla;
      }
      ScrollableTooltips t = INSTANCE;
      long now = System.currentTimeMillis();
      Slot h = screen instanceof AbstractContainerScreen<?> s ? ContainerHooks.hovered(s) : null;
      // SkyBlock menus resend their items every second or so; the first line stays the same, so keep the scroll.
      String title = title(lines);
      if (h != t.slot || !title.equals(t.title) || now - t.drawnAt > STALE) {
         t.slot = h;
         t.title = title;
         t.target = 0;
         t.shown = 0;
      }
      t.maxScroll = max;
      t.target = Math.clamp(t.target, 0.0, max);
      if (c().smooth) {
         double dt = Math.min(100, now - t.lastFrame) / 1000.0;
         t.shown += (t.target - t.shown) * (1 - Math.exp(-dt * 18));
         if (Math.abs(t.target - t.shown) < 0.5) {
            t.shown = t.target;
         }
      } else {
         t.shown = t.target;
      }
      t.lastFrame = now;
      t.drawnAt = now;
      return new Vector2i(vanilla.x(), MARGIN - (int)Math.round(t.shown));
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

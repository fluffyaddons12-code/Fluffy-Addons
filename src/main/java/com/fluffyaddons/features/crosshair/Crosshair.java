package com.fluffyaddons.features.crosshair;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.Palette;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;

/** Custom Crosshair: your own shape, size and colour instead of Minecraft's plus sign, or one you draw yourself. */
public final class Crosshair extends Feature {
   public static final Crosshair INSTANCE = new Crosshair();
   static final String[] SHAPES = {"Cross", "Dot", "Circle", "T", "X", "Square", "Arrow", "Draw your own"};
   static final int CROSS = 0;
   static final int DOT = 1;
   static final int CIRCLE = 2;
   static final int T = 3;
   static final int X = 4;
   static final int SQUARE = 5;
   static final int ARROW = 6;
   static final int DRAWN = 7;
   /** The drawing is this many squares wide and tall; odd, so it has a middle square. */
   static final int GRID = 15;

   private final CrosshairShape shape = new CrosshairShape();
   private float spread;
   private long lastFrame;

   private Crosshair() {
      super("crosshair", "Custom Crosshair", "Pick a crosshair shape, size and color, or draw your own", Category.VISUAL, false);
   }

   /** Settings (config/fluffyaddons/crosshair.json). Sizes are in GUI pixels. */
   static final class Cfg {
      private static Cfg instance;
      int shape = CROSS;
      int color = 15;
      double opacity = 1.0;
      double length = 4.0;
      double thickness = 1.0;
      double gap = 2.0;
      boolean dot = false;
      double dotSize = 1.0;
      boolean outline = true;
      int outlineColor = 0;
      double outlineSize = 0.5;
      boolean invert = false;
      boolean mobColor = false;
      int mobColorPick = 12;
      boolean moveSpread = false;
      boolean thirdPerson = false;
      double cell = 1.0;
      /** One number per row of the drawing, bit 0 = leftmost square. */
      int[] drawing = plus();

      static Cfg get() {
         if (instance == null) {
            instance = JsonConfig.load("crosshair", Cfg.class, Cfg::new);
            if (instance.drawing == null || instance.drawing.length != GRID) instance.drawing = plus();
         }
         return instance;
      }

      static void reset() {
         instance = new Cfg();
      }

      void save() {
         JsonConfig.save("crosshair", this);
      }

      /** A plus with a hole in the middle, to start drawing from. */
      private static int[] plus() {
         int[] d = new int[GRID];
         int mid = GRID / 2;
         for (int i = 2; i <= 4; i++) {
            d[mid - i] = d[mid + i] = 1 << mid;
            d[mid] |= 1 << mid - i | 1 << mid + i;
         }
         return d;
      }
   }

   @Override
   public String icon() {
      return "⌖";
   }

   @Override
   public void init() {
   }

   /** Whether the crosshair also shows in third person. */
   public static boolean inThirdPerson() {
      return INSTANCE.isEnabled() && Cfg.get().thirdPerson;
   }

   /** Draws in place of the vanilla crosshair; false = off, so vanilla draws its own. */
   public static boolean draw(GuiGraphicsExtractor g) {
      if (!INSTANCE.isEnabled()) return false;
      Minecraft mc = Minecraft.getInstance();
      Cfg c = Cfg.get();
      int color = c.mobColor && mc.crosshairPickEntity instanceof LivingEntity e && e.isAlive() && !(e instanceof ArmorStand) ? c.mobColorPick : c.color;
      INSTANCE.shape.draw(g, c, mc.getWindow().getWidth() / 2.0F, mc.getWindow().getHeight() / 2.0F, c.moveSpread ? INSTANCE.spread(mc) : 0.0F, Palette.rgb(color));
      return true;
   }

   /** Extra gap while you move, eased so it opens and closes smoothly. */
   private float spread(Minecraft mc) {
      long now = System.nanoTime();
      float dt = Math.min(0.1F, (now - this.lastFrame) / 1.0E9F);
      this.lastFrame = now;
      float target = 0.0F;
      if (mc.player != null) {
         Vec3 v = mc.player.getDeltaMovement();
         target = Math.min(4.0F, (float)Math.sqrt(v.x * v.x + v.z * v.z) * 16.0F + (mc.player.onGround() ? 0.0F : 1.0F));
      }
      this.spread += (target - this.spread) * (1.0F - (float)Math.exp(-14.0F * dt));
      return this.spread;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new CrosshairScreen(parent);
   }
}

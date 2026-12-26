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
   static final String[] SHAPES = {"Cross", "Dot", "Circle", "T", "X", "Square", "Arrow", "Draw your own",
      "Diamond", "Triangle", "Hexagon", "Octagon", "Corners", "Brackets", "Arcs", "Split ring", "Double ring", "Scope",
      "Star", "Y", "Chevrons", "Side lines", "Four dots", "Heart", "Paw", "Cat", "Sparkle", "Skull", "Smiley"};
   static final int CROSS = 0;
   static final int DOT = 1;
   static final int CIRCLE = 2;
   static final int T = 3;
   static final int X = 4;
   static final int SQUARE = 5;
   static final int ARROW = 6;
   static final int DRAWN = 7;
   // New shapes go on the end: the number is what the settings file keeps.
   static final int DIAMOND = 8;
   static final int TRIANGLE = 9;
   static final int HEXAGON = 10;
   static final int OCTAGON = 11;
   static final int CORNERS = 12;
   static final int BRACKETS = 13;
   static final int ARCS = 14;
   static final int SPLIT_RING = 15;
   static final int DOUBLE_RING = 16;
   static final int SCOPE = 17;
   static final int STAR = 18;
   static final int Y = 19;
   static final int CHEVRONS = 20;
   static final int SIDE_LINES = 21;
   static final int FOUR_DOTS = 22;
   /** From here on the shapes are little pictures (CrosshairShape.ART), which only have a size. */
   static final int HEART = 23;

   /** Whether the Gap setting does something for this shape. */
   static boolean hasGap(int shape) {
      return shape == CROSS || shape == T || shape == X || shape >= STAR && shape <= FOUR_DOTS;
   }
   /** The drawing is this many squares wide and tall; odd, so it has a middle square. */
   static final int GRID = 15;

   /** Whether "Filled in" does something for this shape. */
   static boolean canFill(int shape) {
      return shape == CIRCLE || shape == SQUARE || shape >= DIAMOND && shape <= OCTAGON || shape >= HEART;
   }

   /** The color to draw with: the picked one, or one going round the rainbow. */
   static int color(Cfg c, int picked) {
      if (!c.rainbow) return Palette.rgb(picked);
      return java.awt.Color.HSBtoRGB((float)(System.nanoTime() / 4.0E9 * c.rainbowSpeed % 1.0), 0.85F, 1.0F) & 0xFFFFFF;
   }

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
      /** Closed shapes can be filled; pictures can be hollowed, so both start the way they always looked. */
      boolean filled = false;
      boolean hollow = false;
      double fillOpacity = 1.0;
      double rotation = 0.0;
      double width = 1.0;
      double height = 1.0;
      /** Turns per second, 0 = still. */
      double spin = 0.0;
      boolean rainbow = false;
      double rainbowSpeed = 1.0;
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
      boolean onMob = c.mobColor && mc.crosshairPickEntity instanceof LivingEntity e && e.isAlive() && !(e instanceof ArmorStand);
      int color = onMob ? Palette.rgb(c.mobColorPick) : color(c, c.color);
      INSTANCE.shape.draw(g, c, mc.getWindow().getWidth() / 2.0F, mc.getWindow().getHeight() / 2.0F, c.moveSpread ? INSTANCE.spread(mc) : 0.0F, color);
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

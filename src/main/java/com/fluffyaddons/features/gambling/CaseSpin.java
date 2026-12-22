package com.fluffyaddons.features.gambling;

import com.fluffyaddons.core.util.ModSounds;
import com.fluffyaddons.features.gambling.FxBatch.Shape;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Supplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.TextColor;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * CS-style case opening. A crate shakes and bursts open, its strip of cards races past a marker and crawls onto the winner,
 * which then flies out of the strip with its name and price. Rarer or more valuable winners get a bigger show.
 */
final class CaseSpin {
   /** What a case looks like: its title, its colour and the block that bursts open. */
   enum Theme {
      DUNGEON("DUNGEON CASE", 0xFF9B6BFF, Items.ENDER_CHEST), KUUDRA("KUUDRA CASE", 0xFFFF8A3D, Items.MAGMA_BLOCK),
      VANGUARD("VANGUARD CASE", 0xFF63D8FF, Items.PACKED_ICE);

      final String title;
      final int color;
      final ItemStack crate;

      Theme(String title, int color, net.minecraft.world.item.Item crate) {
         this.title = "§l" + String.join(" ", title.split(""));
         this.color = color;
         this.crate = new ItemStack(crate);
      }
   }

   /** The crate bursts at OPEN. After landing the winner waits HOLD, then lifts out of the strip and bursts at BURST. */
   private static final long OPEN = 480, HOLD = 340, BURST = HOLD + 300, SHOW = 3300;
   private static final java.util.regex.Pattern FMT = java.util.regex.Pattern.compile("§.");
   private final List<ItemStack> items = new ArrayList<>();
   private final int[] cardColors;
   private final Theme theme;
   private final String module;
   private final boolean high;
   private final Random rnd = new Random();
   private final long land;
   private final int winner, travel;
   /** Where the strip ends up, in cards: somewhere on the winner, not always its middle. */
   private final float stop;
   private final int color, heat;
   private final String[] letters;
   private final float[][] shards, sparks, confetti, stars, embers, coins;
   private final FxBatch back = new FxBatch(), front = new FxBatch(), mid = new FxBatch(), over = new FxBatch(), cards = new FxBatch(), rails = new FxBatch(), text = new FxBatch();
   private int lastCard;
   private long lastTick = -1000, lastSound = -1000;
   private int soundStep;
   private double worth;
   private long worthChecked = -1000;
   private String worthText;

   CaseSpin(String module, Theme theme, Supplier<ItemStack> random, ItemStack winner, double seconds, boolean high) {
      this.module = module;
      this.theme = theme;
      this.high = high;
      this.land = OPEN + (long) (seconds * 720);
      this.travel = Mth.clamp((int) (seconds * 10), 20, 80);
      this.winner = this.travel + 12;
      for (int i = 0; i < this.winner + 14; i++) this.items.add(random.get());
      if (winner != null) this.items.set(this.winner, winner);
      this.cardColors = new int[this.items.size()];
      for (int i = 0; i < this.cardColors.length; i++) this.cardColors[i] = rarityColor(this.items.get(i));
      this.stop = this.winner + (this.rnd.nextFloat() - 0.5F) * 0.9F;
      this.lastCard = this.winner - this.travel;
      ItemStack won = this.items.get(this.winner);
      this.color = this.cardColors[this.winner];
      this.letters = Fx.letters(FMT.matcher(won.getHoverName().getString()).replaceAll("").trim());
      this.worth = value(won);
      this.heat = Math.max(rarityHeat(this.color), this.worth >= 50e6 ? 4 : this.worth >= 10e6 ? 3 : this.worth >= 1e6 ? 2 : 0);
      int q = high ? 1 : 0;
      this.shards = Fx.makeSparks(this.rnd, q * 60, () -> this.rnd.nextInt(3) == 0 ? Fx.WHITE : theme.color, 40);
      this.sparks = Fx.makeSparks(this.rnd, q * (50 + this.heat * 35), this::pick, 60);
      this.confetti = Fx.makeConfetti(this.rnd, this.heat >= 3 ? q * 110 : 0, this::pick);
      this.stars = Fx.makeStars(this.rnd, q * (8 + this.heat * 4), this.color);
      this.embers = Fx.makeEmbers(this.rnd, q * (24 + this.heat * 8), () -> this.rnd.nextInt(3) == 0 ? Fx.WHITE : theme.color);
      this.coins = Fx.makeCoins(this.rnd, this.worth >= 50e6 ? q * 90 : this.worth >= 10e6 ? q * 45 : 0);
   }

   private int pick() {
      int k = this.rnd.nextInt(5);
      return k < 3 ? this.color : k == 3 ? Fx.WHITE : Fx.GOLD[this.rnd.nextInt(Fx.GOLD.length)];
   }

   /** Milliseconds from the start until the winner has been shown long enough. */
   long length() {
      return this.land + SHOW + this.heat * 200;
   }

   /** When the winner is known and starts to lift out: where Esc skips to. */
   long revealAt() {
      return this.land + HOLD;
   }

   private static final float RAMP = 0.08F, SLOW = 3F, TOP_SPEED = 1 / (RAMP / 2 + (1 - RAMP) / SLOW);

   /** How far the strip is (0 to 1): a quick start, then slower and slower until it crawls. */
   private static float along(float p) {
      if (p < RAMP) return TOP_SPEED * p * p / (2 * RAMP);
      float q = 1 - (p - RAMP) / (1 - RAMP);
      return TOP_SPEED * (RAMP / 2 + (1 - RAMP) / SLOW * (1 - q * q * q));
   }

   /** Speed for {@link #along}, 1 = fastest. */
   private static float speed(float p) {
      if (p <= 0 || p >= 1) return 0;
      if (p < RAMP) return p / RAMP;
      float q = 1 - (p - RAMP) / (1 - RAMP);
      return q * q;
   }

   private static final String[] TIERS = {"VERY SPECIAL", "SPECIAL", "DIVINE", "MYTHIC", "LEGENDARY", "EPIC", "RARE", "UNCOMMON", "COMMON"};
   private static final int[] TIER_COLS = {0xFF5555, 0xFF5555, 0x55FFFF, 0xFF55FF, 0xFFAA00, 0xAA00AA, 0x5555FF, 0x55FF55, 0xFFFFFF};
   private static final java.util.Map<ItemStack, Integer> CACHE = new java.util.IdentityHashMap<>();

   /** Rarity colour of an item (from its lore's rarity line, else its name colour), cached per stack. */
   static int rarityColor(ItemStack st) {
      Integer c = CACHE.get(st);
      if (c == null) {
         c = 0xFF000000 | findColor(st);
         if (CACHE.size() > 500) CACHE.clear();
         CACHE.put(st, c);
      }
      return c;
   }

   /** What a stack is worth in coins, 0 when it has no price. */
   static double value(ItemStack st) {
      String key = com.fluffyaddons.features.itemvalue.ItemValue.priceKey(st);
      return key == null ? 0 : com.fluffyaddons.features.itemvalue.ItemValue.unitPrice(key, false) * st.getCount();
   }

   /** "1.2M coins" style price of a stack, or null when it has none. */
   static String price(ItemStack st) {
      double v = value(st);
      return v <= 0 ? null : coins(v);
   }

   private static String coins(double v) {
      String n = v >= 1e9 ? String.format(java.util.Locale.ROOT, "%.2fB", v / 1e9) : v >= 1e6 ? String.format(java.util.Locale.ROOT, "%.2fM", v / 1e6)
         : v >= 1e3 ? String.format(java.util.Locale.ROOT, "%.1fK", v / 1e3) : String.valueOf((long) v);
      return n + " coins";
   }

   private static int findColor(ItemStack st) {
      java.util.List<String> lore = com.fluffyaddons.core.util.ItemData.lore(st);
      for (int i = lore.size() - 1; i >= 0 && i >= lore.size() - 3; i--) {
         String l = com.fluffyaddons.core.util.Skyblock.strip(lore.get(i)).trim();
         for (int t = 0; t < TIERS.length; t++) if (l.startsWith(TIERS[t]) || l.contains(" " + TIERS[t])) return TIER_COLS[t];
      }
      TextColor c = st.getHoverName().getStyle().getColor();
      if (c == null && !st.getHoverName().getSiblings().isEmpty()) c = st.getHoverName().getSiblings().get(0).getStyle().getColor();
      if (c != null) return c.getValue();
      String n = st.getHoverName().getString();
      if (n.length() > 1 && n.charAt(0) == '\u00a7') {
         net.minecraft.ChatFormatting f = net.minecraft.ChatFormatting.getByCode(n.charAt(1));
         TextColor tc = f == null ? null : TextColor.fromLegacyFormat(f);
         if (tc != null) return tc.getValue();
      }
      return 0xFFFFFF;
   }

   /** 0 = common or uncommon up to 4 = mythic and above. */
   private static int rarityHeat(int color) {
      return switch (color & 0xFFFFFF) {
         case 0xFFFFFF, 0x55FF55 -> 0;
         case 0x5555FF -> 1;
         case 0xAA00AA -> 2;
         case 0xFFAA00 -> 3;
         default -> 4;
      };
   }

   private void sound(SoundEvent e, float pitch, float volume) {
      ModSounds.play(this.module, e, pitch, volume);
   }

   private void sounds(long t) {
      long r = t - this.land;
      if (this.soundStep == 0) {
         this.soundStep = 1;
         if (t < OPEN) this.sound(SoundEvents.CHEST_LOCKED, 0.8F, 0.7F);
      }
      if (this.soundStep == 1 && t >= OPEN) {
         this.soundStep = 2;
         if (r < 0) {
            this.sound(SoundEvents.CHEST_OPEN, 1.1F, 0.8F);
            this.sound(SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.3F, 0.5F);
         }
      }
      if (this.soundStep == 2 && r >= 0) {
         this.soundStep = 3;
         if (r < HOLD) this.sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F, 1F);
      }
      if (this.soundStep == 3 && r >= BURST) {
         this.soundStep = 4;
         if (this.heat >= 2) this.sound(SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 0.9F, 0.9F);
         this.sound(this.heat >= 3 ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_LEVELUP, 1F, this.heat >= 3 ? 1F : 0.7F);
      }
      if (this.soundStep == 4 && r >= BURST + 450) {
         this.soundStep = 5;
         if (this.heat >= 3) this.sound(SoundEvents.FIREWORK_ROCKET_TWINKLE, 1F, 0.8F);
      }
   }

   void draw(GuiGraphicsExtractor g, Font font, int w, int h, long t, boolean dim) {
      this.sounds(t);
      long r = t - this.land, burst = r - BURST;
      float in = Fx.at(t, 0, 220);
      float cardH = Mth.clamp(h * 0.2F, 44F, 90F), cardW = cardH * 1.3F, pitch = cardW * 1.05F;
      float cx = w / 2F, cy = h * 0.5F;
      int hue = r > 0 ? Fx.mix(this.theme.color, this.color, r / 300F) : this.theme.color;
      g.fill(0, 0, w, h, Fx.withAlpha(0xFF05030A, (dim ? 0.86F : 0.45F) * in));

      float shake = 0;
      if (this.high && t > 120 && t < OPEN) shake = cardH * 0.03F * Fx.at(t, 120, OPEN - 120);
      if (this.high && burst >= 0) shake = (2 + 1.6F * this.heat) * (float) Math.exp(-burst / 130.0);
      g.pose().pushMatrix();
      if (shake > 0.05F) g.pose().translate(Mth.sin(t * 0.083F) * shake, Mth.cos(t * 0.117F) * shake);

      this.back.begin(g);
      if (this.high) {
         this.back.light(Shape.GLOW, cx, cy, w * 0.85F, h * 0.75F, 0, Fx.withAlpha(hue, 0.22F * in));
         Fx.embers(this.back, this.embers, w, h, t, 0.8F * in);
      }
      this.back.end(g);

      if (t < OPEN) this.crate(g, cx, cy, cardH, t);
      else if (r < BURST) this.strip(g, w, cx, cy, cardW, cardH, pitch, t, r);
      if (t >= OPEN && t < OPEN + 1700 && r < 0 && this.high) {
         this.mid.begin(g);
         Fx.impact(this.mid, cx, cy, h * 0.9F, t - OPEN, this.theme.color);
         Fx.sparks(this.mid, this.shards, cx, cy, h * 0.9F, t - OPEN);
         this.mid.end(g);
      }
      if (r >= HOLD) this.winner(g, font, w, h, cx, cy, cardH, pitch, r);
      g.pose().popMatrix();

      // A blink of light when the crate opens and when the winner bursts out.
      long since = burst >= 0 ? burst : t - OPEN;
      if (since >= 0 && since < 240 && (burst >= 0 || r < 0)) {
         float a = 1 - since / 240F;
         g.fill(0, 0, w, h, Fx.withAlpha(Fx.mix(Fx.WHITE, hue, since / 140F), (burst >= 0 ? 0.3F + 0.08F * this.heat : 0.4F) * a * a));
      }
      this.title(g, font, w, h, t, hue, in);
      if (burst > 1100) Fx.line(g, font, "§7Press Esc to close", cx, h * 0.9F, 1, Fx.WHITE, Fx.at(burst, 1100, 300));
   }

   private void title(GuiGraphicsExtractor g, Font font, int w, int h, long t, int hue, float in) {
      float cx = w / 2F, size = Mth.clamp(h / 220F, 1F, 1.8F), y = h * 0.075F - (1 - Fx.outCubic(in)) * 10;
      float half = font.width(this.theme.title) * size / 2F + 10, len = w * 0.15F * Fx.outCubic(Fx.at(t, 100, 500));
      int line = Fx.withAlpha(hue, 0.9F * in), none = hue & 0xFFFFFF;
      this.over.begin(g);
      this.over.across(cx - half - len, y + 4 * size, cx - half, y + 4 * size + 1, none, line);
      this.over.across(cx + half, y + 4 * size, cx + half + len, y + 4 * size + 1, line, none);
      this.over.end(g);
      Fx.line(g, font, this.theme.title, cx, y, size, Fx.mix(hue, Fx.WHITE, 0.45F), in);
   }

   /** The closed crate: pops in, trembles harder and harder with light coming out of it, then bursts. */
   private void crate(GuiGraphicsExtractor g, float cx, float cy, float size, long t) {
      float pop = Fx.outBack(t / 220F), charge = Fx.at(t, 160, OPEN - 160);
      if (this.high) {
         this.mid.begin(g);
         Fx.rays(this.mid, cx, cy, size * 2.6F * charge, 12, this.theme.color, t * 3, charge);
         this.mid.glow(cx, cy, size * (1 + charge), Fx.withAlpha(this.theme.color, 0.35F + 0.6F * charge));
         this.mid.end(g);
      }
      float s = size * 1.25F / 16F * pop * (1 + 0.18F * charge * charge);
      if (s <= 0.02F) return;
      g.pose().pushMatrix();
      g.pose().translate(cx, cy);
      g.pose().rotate(Mth.sin(t * 0.07F) * 0.13F * charge);
      g.pose().scale(s, s);
      g.item(this.theme.crate, -8, -8);
      g.pose().popMatrix();
      if (this.high && charge > 0) {
         this.front.begin(g);
         this.front.glow(cx, cy, size * 0.95F, Fx.withAlpha(Fx.WHITE, 0.75F * charge * charge * charge));
         this.front.end(g);
      }
   }

   private float cardX(int i, float at, float cx, float pitch) {
      return cx + (i - at) * pitch;
   }

   private void strip(GuiGraphicsExtractor g, int w, float cx, float cy, float cardW, float cardH, float pitch, long t, long r) {
      float p = Fx.at(t, OPEN, this.land - OPEN), fast = speed(p);
      float at = this.stop - this.travel * (1 - along(p));
      int card = (int) Math.floor(at + 0.5F);
      if (card > this.lastCard) {
         this.lastCard = card;
         this.lastTick = t;
         if (r < 0 && t - this.lastSound >= 45) {
            this.lastSound = t;
            this.sound(SoundEvents.ITEM_PICKUP, 1.6F + 0.4F * fast, 0.6F);
         }
      }
      float tick = Math.max(0, 1 - (t - this.lastTick) / 160F);
      float open = Fx.outCubic(Fx.at(t, OPEN, 260)) * (1 - Fx.smooth(Fx.at(r, HOLD, 240)));
      float half = (cardH / 2 + cardH * 0.13F) * open;
      if (half < 1) return;
      int under = this.cardColors[Mth.clamp(card, 0, this.cardColors.length - 1)];
      int edge = Fx.mix(this.theme.color, under, r >= 0 ? 1 : 0.55F * (1 - fast));
      float top = cy - half, bottom = cy + half;
      int first = Math.max(0, (int) Math.floor(at - cx / pitch) - 1), last = Math.min(this.items.size() - 1, (int) Math.ceil(at + cx / pitch) + 1);
      float dark = Fx.at(r, 0, 200);

      this.mid.begin(g);
      if (this.high) {
         this.mid.light(Shape.GLOW, cx, top, w * 1.2F, cardH * 0.7F, 0, Fx.withAlpha(edge, 0.4F * open));
         this.mid.light(Shape.GLOW, cx, bottom, w * 1.2F, cardH * 0.7F, 0, Fx.withAlpha(edge, 0.4F * open));
      }
      this.mid.end(g);
      g.enableScissor(0, (int) top, w, (int) Math.ceil(bottom));
      this.cards.begin(g);
      this.cards.down(0, top, w, bottom, 0xF5120D1F, 0xF5080510);
      for (int i = first; i <= last; i++) {
         float d = this.cardX(i, at, 0, 1), near = Math.max(0, 1 - Math.abs(d));
         near = near * near * (3 - 2 * near);
         float x = this.cardX(i, at, cx, pitch) + Mth.clamp(d, -1, 1) * cardW * 0.06F, sc = 1 + 0.13F * near;
         float hw = cardW * sc / 2, hh = cardH * sc / 2, x0 = x - hw, x1 = x + hw, y0 = cy - hh, y1 = cy + hh;
         int col = this.cardColors[i];
         this.cards.down(x0, y0, x1, y1, 0xFF2A2338, Fx.mix(0xFF17111F, col, 0.3F));
         if (this.high) this.cards.light(Shape.GLOW, x, y1, cardW * 1.25F, cardH * 1.3F, 0, Fx.withAlpha(col, 0.5F + 0.3F * near));
         this.cards.rect(x0, y0, x1, y0 + 1, 0x40FFFFFF);
         this.cards.down(x0, y0, x0 + 1, y1, 0x30FFFFFF, Fx.withAlpha(col, 0.9F));
         this.cards.down(x1 - 1, y0, x1, y1, 0x30FFFFFF, Fx.withAlpha(col, 0.9F));
         this.cards.rect(x0, y1 - cardH * 0.055F, x1, y1, col);
      }
      this.cards.end(g);
      for (int i = first; i <= last; i++) {
         if (i == this.winner && r >= HOLD) continue;
         float d = i - at, near = Math.max(0, 1 - Math.abs(d));
         near = near * near * (3 - 2 * near);
         float s = cardH * 0.66F / 16F * (1 + 0.2F * near);
         g.pose().pushMatrix();
         g.pose().translate(this.cardX(i, at, cx, pitch) + Mth.clamp(d, -1, 1) * cardW * 0.06F, cy - cardH * 0.03F);
         g.pose().scale(s, s);
         g.item(this.items.get(i), -8, -8);
         g.pose().popMatrix();
      }
      this.front.begin(g);
      // Everything but the winner goes dark once it has landed.
      if (r >= 0) {
         float x = this.cardX(this.winner, at, cx, pitch) + (this.winner - at) * cardW * 0.06F, near = Math.max(0, 1 - Math.abs(this.winner - at));
         float hw = cardW * (1 + 0.13F * near * near * (3 - 2 * near)) / 2;
         int shade = Fx.withAlpha(0xFF05030A, 0.75F * dark);
         this.front.rect(0, top, x - hw, bottom, shade);
         this.front.rect(x + hw, top, w, bottom, shade);
         float pulse = 1 - Fx.at(r, 0, HOLD);
         this.front.rect(x - hw, top, x + hw, bottom, Fx.withAlpha(Fx.mix(this.color, Fx.WHITE, 0.6F), 0.55F * pulse * pulse));
      }
      if (this.high && fast > 0.12F) {
         // Streaks of light while the strip races.
         for (int i = 0; i < 9; i++) {
            float x = w * 1.4F - ((t * (0.9F + i % 4 * 0.35F) + i * 137) % (w * 1.8F)), y = top + (i * 0.618F % 1F) * 2 * half;
            this.front.comet(x, y, w * 0.4F, 3F, Mth.PI, Fx.withAlpha(Fx.WHITE, 0.3F * fast));
         }
      }
      int side = 0xFF05030A, none = 0x0005030A;
      this.front.across(0, top, w * 0.22F, bottom, side, none);
      this.front.across(w * 0.78F, top, w, bottom, none, side);
      this.front.end(g);
      g.disableScissor();

      // The rails, and the marker that kicks on every card.
      float kick = Mth.sin(tick * Mth.PI) * cardH * 0.035F * (r < 0 ? 1 : 0), size = cardH * (0.17F + 0.05F * tick);
      int bright = Fx.mix(edge, Fx.WHITE, 0.35F + 0.5F * tick);
      this.rails.begin(g);
      int off = edge & 0xFFFFFF;
      for (int k = 0; k < 2; k++) {
         float y = k == 0 ? top : bottom - 1;
         this.rails.across(0, y, cx, y + 1, off, edge);
         this.rails.across(cx, y, w, y + 1, edge, off);
      }
      if (this.high) {
         this.rails.light(Shape.FLARE, cx, top, w * 0.55F, cardH * 0.2F, 0, Fx.withAlpha(edge, 0.7F * open));
         this.rails.light(Shape.FLARE, cx, bottom, w * 0.55F, cardH * 0.2F, 0, Fx.withAlpha(edge, 0.7F * open));
         this.rails.glow(cx, top, cardH * (0.28F + 0.2F * tick), Fx.withAlpha(edge, open));
         this.rails.glow(cx, bottom, cardH * (0.28F + 0.2F * tick), Fx.withAlpha(edge, open));
      }
      if (r < HOLD) {
         this.rails.rect(cx - 0.5F, top, cx + 0.5F, bottom, Fx.withAlpha(bright, 0.55F + 0.45F * tick));
         this.rails.solid(Shape.SOLID, cx + kick, top, size + 2, size + 2, Mth.PI / 4, 0xFF0B0714);
         this.rails.solid(Shape.SOLID, cx + kick, bottom, size + 2, size + 2, Mth.PI / 4, 0xFF0B0714);
         this.rails.solid(Shape.SOLID, cx + kick, top, size, size, Mth.PI / 4, bright);
         this.rails.solid(Shape.SOLID, cx + kick, bottom, size, size, Mth.PI / 4, bright);
      }
      this.rails.end(g);
   }

   private void winner(GuiGraphicsExtractor g, Font font, int w, int h, float cx, float cy, float cardH, float pitch, long r) {
      ItemStack won = this.items.get(this.winner);
      long burst = r - BURST;
      // Lifts from where it lay on the strip, turning like a coin, and swells when it bursts.
      float lift = Fx.smooth(Fx.at(r, HOLD, BURST - HOLD)), grow = Fx.outBack(Fx.at(burst, 0, 420));
      float toY = h * 0.4F, x = Mth.lerp(lift, cx + (this.winner - this.stop) * pitch * 1.06F, cx), y = Mth.lerp(lift, cy, toY);
      float small = cardH * 0.66F * 1.2F, large = h * (0.27F + 0.015F * this.heat);
      float size = Mth.lerp(burst < 0 ? 0 : grow, small * (1 + 0.15F * lift), large);
      float turn = Math.abs(Mth.cos(Fx.outCubic(Fx.at(r, HOLD, BURST - HOLD + 420)) * Mth.TWO_PI));
      float glow = burst < 0 ? 0.35F * lift : 1, settle = Fx.outCubic(Fx.at(burst, 0, 500));
      if (burst > 420) y += Mth.sin((burst - 420) / 420F) * h * 0.008F;
      int bright = Fx.mix(this.color, Fx.WHITE, 0.2F);
      if (this.high) {
         this.mid.begin(g);
         if (this.heat >= 3) {
            float d = h * 0.7F * settle;
            this.mid.light(Shape.RUNE, x, y, d, d, burst / 2600F, Fx.withAlpha(this.color, 0.5F * settle));
         }
         Fx.rays(this.mid, x, y, h * (0.42F + 0.06F * this.heat) * settle, 8 + this.heat * 2, bright, burst, 0.55F + 0.1F * this.heat);
         this.mid.glow(x, y, size * 1.15F, Fx.withAlpha(bright, 0.75F * glow));
         this.mid.glow(x, y, size * 0.6F, Fx.withAlpha(Fx.WHITE, 0.35F * glow));
         Fx.wave(this.mid, x, y, h * 0.75F, burst, 650, Fx.WHITE);
         if (this.heat >= 1) Fx.wave(this.mid, x, y, h * 0.62F, burst - 110, 750, bright);
         if (this.heat >= 3) Fx.wave(this.mid, x, y, h * 0.95F, burst - 230, 900, bright);
         Fx.impact(this.mid, x, y, h * (0.8F + 0.12F * this.heat), burst, bright);
         Fx.confetti(this.mid, this.confetti, w, h, burst, 1);
         Fx.sparks(this.mid, this.sparks, x, y, h * (0.9F + 0.08F * this.heat), burst);
         this.mid.end(g);
      }
      g.pose().pushMatrix();
      g.pose().translate(x, y);
      g.pose().rotate(burst > 0 ? Mth.sin(burst / 520F) * 0.06F : 0);
      g.pose().scale(size / 16F * Math.max(0.08F, turn), size / 16F);
      g.item(won, -8, -8);
      g.pose().popMatrix();
      if (burst < 0) return;
      if (this.high) {
         this.front.begin(g);
         Fx.stars(this.front, this.stars, x, y, size * 0.75F, burst - 200, 1);
         Fx.coins(this.front, this.coins, cx, h * 0.62F, w, h, burst);
         this.front.end(g);
      }

      float want = Math.min(4.2F, h / 95F) * (0.85F + 0.06F * this.heat), target = Fx.fit(font, this.letters, want, w), nameY = h * 0.645F;
      Fx.giant(g, this.high ? this.text : null, font, this.letters, cx, nameY, target, Fx.mix(this.color, Fx.WHITE, 0.12F), this.heat >= 4, burst - 60, 1);
      this.price(g, font, cx, nameY + 11 * target + 6, Math.max(1.4F, target * 0.5F), burst - 380);
   }

   /** The price, counting up to what the winner is worth. */
   private void price(GuiGraphicsExtractor g, Font font, float cx, float y, float size, long t) {
      if (t < 0) return;
      if (this.worthText == null) {
         // Prices may still be loading; ask again twice a second.
         if (this.worth <= 0 && t - this.worthChecked >= 500) {
            this.worthChecked = t;
            this.worth = value(this.items.get(this.winner));
         }
         if (this.worth <= 0) return;
         float k = Fx.outCubic(t / 850F);
         if (t < 850) {
            Fx.outlined(g, font, coins(this.worth * Math.max(0.01F, k)), cx, y, size, 0xFFFFD76A, Math.min(1, t / 150F));
            return;
         }
         this.worthText = coins(this.worth);
      }
      float pop = 1 + 0.3F * (1 - Fx.outCubic((t - 850) / 260F));
      Fx.outlined(g, font, this.worthText, cx, y - (pop - 1) * 4 * size, size * pop, Fx.mix(Fx.WHITE, 0xFFFFC23D, (t - 850) / 260F), 1);
   }
}

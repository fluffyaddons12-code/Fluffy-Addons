package com.fluffyaddons.features.gambling;

import com.fluffyaddons.core.util.ModSounds;
import com.fluffyaddons.features.gambling.FxBatch.Shape;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.InputStream;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix3x2f;

/**
 * The RNG drop animation. A totem pops up the way Minecraft's totem of undying does, charges up, then its own pixels split
 * into two halves that tumble away while the drop bursts out of the middle with its name in giant text. A circle of light turns
 * behind it, pulls sparks in while it charges and is blown apart by the snap.
 *
 * <p>The totem is drawn pixel by pixel from the totem texture of the active resource packs, so a retextured totem splits too.
 */
final class TotemSnap {
   private static final java.util.regex.Pattern RX_FMT = java.util.regex.Pattern.compile("§.");
   static final long RISE = 750, SNAP = 1350;
   /** Depth where Minecraft's totem path stops here (closest to the camera), so the rise ends at full size. */
   private static final float END_DEPTH;

   static {
      float f = 0.27F, f1 = f * f, f2 = f * f1;
      float f3 = 10.25F * f2 * f1 - 24.95F * f1 * f1 + 25.5F * f2 - 13.8F * f1 + 4.0F * f;
      END_DEPTH = 10F - 9F * Mth.sin(f3 * Mth.PI);
   }
   /** After the snap: when the drop starts coming out (the halves are apart by then), how long it flies up, and when its name shows. */
   static final long DROP_AT = 320, DROP_LEN = 600, TEXT_AT = 850;
   private static final Identifier TOTEM_TEX = Identifier.withDefaultNamespace("textures/item/totem_of_undying.png");
   private static final long[] CHIMES = {RISE, RISE + 200, RISE + 380, RISE + 500};
   private static final float[] CHIME_PITCH = {0.7F, 0.95F, 1.25F, 1.6F};
   private static final ItemStack TOTEM = new ItemStack(Items.TOTEM_OF_UNDYING);
   // The totem texture is read once and kept until the resource packs change.
   private static String cachedPacks;
   private static int[] cachedTex;
   private static int cachedW, cachedH;

   private ItemStack drop;
   private String title;
   private String subtitle;
   private String[] letters = new String[0];
   private String kindText;
   final String dropText;
   final int dropColor;
   final RngDropTotem.Rarity rarity;
   private final long show;
   private final float textSize;
   private final boolean sounds, worldFx, high;
   private final Random rnd = new Random();
   private final float offX, offY;

   // Totem texture (ARGB per texel), the split column per row, and which texels break off as debris.
   private int tw = 16, th = 16;
   private int[] tex;
   private int[] split;
   private boolean[] chip;
   private final float[] pivotL = new float[2], pivotR = new float[2];
   private float[][] debris = new float[0][];
   private final float[][] inward, sparks, arrival, confetti, stars, embers;
   private final FxBatch back = new FxBatch(), middle = new FxBatch(), front = new FxBatch(), text = new FxBatch(), lines = new FxBatch();
   private int soundStep;

   TotemSnap(ItemStack drop, String title, String subtitle, String dropText, int dropColor, RngDropTotem.Rarity rarity,
             double showSeconds, double textSize, boolean sounds, boolean worldFx, boolean high) {
      this.drop = drop;
      this.title = title;
      this.subtitle = subtitle;
      this.dropText = dropText;
      this.dropColor = dropColor;
      this.rarity = rarity;
      this.show = (long) (showSeconds * 1000);
      this.textSize = (float) textSize;
      this.sounds = sounds;
      this.worldFx = worldFx;
      this.high = high;
      this.offX = this.rnd.nextFloat() * 2 - 1;
      this.offY = this.rnd.nextFloat() * 2 - 1;
      this.setTitle(title, subtitle);
      this.kindText = "§l" + String.join(" ", dropText.split(""));
      this.loadTexture();
      int r = Math.min(rarity.ordinal(), 6);
      // High quality is particle dense; low quality has none of these.
      int q = high ? 1 : 0;
      this.inward = Fx.makeInward(this.rnd, q * (70 + r * 5), this::pick, RISE - 200, SNAP - 120);
      this.sparks = Fx.makeSparks(this.rnd, q * (110 + r * 10), this::pick, 60);
      this.arrival = Fx.makeSparks(this.rnd, q * (50 + r * 6), this::pick, 60);
      this.confetti = Fx.makeConfetti(this.rnd, q * (100 + r * 8), this::pick);
      this.embers = Fx.makeEmbers(this.rnd, q * 60, this::pick);
      this.stars = Fx.makeStars(this.rnd, q * (14 + r * 2), rarity.color);
   }

   private String price;
   private String underCache;
   private String underFor;

   /** What the drop is worth, as short text (12.5M), or null when it has no price. */
   void setPrice(String price) {
      this.price = price;
   }

   ItemStack drop() {
      return this.drop;
   }

   private String underLine() {
      String key = this.subtitle + "|" + this.price;
      if (!key.equals(this.underFor)) {
         this.underFor = key;
         boolean sub = this.subtitle != null && !this.subtitle.isEmpty();
         String pr = this.price == null ? null : "§6⛃ " + this.price + " coins";
         this.underCache = sub && pr != null ? this.subtitle + "  §8•  " + pr : sub ? this.subtitle : pr;
      }
      return this.underCache;
   }

   void setDrop(ItemStack drop) {
      this.drop = drop;
   }

   void setTitle(String title, String subtitle) {
      this.title = title;
      this.subtitle = subtitle;
      this.letters = Fx.letters(RX_FMT.matcher(title).replaceAll(""));
   }

   long duration() {
      return SNAP + this.show;
   }

   private int pick() {
      int k = this.rnd.nextInt(5);
      if (k < 2) return this.rarity.color;
      if (k == 2) return 0xFFFFFFFF;
      return Fx.GOLD[this.rnd.nextInt(Fx.GOLD.length)];
   }

   /** Reads the totem texture from the active resource packs (first frame of an animated one). */
   private static synchronized boolean readTexture() {
      var rm = Minecraft.getInstance().getResourceManager();
      String packs = rm.listPacks().map(net.minecraft.server.packs.PackResources::packId).collect(java.util.stream.Collectors.joining(","));
      if (packs.equals(cachedPacks)) return cachedTex != null;
      cachedPacks = packs;
      cachedTex = null;
      try (InputStream in = rm.open(TOTEM_TEX); NativeImage img = NativeImage.read(in)) {
         int w = img.getWidth(), h = Math.min(img.getHeight(), w);
         if (w <= 0 || w > 128) return false;
         int[] px = new int[w * h];
         for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) px[y * w + x] = img.getPixel(x, y);
         cachedW = w;
         cachedH = h;
         cachedTex = px;
         return true;
      } catch (Exception e) {
         return false;
      }
   }

   private void loadTexture() {
      if (!readTexture()) {
         this.tex = null;
         return;
      }
      this.tex = cachedTex;
      this.tw = cachedW;
      this.th = cachedH;
      // A jagged split down the middle of each row's opaque part, wandering a little like a real break.
      this.split = new int[this.th];
      this.chip = new boolean[this.tw * this.th];
      int unit = Math.max(1, this.tw / 16);
      int wander = 0;
      for (int y = 0; y < this.th; y++) {
         int l = -1, r = -1;
         for (int x = 0; x < this.tw; x++) {
            if (alpha(this.tex[y * this.tw + x]) > 20) {
               if (l < 0) l = x;
               r = x;
            }
         }
         if (y % unit == 0) wander = Mth.clamp(wander + (this.rnd.nextInt(3) - 1) * unit, -2 * unit, 2 * unit);
         int mid = l < 0 ? this.tw / 2 : (l + r + 1) / 2;
         this.split[y] = l < 0 ? mid : Mth.clamp(mid + wander, l + 1, Math.max(l + 1, r));
      }
      // Texels along the break that come loose as debris.
      int count = 0;
      float[][] d = new float[this.th * 2][];
      for (int y = 0; y < this.th; y++) {
         for (int side = 0; side < 2; side++) {
            int x = side == 0 ? this.split[y] - 1 : this.split[y];
            if (x < 0 || x >= this.tw || alpha(this.tex[y * this.tw + x]) <= 20 || this.rnd.nextInt(3) == 0) continue;
            this.chip[y * this.tw + x] = true;
            float ang = (side == 0 ? Mth.PI : 0) + (this.rnd.nextFloat() - 0.5F) * 2.2F;
            d[count++] = new float[]{x, y, (float) Math.cos(ang) * (0.4F + this.rnd.nextFloat()), -0.6F - this.rnd.nextFloat() * 0.9F,
               this.tex[y * this.tw + x] & 0xFFFFFF, (this.rnd.nextFloat() - 0.5F) * 14F, 800 + this.rnd.nextInt(700)};
         }
      }
      this.debris = java.util.Arrays.copyOf(d, count);
      // Centre of each half, which it spins around.
      double lx = 0, ly = 0, rx = 0, ry = 0;
      int ln = 0, rn = 0;
      for (int y = 0; y < this.th; y++) {
         for (int x = 0; x < this.tw; x++) {
            if (alpha(this.tex[y * this.tw + x]) <= 20) continue;
            if (x < this.split[y]) {
               lx += x + 0.5;
               ly += y + 0.5;
               ln++;
            } else {
               rx += x + 0.5;
               ry += y + 0.5;
               rn++;
            }
         }
      }
      this.pivotL[0] = ln == 0 ? this.tw / 4F : (float) (lx / ln);
      this.pivotL[1] = ln == 0 ? this.th / 2F : (float) (ly / ln);
      this.pivotR[0] = rn == 0 ? this.tw * 0.75F : (float) (rx / rn);
      this.pivotR[1] = rn == 0 ? this.th / 2F : (float) (ry / rn);
   }

   private static int alpha(int argb) {
      return argb >>> 24;
   }

   /** Time for the flying halves: they hang in the air for a moment after the snap, then shoot away. */
   private static float slowed(long s) {
      return s < 200 ? s * 0.4F : 80 + (s - 200) * 1.05F;
   }

   // ---------------------------------------------------------------- sound and world particles

   private void sound(SoundEvent e, float pitch, float vol) {
      if (this.sounds) ModSounds.play("rngdroptotem", e, pitch, vol);
   }

   private void events(long t) {
      Minecraft mc = Minecraft.getInstance();
      if (this.soundStep == 0) {
         this.soundStep = 1;
         this.sound(SoundEvents.TOTEM_USE, 1F, 0.8F);
      }
      for (int i = 0; i < CHIMES.length; i++) {
         if (this.soundStep == 1 + i && t >= CHIMES[i]) {
            this.soundStep++;
            this.sound(SoundEvents.AMETHYST_BLOCK_CHIME, CHIME_PITCH[i], 1F);
            if (i == 0) this.sound(SoundEvents.BEACON_POWER_SELECT, 1.6F, 0.5F);
         }
      }
      if (this.soundStep == 5 && t >= SNAP) {
         this.soundStep = 6;
         this.sound(SoundEvents.GLASS_BREAK, 0.7F, 1F);
         this.sound(SoundEvents.AMETHYST_CLUSTER_BREAK, 0.8F, 1F);
         this.sound(SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 0.9F, 0.9F);
         if (this.rarity.ordinal() >= RngDropTotem.Rarity.LEGENDARY.ordinal()) this.sound(SoundEvents.MACE_SMASH_GROUND_HEAVY, 1F, 0.7F);
         if (this.worldFx && mc.player != null) {
            mc.particleEngine.createTrackingEmitter(mc.player, ParticleTypes.TOTEM_OF_UNDYING, 40);
            if (this.high) {
               mc.particleEngine.createTrackingEmitter(mc.player, ParticleTypes.FIREWORK, 30);
               mc.particleEngine.createTrackingEmitter(mc.player, ParticleTypes.END_ROD, 30);
            }
         }
      }
      if (this.soundStep == 6 && t >= SNAP + DROP_AT + DROP_LEN - 260) {
         this.soundStep = 7;
         this.sound(this.rarity.ordinal() >= RngDropTotem.Rarity.EPIC.ordinal() ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_LEVELUP, 1F, 1F);
      }
      if (this.soundStep == 7 && t >= SNAP + DROP_AT + DROP_LEN + 300) {
         this.soundStep = 8;
         this.sound(SoundEvents.FIREWORK_ROCKET_TWINKLE, 1F, 0.8F);
      }
   }

   // ---------------------------------------------------------------- drawing

   void draw(GuiGraphicsExtractor g, Font font, int w, int h, long t) {
      this.events(t);
      float cx = w / 2F, cy = h * 0.36F;
      float texel = h * 0.36F / this.th; // size of one totem pixel when it is closest to you
      long s = t - SNAP;
      float in = Fx.outCubic(t / 300F);
      float out = s > 0 ? Mth.clamp((this.show - s) / 450F, 0F, 1F) : 1F;
      float fade = in * out;

      // Dim the world and darken the edges, tinted with the rarity once the totem snaps.
      g.fill(0, 0, w, h, Fx.withAlpha(0xFF04020A, 0.68F * fade));
      if (this.high) {
         int edge = s > 0 ? Fx.mix(Fx.BLACK, this.rarity.color, 0.35F + 0.15F * Mth.sin(s / 220F)) : Fx.BLACK;
         FxTextures.draw(g, FxTextures.VIGNETTE, FxTextures.VIG_SIZE, FxTextures.VIG_SIZE, 0, 0, w, h, Fx.withAlpha(edge, 0.85F * fade));
      }

      // Screen shake: builds while the totem charges, a big hit when it snaps, a small one when the drop arrives.
      float shake = 0;
      if (t > RISE && s < 0) shake = (float) Math.pow((t - RISE) / (float) (SNAP - RISE), 2) * texel * 0.35F;
      if (s >= 0) shake = (6F + 2F * this.rarity.ordinal()) * (float) Math.exp(-s / 170.0);
      if (s >= DROP_AT + DROP_LEN - 260) shake += 4F * (float) Math.exp(-(s - DROP_AT - DROP_LEN + 260) / 110.0);
      g.pose().pushMatrix();
      if (shake > 0.05F) g.pose().translate(Mth.sin(t * 0.083F) * shake, Mth.cos(t * 0.117F) * shake);
      if (s < 0) this.rising(g, w, h, cx, cy, texel, t);
      else this.burst(g, font, w, h, cx, cy, texel, s, out);
      g.pose().popMatrix();

      // Flash: white, then the rarity colour.
      if (s >= 0 && s < 320) {
         float a = s < 40 ? 0.75F : 0.75F * (float) Math.pow(1 - (s - 40) / 280F, 2);
         g.fill(0, 0, w, h, Fx.withAlpha(Fx.mix(Fx.WHITE, this.rarity.color, s / 160F), a));
      }
      // Cinematic bars.
      int bar = (int) (h * 0.085F * fade);
      if (bar > 0) {
         g.fill(0, 0, w, bar, Fx.BLACK);
         g.fill(0, h - bar, w, h, Fx.BLACK);
         if (s > 0) {
            int line = Fx.withAlpha(this.rarity.color, 0.8F * out);
            g.fill(0, bar, w, bar + 1, line);
            g.fill(0, h - bar - 1, w, h - bar, line);
         }
      }
   }

   /** The turning circle of light behind the totem and the drop. */
   private void circle(FxBatch b, float x, float y, float size, float turn, float alpha) {
      int pale = Fx.mix(this.rarity.color, Fx.WHITE, 0.35F);
      b.light(Shape.RUNE, x, y, size, size, turn, Fx.withAlpha(pale, alpha));
      b.light(Shape.RUNE, x, y, size * 0.62F, size * 0.62F, -turn * 1.6F, Fx.withAlpha(this.rarity.color, alpha * 0.7F));
   }

   private void rising(GuiGraphicsExtractor g, int w, int h, float cx, float cy, float texel, long t) {
      float scale, squash = 1, rot;
      float px = cx, py = cy, k = 0;
      if (t < RISE) {
         // Same path as Minecraft's totem animation, stopped where the totem is closest to the camera.
         float p = t / (float) RISE;
         float f = p * 0.27F;
         float f1 = f * f, f2 = f * f1;
         float f3 = 10.25F * f2 * f1 - 24.95F * f1 * f1 + 25.5F * f2 - 13.8F * f1 + 4.0F * f;
         float f4 = f3 * Mth.PI;
         // Minecraft's path, eased into the centre, facing forward and upright by the end so it flows on without a jump.
         float settle = Fx.smooth((p - 0.55F) / 0.45F);
         scale = texel * END_DEPTH / (10F - 9F * Mth.sin(f4));
         float drift = Math.abs(Mth.sin(f4 * 2F)) * (1 - settle);
         px += this.offX * (w / 4F) * drift;
         py += this.offY * (h / 4F) * drift;
         float spin = 900F * Math.abs(Mth.sin(f4));
         spin = Mth.lerp(settle, spin, Math.round(spin / 360F) * 360F);
         squash = Mth.cos(spin * Mth.DEG_TO_RAD);
         rot = 6F * Mth.cos(f * 8F) * Mth.DEG_TO_RAD * (1 - settle);
      } else {
         k = (t - RISE) / (float) (SNAP - RISE);
         scale = texel * (1 + 0.04F * k);
         py += Mth.sin((t - RISE) / 160F) * texel * 0.3F * Mth.sin(k * Mth.PI);
         rot = Mth.sin(t * 0.06F) * 0.05F * k;
      }
      if (this.high) {
         float big = Math.min(w, h);
         this.back.begin(g);
         this.back.glow(px, py, scale * this.th * 0.8F, Fx.withAlpha(Fx.GOLD[0], 0.35F));
         float show = Fx.smooth(Fx.at(t, RISE - 260, 420));
         if (show > 0) {
            // The circle spins up and closes in just before the snap, while light pours out from behind the totem.
            float close = 1 - 0.45F * k * k * k;
            this.circle(this.back, cx, cy, big * 0.92F * (1.35F - 0.35F * show) * close, t / 900F + k * k * 2.4F, 0.65F * show);
            this.back.glow(cx, cy, texel * this.th * (0.6F + 0.9F * k), Fx.withAlpha(this.rarity.color, 0.4F * show + 0.5F * k));
            Fx.rays(this.back, cx, cy, big * (0.25F + 0.4F * k) * show, 9, Fx.mix(this.rarity.color, Fx.WHITE, 0.3F), t * 2, k);
            Fx.inward(this.back, this.inward, cx, cy, big * 1.25F, t);
         }
         this.back.end(g);
      }
      float sq = Math.max(0.06F, Math.abs(squash));
      if (this.tex != null) {
         float heat = k * k * (0.6F + 0.25F * Mth.sin(t / 45F));
         this.middle.begin(g);
         this.middle.pose().translate(px, py).rotate(rot).scale(scale * sq, scale).translate(-this.tw / 2F, -this.th / 2F);
         this.texels(0, false, 1F, heat);
         this.middle.end(g);
      } else {
         g.pose().pushMatrix();
         g.pose().translate(px, py);
         g.pose().rotate(rot);
         g.pose().scale(scale * sq * this.th / 16F, scale * this.th / 16F);
         g.item(TOTEM, -8, -8);
         g.pose().popMatrix();
      }
      if (this.high && k > 0) {
         this.front.begin(g);
         this.front.glow(cx, cy, texel * this.th * 0.75F, Fx.withAlpha(Fx.mix(this.rarity.color, Fx.WHITE, 0.5F), 0.7F * k * k * k));
         this.front.end(g);
      }
   }

   private void burst(GuiGraphicsExtractor g, Font font, int w, int h, float cx, float cy, float texel, long s, float out) {
      float big = Math.min(w, h), body = texel * this.th;
      // The drop starts tiny deep inside the opened totem and flies up at the screen, ending big.
      float fly = Fx.at(s, DROP_AT, DROP_LEN);
      float near = 1 - (float) Math.pow(1 - fly, 4);
      long arrive = s - DROP_AT - DROP_LEN + 260; // it is as good as there by then
      int pale = Fx.mix(this.rarity.color, Fx.WHITE, 0.25F);
      float gap = slowed(s);
      if (this.high) {
         this.back.begin(g);
         // The snap blows the circle apart; it comes back slowly turning behind the drop.
         if (s < 420) this.circle(this.back, cx, cy, big * (0.5F + 2.2F * Fx.outCubic(s / 420F)), 3F + s / 700F, 0.8F * (1 - s / 420F));
         if (arrive > 0) this.circle(this.back, cx, cy, big * 0.98F * Fx.outBack(arrive / 500F), s / 2400F, 0.42F * Fx.at(arrive, 0, 300) * out);
         Fx.rays(this.back, cx, cy, big * 0.66F * near, 10 + Math.min(this.rarity.ordinal(), 6), pale, s, out);
         this.back.glow(cx, cy, body * 0.85F * near, Fx.withAlpha(this.rarity.color, 0.75F * out));
         this.back.glow(cx, cy, body * 0.45F * Math.max(near, s < DROP_AT ? 1 : 0), Fx.withAlpha(Fx.WHITE, 0.45F * out));
         Fx.wave(this.back, cx, cy, big * 0.95F, s, 700, Fx.WHITE);
         Fx.wave(this.back, cx, cy, big * 0.75F, s - 110, 800, pale);
         Fx.wave(this.back, cx, cy, big * 0.6F, arrive, 700, pale);
         Fx.impact(this.back, cx, cy, big * 1.5F, s, this.rarity.color);
         Fx.impact(this.back, cx, cy, big * 0.95F, arrive, this.rarity.color);
         Fx.embers(this.back, this.embers, w, h, s, out);
         this.back.end(g);
      }
      this.middle.begin(g);
      // The two halves tumble away, with loose pixels flying off the break.
      if (this.tex != null) {
         this.halves(cx, cy, texel, gap, w, h);
         if (this.high) this.debris(cx, cy, texel, gap, h);
      }
      if (this.high) {
         Fx.sparks(this.middle, this.sparks, cx, cy, big * 1.1F, s);
         Fx.sparks(this.middle, this.arrival, cx, cy, big * 0.85F, arrive);
         Fx.confetti(this.middle, this.confetti, w, h, s - 100, out);
      }
      this.middle.end(g);
      if (this.tex == null) this.fallbackHalves(g, cx, cy, texel, s, w);
      if (s >= DROP_AT) {
         float itemScale = body / 16F * Mth.lerp(near, 0.1F, 1.14F) * (0.3F + 0.7F * out);
         float bob = fly >= 1 ? Mth.sin((s - DROP_AT - DROP_LEN) / 300F) * texel * 0.5F : 0;
         g.pose().pushMatrix();
         g.pose().translate(cx, cy + bob + (1 - near) * texel * 3);
         g.pose().rotate(Mth.sin(s / 520F) * 0.08F + (1 - near) * 3.2F);
         g.pose().scale(itemScale, itemScale);
         g.item(this.drop, -8, -8);
         g.pose().popMatrix();
         if (this.high) {
            this.front.begin(g);
            // It comes out white-hot and cools down.
            this.front.glow(cx, cy + bob, body * 0.8F * Math.max(0.25F, near), Fx.withAlpha(Fx.mix(Fx.WHITE, this.rarity.color, near * 0.4F), 0.95F * (1 - Fx.at(s, DROP_AT, DROP_LEN * 0.75F))));
            Fx.stars(this.front, this.stars, cx, cy + bob, body * 0.62F, arrive, out);
            this.front.end(g);
         }
      }
      this.text(g, font, w, cx, cy + body * 0.75F + 14, s - TEXT_AT, out);
   }

   /** The totem's texels (run-merged per row) into the middle layer: side 0 = all, -1 = left half, 1 = right half, skipping debris. */
   private void texels(int side, boolean skipChips, float alpha, float white) {
      for (int y = 0; y < this.th; y++) {
         int from = side > 0 ? this.split[y] : 0, to = side < 0 ? this.split[y] : this.tw;
         int runStart = -1, runColor = 0;
         for (int x = from; x <= to; x++) {
            int c = 0;
            if (x < to) {
               c = this.tex[y * this.tw + x];
               if (alpha(c) <= 20 || (skipChips && this.chip[y * this.tw + x])) c = 0;
            }
            if (runStart >= 0 && c != runColor) {
               this.middle.rect(runStart, y, x, y + 1, Fx.withAlpha(white > 0.01F ? Fx.mix(runColor, Fx.WHITE, white) : runColor, alpha));
               runStart = -1;
            }
            if (runStart < 0 && c != 0) {
               runStart = x;
               runColor = c;
            }
         }
      }
   }

   private void halves(float cx, float cy, float texel, float gap, int w, int h) {
      if (gap > 1300) return;
      float sec = gap / 1000F;
      Matrix3x2f pose = this.middle.pose(), keep = new Matrix3x2f(pose);
      for (int side = -1; side <= 1; side += 2) {
         float[] pv = side < 0 ? this.pivotL : this.pivotR;
         // A quick pop apart, then flung out and up, tumbling, pulled down by gravity.
         float pop = Fx.outCubic(gap / 45F) * 1.5F;
         float x = cx + (pv[0] - this.tw / 2F) * texel + side * (pop * texel + sec * w * 0.6F);
         float y = cy + (pv[1] - this.th / 2F) * texel - sec * h * 0.45F + 0.5F * h * 1.6F * sec * sec;
         float sc = texel * (1.04F + sec * 0.35F);
         pose.translate(x, y).rotate(side * (sec * 4.2F + sec * sec * 2F)).scale(sc, sc).translate(-pv[0], -pv[1]);
         this.texels(side, true, Mth.clamp((1300 - gap) / 500F, 0F, 1F), Math.max(0, 0.75F - gap / 220F));
         pose.set(keep);
      }
   }

   private void debris(float cx, float cy, float texel, float gap, int h) {
      float sec = gap / 1000F;
      for (float[] d : this.debris) {
         if (gap > d[6]) continue;
         float x = cx + (d[0] + 0.5F - this.tw / 2F) * texel + d[2] * h * 0.6F * sec;
         float y = cy + (d[1] + 0.5F - this.th / 2F) * texel + d[3] * h * 0.6F * sec + 0.5F * h * 2.2F * sec * sec;
         this.middle.solid(Shape.SOLID, x, y, texel, texel, d[5] * sec, Fx.withAlpha(Fx.BLACK | (int) d[4], 1 - gap / d[6]));
      }
   }

   /** Without a readable texture: the rendered totem cut in two with scissors. */
   private void fallbackHalves(GuiGraphicsExtractor g, float cx, float cy, float texel, long s, int w) {
      if (s > 1600) return;
      float sec = s / 1000F;
      float size = texel * this.th;
      for (int side = -1; side <= 1; side += 2) {
         float dx = side * (sec * w * 0.5F + sec * sec * w * 0.2F);
         float dy = -sec * size * 1.2F + 0.5F * size * 9F * sec * sec;
         g.pose().pushMatrix();
         g.pose().translate(dx, dy);
         if (side < 0) g.enableScissor((int) (cx - size), (int) (cy - size), (int) cx, (int) (cy + size));
         else g.enableScissor((int) cx, (int) (cy - size), (int) (cx + size), (int) (cy + size));
         g.pose().pushMatrix();
         g.pose().translate(cx, cy);
         g.pose().scale(size / 16F, size / 16F);
         g.item(TOTEM, -8, -8);
         g.pose().popMatrix();
         g.disableScissor();
         g.pose().popMatrix();
      }
   }

   private void text(GuiGraphicsExtractor g, Font font, int w, float cx, float y, long s, float out) {
      if (s < 0 || this.letters.length == 0) return;
      // The drop's name in giant letters, glowing in the rarity's colour.
      float target = Fx.fit(font, this.letters, this.textSize * (0.75F + 0.08F * Math.min(this.rarity.ordinal(), 6)), w);
      Fx.giant(g, this.high ? this.text : null, font, this.letters, cx, y, target, this.rarity.color, this.rarity.rainbow, s, out);
      // What kind of drop, above, spaced out, with lines growing out of it.
      float k2 = Fx.at(s, 250, 350);
      if (k2 > 0) {
         float sc = Math.max(1.4F, target * 0.38F);
         float ky = y - 13 * sc - 6, a = k2 * out * (0.85F + 0.15F * Mth.sin(s / 150F));
         Fx.outlined(g, font, this.kindText, cx, ky, sc, Fx.mix(this.dropColor, Fx.WHITE, 0.15F), a);
         float half = font.width(this.kindText) * sc / 2 + 8, line = Fx.outCubic(k2) * w * 0.16F, ly = ky + 4 * sc;
         int lc = Fx.withAlpha(this.dropColor, a * 0.8F), none = this.dropColor & 0xFFFFFF;
         this.lines.begin(g);
         this.lines.across(cx - half - line, ly, cx - half, ly + 1, none, lc);
         this.lines.across(cx + half, ly, cx + half + line, ly + 1, lc, none);
         this.lines.end(g);
      }
      // A line under the name: the book (for an enchant) and what the drop is worth.
      String under = this.underLine();
      float k3 = Fx.at(s, 450, 300);
      if (under != null && k3 > 0) Fx.line(g, font, under, cx, y + 11 * target + 4 - (1 - Fx.outCubic(k3)) * 4, Math.max(1.2F, target * 0.34F), Fx.WHITE, k3 * out);
   }
}

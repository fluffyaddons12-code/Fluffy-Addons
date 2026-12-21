package com.fluffyaddons.features.gambling;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.InputStream;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The RNG drop animation. A totem pops up the way Minecraft's totem of undying does, charges up, then its own pixels split
 * into two halves that tumble away while the drop bursts out of the middle with its name in giant text.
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
   static final long DROP_AT = 230, DROP_LEN = 650, TEXT_AT = 650;
   private static final Identifier TOTEM_TEX = Identifier.withDefaultNamespace("textures/item/totem_of_undying.png");
   private static final int[] GOLD = {0xFFF2D04A, 0xFFFFE680, 0xFFFFF4C0, 0xFF9BE05A};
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
   // Particles: {angle/x, speed/y, colour, life ms, size, start ms, extra}.
   private final float[][] inward, sparks, confetti, stars, embers;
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
      this.inward = new float[q * (60 + r * 4)][];
      for (int i = 0; i < this.inward.length; i++) {
         this.inward[i] = new float[]{this.rnd.nextFloat() * Mth.TWO_PI, 0.55F + this.rnd.nextFloat() * 0.5F, this.pick(), 380 + this.rnd.nextInt(220),
            1 + this.rnd.nextInt(2), RISE - 250 + this.rnd.nextInt((int) (SNAP - RISE)), 0};
      }
      this.sparks = new float[q * (150 + r * 12)][];
      for (int i = 0; i < this.sparks.length; i++) {
         // Two bursts: when the totem snaps, and when the drop arrives.
         boolean second = i % 3 == 0;
         this.sparks[i] = new float[]{this.rnd.nextFloat() * Mth.TWO_PI, (second ? 0.35F : 0.5F) + this.rnd.nextFloat() * 1.3F, this.pick(), 500 + this.rnd.nextInt(900),
            1 + this.rnd.nextInt(2), (second ? DROP_AT + DROP_LEN - 60 : 0) + this.rnd.nextInt(60), 0};
      }
      this.confetti = new float[q * (110 + r * 8)][];
      for (int i = 0; i < this.confetti.length; i++) {
         this.confetti[i] = new float[]{this.rnd.nextFloat(), 0.18F + this.rnd.nextFloat() * 0.25F, this.pick(), this.rnd.nextFloat() * Mth.TWO_PI,
            2 + this.rnd.nextInt(3), 100 + this.rnd.nextInt(1600), 2 + this.rnd.nextFloat() * 5};
      }
      this.embers = new float[q * 50][];
      for (int i = 0; i < this.embers.length; i++) {
         this.embers[i] = new float[]{this.rnd.nextFloat(), 0.08F + this.rnd.nextFloat() * 0.12F, this.pick(), this.rnd.nextFloat(), 1 + this.rnd.nextInt(2),
            this.rnd.nextFloat() * Mth.TWO_PI, 0};
      }
      this.stars = new float[q * (16 + r * 2)][];
      for (int i = 0; i < this.stars.length; i++) {
         this.stars[i] = new float[]{this.rnd.nextFloat() * Mth.TWO_PI, 0.6F + this.rnd.nextFloat() * 0.9F, this.rnd.nextBoolean() ? 0xFFFFFFFF : rarity.color,
            700 + this.rnd.nextInt(700), 0, 250 + this.rnd.nextInt(1500), 0};
      }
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
      String plain = RX_FMT.matcher(title).replaceAll("");
      String[] l = new String[plain.length()];
      for (int i = 0; i < l.length; i++) l[i] = "§l" + plain.charAt(i);
      this.letters = l;
   }

   long duration() {
      return SNAP + this.show;
   }

   private int pick() {
      int k = this.rnd.nextInt(5);
      if (k < 2) return this.rarity.color;
      if (k == 2) return 0xFFFFFFFF;
      return GOLD[this.rnd.nextInt(GOLD.length)];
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
               this.tex[y * this.tw + x], (this.rnd.nextFloat() - 0.5F) * 14F, 800 + this.rnd.nextInt(700)};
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

   private static int withAlpha(int argb, float a) {
      int al = (int) (alpha(argb) * Mth.clamp(a, 0F, 1F));
      return al << 24 | (argb & 0xFFFFFF);
   }

   private static int mix(int a, int b, float t) {
      t = Mth.clamp(t, 0F, 1F);
      int r = (int) Mth.lerp(t, a >> 16 & 255, b >> 16 & 255), g = (int) Mth.lerp(t, a >> 8 & 255, b >> 8 & 255), bl = (int) Mth.lerp(t, a & 255, b & 255);
      return (a & 0xFF000000) | r << 16 | g << 8 | bl;
   }

   private static float easeOutBack(float x) {
      float c1 = 1.70158F, c3 = c1 + 1;
      return 1 + c3 * (float) Math.pow(x - 1, 3) + c1 * (float) Math.pow(x - 1, 2);
   }

   private static float easeOutCubic(float x) {
      return 1 - (float) Math.pow(1 - Mth.clamp(x, 0F, 1F), 3);
   }

   // ---------------------------------------------------------------- sound and world particles

   private void sound(SoundEvent e, float pitch, float vol) {
      if (this.sounds) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(e, pitch, vol));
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
      if (this.soundStep == 6 && t >= SNAP + DROP_AT + DROP_LEN - 80) {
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
      float in = easeOutCubic(t / 300F);
      float out = s > 0 ? Mth.clamp((this.show - s) / 450F, 0F, 1F) : 1F;
      float fade = in * out;

      // Dim the world and darken the edges, tinted with the rarity once the totem snaps.
      g.fill(0, 0, w, h, withAlpha(0xFF000000, 0.45F * fade));
      int edge = s > 0 ? mix(0xFF000000, this.rarity.color, 0.35F + 0.15F * (float) Math.sin(s / 220.0)) : 0xFF000000;
      if (this.high) this.vignette(g, w, h, edge, 0.85F * fade);

      // Screen shake: builds while the totem charges, a big hit when it snaps.
      float shake = 0;
      if (t > RISE && t < SNAP) shake = (float) Math.pow((t - RISE) / (float) (SNAP - RISE), 2) * texel * 0.35F;
      if (s >= 0) shake = (6F + 2F * this.rarity.ordinal()) * (float) Math.exp(-s / 170.0);
      float sx = (float) Math.sin(t * 0.083) * shake, sy = (float) Math.cos(t * 0.117) * shake;
      g.pose().pushMatrix();
      g.pose().translate(sx, sy);

      if (s < 0) {
         this.rising(g, w, h, cx, cy, texel, t);
      } else {
         this.burst(g, font, w, h, cx, cy, texel, s, out);
      }
      g.pose().popMatrix();

      // Flash: white, then the rarity colour.
      if (s >= 0 && s < 300) {
         float a = s < 40 ? 0.7F : 0.7F * (float) Math.pow(1 - (s - 40) / 260F, 2);
         g.fill(0, 0, w, h, withAlpha(mix(0xFFFFFFFF, this.rarity.color, s / 160F), a));
      }
      // Cinematic bars.
      int bar = (int) (h * 0.085F * fade);
      if (bar > 0) {
         g.fill(0, 0, w, bar, 0xFF000000);
         g.fill(0, h - bar, w, h, 0xFF000000);
         if (s > 0) {
            int line = withAlpha(this.rarity.color, 0.8F * out);
            g.fill(0, bar, w, bar + 1, line);
            g.fill(0, h - bar - 1, w, h - bar, line);
         }
      }
   }

   private void rising(GuiGraphicsExtractor g, int w, int h, float cx, float cy, float texel, long t) {
      float scale, squash = 1, rot;
      float px = cx, py = cy;
      if (t < RISE) {
         // Same path as Minecraft's totem animation, stopped where the totem is closest to the camera.
         float p = t / (float) RISE;
         float f = p * 0.27F;
         float f1 = f * f, f2 = f * f1;
         float f3 = 10.25F * f2 * f1 - 24.95F * f1 * f1 + 25.5F * f2 - 13.8F * f1 + 4.0F * f;
         float f4 = f3 * Mth.PI;
         // Minecraft's path, eased into the centre, facing forward and upright by the end so it flows on without a jump.
         float settle = p < 0.55F ? 0 : (p - 0.55F) / 0.45F;
         settle = settle * settle * (3 - 2 * settle);
         scale = texel * END_DEPTH / (10F - 9F * Mth.sin(f4));
         float drift = Math.abs(Mth.sin(f4 * 2F)) * (1 - settle);
         px += this.offX * (w / 4F) * drift;
         py += this.offY * (h / 4F) * drift;
         float spin = 900F * Math.abs(Mth.sin(f4));
         spin = Mth.lerp(settle, spin, Math.round(spin / 360F) * 360F);
         squash = Mth.cos(spin * Mth.DEG_TO_RAD);
         rot = 6F * Mth.cos(f * 8F) * Mth.DEG_TO_RAD * (1 - settle);
      } else {
         float k = (t - RISE) / (float) (SNAP - RISE);
         scale = texel * (1 + 0.04F * k);
         py += (float) Math.sin((t - RISE) / 160.0) * texel * 0.3F * Mth.sin(k * Mth.PI);
         rot = (float) Math.sin(t * 0.06) * 0.05F * k;
         // Glow gathering behind it and energy pulled in from all around.
         if (this.high) {
            this.glow(g, cx, cy, texel * this.th * (0.6F + 0.9F * k), this.rarity.color, 0.35F + 0.55F * k);
            this.inwardParticles(g, cx, cy, Math.min(w, h), t);
         }
      }
      if (this.high) this.glow(g, px, py, scale * this.th * 0.7F, GOLD[0], 0.25F);
      float sq = Math.max(0.06F, Math.abs(squash));
      g.pose().pushMatrix();
      g.pose().translate(px, py);
      g.pose().rotate(rot);
      g.pose().scale(scale * sq, scale);
      if (this.tex != null) {
         g.pose().translate(-this.tw / 2F, -this.th / 2F);
         float heat = t > RISE ? (t - RISE) / (float) (SNAP - RISE) : 0;
         heat = heat * heat * (0.55F + 0.25F * (float) Math.sin(t / 45.0));
         this.texels(g, 0, false, 1F, heat);
      } else {
         g.pose().scale(this.th / 16F, this.th / 16F);
         g.item(TOTEM, -8, -8);
      }
      g.pose().popMatrix();
   }

   private void burst(GuiGraphicsExtractor g, Font font, int w, int h, float cx, float cy, float texel, long s, float out) {
      float big = Math.min(w, h);
      // The drop starts tiny deep inside the opened totem and flies up at the screen, ending big.
      float fly = Mth.clamp((s - DROP_AT) / (float) DROP_LEN, 0F, 1F);
      float near = 1 - (float) Math.pow(1 - fly, 4);
      float appear = s < DROP_AT ? 0 : near;
      if (this.high) {
         // Shockwaves.
         this.ring(g, cx, cy, big * 0.9F * easeOutCubic(s / 700F), 6F * (1 - s / 700F) + 1, withAlpha(0xFFFFFFFF, 1 - s / 700F));
         if (s > 110) this.ring(g, cx, cy, big * 0.7F * easeOutCubic((s - 110) / 800F), 4F * (1 - (s - 110) / 800F) + 1, withAlpha(this.rarity.color, 1 - (s - 110) / 800F));
         long arrive = s - DROP_AT - DROP_LEN;
         if (arrive > 0 && arrive < 700) this.ring(g, cx, cy, big * 0.55F * easeOutCubic(arrive / 700F), 3F * (1 - arrive / 700F) + 1, withAlpha(mix(this.rarity.color, 0xFFFFFFFF, 0.5F), 1 - arrive / 700F));
         // Light behind the drop.
         this.rays(g, cx, cy, big * 0.62F * appear, s, out);
         this.glow(g, cx, cy, texel * 11 * appear, this.rarity.color, 0.5F * out);
         this.glow(g, cx, cy, texel * 5 * Math.max(appear, s < DROP_AT ? 0.6F : 0), 0xFFFFFFFF, 0.4F * out);
         this.embers(g, w, h, s, out);
      }
      // The two halves tumble away, with loose pixels flying off the break.
      if (this.tex != null) {
         this.halves(g, cx, cy, texel, s, w, h);
         if (this.high) this.debris(g, cx, cy, texel, s, h);
      } else {
         this.fallbackHalves(g, cx, cy, texel, s, w);
      }
      if (this.high) {
         this.sparks(g, cx, cy, big, s);
         this.confetti(g, w, h, s, out);
      }
      if (s >= DROP_AT) {
         float itemScale = texel * this.th / 16F * Mth.lerp(near, 0.1F, 1.3F) * (0.3F + 0.7F * out);
         float bob = fly >= 1 ? (float) Math.sin((s - DROP_AT - DROP_LEN) / 300.0) * texel * 0.5F : 0;
         float rise = (1 - near) * texel * 3;
         g.pose().pushMatrix();
         g.pose().translate(cx, cy + bob + rise);
         g.pose().rotate((float) Math.sin(s / 520.0) * 0.1F + (1 - near) * 2.5F);
         g.pose().scale(itemScale, itemScale);
         g.item(this.drop, -8, -8);
         g.pose().popMatrix();
         if (this.high) this.stars(g, font, cx, cy + bob, texel * this.th * 0.6F, s - DROP_AT - DROP_LEN, out);
      }
      this.text(g, font, w, cx, cy + texel * this.th * 0.72F + 12, s - TEXT_AT, out);
   }

   private void embers(GuiGraphicsExtractor g, int w, int h, long s, float out) {
      float sec = s / 1000F;
      for (float[] p : this.embers) {
         float y = h * 1.1F - ((sec * p[1] + p[3]) % 1.2F) * h;
         float x = p[0] * w + (float) Math.sin(sec * 1.7F + p[5]) * w * 0.02F;
         float flicker = 0.5F + 0.5F * (float) Math.sin(sec * 9 + p[5] * 3);
         int size = (int) p[4] + 1;
         g.fill((int) x, (int) y, (int) x + size, (int) y + size, withAlpha((int) p[2], out * (0.35F + 0.5F * flicker) * Math.min(1, sec * 2)));
      }
   }

   /** The totem's texels (run-merged per row): side 0 = all, -1 = left half, 1 = right half, skipping debris. */
   private void texels(GuiGraphicsExtractor g, int side, boolean skipChips, float alpha, float white) {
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
               int col = white > 0.01F ? mix(runColor, 0xFFFFFFFF, white) : runColor;
               g.fill(runStart, y, x, y + 1, alpha >= 1 ? col : withAlpha(col, alpha));
               runStart = -1;
            }
            if (runStart < 0 && c != 0) {
               runStart = x;
               runColor = c;
            }
         }
      }
   }

   private void halves(GuiGraphicsExtractor g, float cx, float cy, float texel, long s, int w, int h) {
      if (s > 1300) return;
      float sec = s / 1000F;
      for (int side = -1; side <= 1; side += 2) {
         float[] pv = side < 0 ? this.pivotL : this.pivotR;
         // A quick pop apart, then flung out and up, tumbling, pulled down by gravity.
         float pop = easeOutCubic(s / 90F) * 1.5F;
         float x = cx + (pv[0] - this.tw / 2F) * texel + side * (pop * texel + sec * w * 0.55F);
         float y = cy + (pv[1] - this.th / 2F) * texel - sec * h * 0.45F + 0.5F * h * 1.6F * sec * sec;
         float ang = side * (sec * 4.2F + sec * sec * 2F);
         float sc = texel * (1.04F + sec * 0.25F);
         g.pose().pushMatrix();
         g.pose().translate(x, y);
         g.pose().rotate(ang);
         g.pose().scale(sc, sc);
         g.pose().translate(-pv[0], -pv[1]);
         this.texels(g, side, true, Mth.clamp((1300 - s) / 500F, 0F, 1F), Math.max(0, 0.6F - s / 300F));
         g.pose().popMatrix();
      }
   }

   private void debris(GuiGraphicsExtractor g, float cx, float cy, float texel, long s, int h) {
      float sec = s / 1000F;
      for (float[] d : this.debris) {
         if (s > d[6]) continue;
         float x = cx + (d[0] + 0.5F - this.tw / 2F) * texel + d[2] * h * 0.6F * sec;
         float y = cy + (d[1] + 0.5F - this.th / 2F) * texel + d[3] * h * 0.6F * sec + 0.5F * h * 2.2F * sec * sec;
         float a = 1 - s / d[6];
         g.pose().pushMatrix();
         g.pose().translate(x, y);
         g.pose().rotate(d[5] * sec);
         g.pose().scale(texel, texel);
         g.fill(0, 0, 1, 1, withAlpha((int) d[4], a));
         g.pose().popMatrix();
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

   private void vignette(GuiGraphicsExtractor g, int w, int h, int color, float strength) {
      FxTextures.draw(g, FxTextures.VIGNETTE, FxTextures.VIG_SIZE, FxTextures.VIG_SIZE, 0, 0, w, h, withAlpha(color, strength));
   }

   /** Soft round glow. */
   private void glow(GuiGraphicsExtractor g, float x, float y, float r, int color, float alpha) {
      if (r < 1 || alpha <= 0.01F) return;
      FxTextures.draw(g, FxTextures.GLOW, FxTextures.GLOW_SIZE, FxTextures.GLOW_SIZE, x - r, y - r, 2 * r, 2 * r, withAlpha(color, alpha));
   }

   private void ring(GuiGraphicsExtractor g, float cx, float cy, float r, float thick, int color) {
      if (r < 2 || alpha(color) < 4) return;
      int segs = 48;
      float len = Mth.TWO_PI * r / segs + 1.5F;
      for (int i = 0; i < segs; i++) {
         g.pose().pushMatrix();
         g.pose().translate(cx, cy);
         g.pose().rotate(i * Mth.TWO_PI / segs);
         g.pose().translate(r, -len / 2F);
         g.pose().scale(Math.max(1, thick), len);
         g.fill(0, 0, 1, 1, color);
         g.pose().popMatrix();
      }
   }

   private void rays(GuiGraphicsExtractor g, float cx, float cy, float len, long s, float out) {
      if (len < 1) return;
      int rays = 10 + Math.min(this.rarity.ordinal(), 6);
      for (int layer = 0; layer < 2; layer++) {
         int col = layer == 0 ? this.rarity.color : mix(this.rarity.color, 0xFFFFFFFF, 0.65F);
         float dir = layer == 0 ? 1 : -1.6F;
         float l = len * (layer == 0 ? 1F : 0.65F);
         g.pose().pushMatrix();
         g.pose().translate(cx, cy);
         g.pose().rotate(dir * s / 3000F + layer * 0.2F);
         for (int i = 0; i < rays; i++) {
            float li = l * (0.75F + 0.25F * (float) Math.sin(s / 240.0 + i * 1.7));
            g.pose().pushMatrix();
            g.pose().rotate(i * Mth.TWO_PI / rays);
            FxTextures.draw(g, FxTextures.RAY, FxTextures.RAY_W, FxTextures.RAY_H, 0, -li * 0.07F, li, li * 0.14F, withAlpha(col, (layer == 0 ? 0.55F : 0.45F) * out));
            g.pose().popMatrix();
         }
         g.pose().popMatrix();
      }
   }

   private void inwardParticles(GuiGraphicsExtractor g, float cx, float cy, float big, long t) {
      for (float[] p : this.inward) {
         float k = (t - p[5]) / p[3];
         if (k < 0 || k > 1) continue;
         for (int trail = 0; trail < 3; trail++) {
            float kk = Math.max(0, k - trail * 0.05F);
            float r = big * 0.5F * p[1] * (1 - kk) * (1 - kk);
            float x = cx + (float) Math.cos(p[0]) * r, y = cy + (float) Math.sin(p[0]) * r;
            int size = (int) p[4] + (trail == 0 ? 1 : 0);
            g.fill((int) x, (int) y, (int) x + size, (int) y + size, withAlpha((int) p[2], (0.9F - trail * 0.3F) * Math.min(1, k * 4)));
         }
      }
   }

   private void sparks(GuiGraphicsExtractor g, float cx, float cy, float big, long s) {
      for (float[] p : this.sparks) {
         float life = s - p[5];
         if (life < 0 || life > p[3]) continue;
         float a = 1 - life / p[3];
         for (int trail = 0; trail < 3; trail++) {
            float tt = Math.max(0, life - trail * 22) / 1000F;
            float dist = big * 0.5F * p[1] * (1 - (float) Math.exp(-tt * 3.2F));
            float x = cx + (float) Math.cos(p[0]) * dist, y = cy + (float) Math.sin(p[0]) * dist + 0.5F * big * 0.5F * tt * tt;
            int size = Math.max(1, (int) p[4] + (trail == 0 ? 1 : 0) - trail / 2);
            g.fill((int) x, (int) y, (int) x + size, (int) y + size, withAlpha((int) p[2], a * (1 - trail * 0.22F)));
         }
      }
   }

   private void confetti(GuiGraphicsExtractor g, int w, int h, long s, float out) {
      for (float[] p : this.confetti) {
         float life = (s - p[5]) / 1000F;
         if (life < 0) continue;
         float y = -10 + life * h * p[1];
         if (y > h + 10) continue;
         float x = p[0] * w + (float) Math.sin(life * 2.4F + p[3]) * w * 0.03F;
         float flip = Math.abs((float) Math.cos(life * p[6] + p[3]));
         g.pose().pushMatrix();
         g.pose().translate(x, y);
         g.pose().rotate(p[3] + life * 2F);
         g.pose().scale(Math.max(0.15F, flip) * p[4], p[4] * 0.6F);
         g.fill(-1, -1, 1, 1, withAlpha(flip > 0.5F ? (int) p[2] : mix((int) p[2], 0xFF000000, 0.35F), out));
         g.pose().popMatrix();
      }
   }

   private void stars(GuiGraphicsExtractor g, Font font, float cx, float cy, float r, long s, float out) {
      if (s < 0) return;
      for (float[] p : this.stars) {
         if (s < p[5] - 250) continue;
         float life = (s - p[5] + 250) % (p[3] + 400);
         if (life > p[3]) continue;
         float tw = Mth.sin(life / p[3] * Mth.PI);
         float x = cx + (float) Math.cos(p[0] + s / 4000F) * r * p[1], y = cy + (float) Math.sin(p[0] + s / 4000F) * r * p[1] * 0.8F;
         g.pose().pushMatrix();
         g.pose().translate(x, y);
         g.pose().scale(0.6F + tw * 1.4F, 0.6F + tw * 1.4F);
         g.text(font, "✦", -font.width("✦") / 2, -4, withAlpha((int) p[2], tw * out), false);
         g.pose().popMatrix();
      }
   }

   private void text(GuiGraphicsExtractor g, Font font, int w, float cx, float y, long s, float out) {
      if (s < 150) return;
      String[] letters = this.letters;
      if (letters.length == 0) return;
      // The drop's name in giant letters that drop in one by one and settle, glowing in the rarity's colour.
      float target = this.textSize * (0.75F + 0.08F * Math.min(this.rarity.ordinal(), 6));
      int full = 0;
      for (String l : letters) full += font.width(l);
      target = Math.min(target, w * 0.9F / Math.max(1, full));
      float leave = 1 - out;
      float left = cx - full * target / 2F;
      float pen = 0;
      long now = System.currentTimeMillis();
      float sweep = ((s - 900 + 18000) % 1800) / 1800F * (letters.length + 6) - 3;
      for (int i = 0; i < letters.length; i++) {
         String ch = letters[i];
         float cw = font.width(ch);
         float k = Mth.clamp((s - 150 - i * 32) / 230F, 0F, 1F);
         if (k <= 0) break;
         float land = easeOutBack(k);
         float ls = target * (1 + (1 - k) * 0.7F) * (1 + leave * 0.25F);
         float wave = k >= 1 ? (float) Math.sin(s / 260.0 + i * 0.55) * target * 0.6F : 0;
         float lx = cx + (left - cx + (pen + cw / 2F) * target) * (1 + leave * 0.25F);
         float ly = y - (1 - land) * target * 10 + wave - leave * target * 4;
         int col = this.rarity.rainbow ? 0xFF000000 | Mth.hsvToRgb(((now % 2400) / 2400F + i * 0.05F) % 1F, 0.6F, 1F) : this.rarity.color;
         float shine = Math.max(0, 1 - Math.abs(i - sweep) / 2.2F);
         col = mix(col, 0xFFFFFFFF, shine * 0.6F + (1 - k) * 0.5F);
         float a = Math.min(1, k * 1.8F) * out;
         if (a >= 0.03F) {
            int glowCol = withAlpha(mix(this.rarity.color, 0xFF000000, 0.25F), a * 0.55F);
            g.pose().pushMatrix();
            g.pose().translate(lx, ly);
            g.pose().scale(ls, ls);
            for (int o = 0; o < 4; o++) {
               int ox = o == 0 ? -1 : o == 1 ? 1 : 0, oy = o == 2 ? -1 : o == 3 ? 1 : 0;
               g.text(font, ch, (int) (-cw / 2) + ox, oy, glowCol, false);
            }
            g.text(font, ch, (int) (-cw / 2), 0, withAlpha(col, a), true);
            g.pose().popMatrix();
         }
         pen += cw;
      }
      // What kind of drop, above, spaced out, with lines growing out of it.
      float k2 = Mth.clamp((s - 400) / 350F, 0F, 1F);
      if (k2 > 0) {
         float sc = Math.max(1.4F, target * 0.38F);
         String kind = this.kindText;
         float kw = font.width(kind) * sc;
         float ky = y - 13 * sc - 6;
         float a = k2 * out * (0.85F + 0.15F * (float) Math.sin(s / 150.0));
         g.pose().pushMatrix();
         g.pose().translate(cx, ky);
         g.pose().scale(sc, sc);
         int kx = -font.width(kind) / 2;
         int dark = withAlpha(0xFF000000, a * 0.6F);
         g.text(font, kind, kx - 1, 0, dark, false);
         g.text(font, kind, kx + 1, 0, dark, false);
         g.text(font, kind, kx, -1, dark, false);
         g.text(font, kind, kx, 1, dark, false);
         g.text(font, kind, kx, 0, withAlpha(mix(this.dropColor, 0xFFFFFFFF, 0.15F), a), false);
         g.pose().popMatrix();
         float line = easeOutCubic(k2) * w * 0.16F;
         int lc = withAlpha(this.dropColor, a * 0.8F);
         int ly = (int) (ky + 4 * sc);
         g.fill((int) (cx - kw / 2 - 8 - line), ly, (int) (cx - kw / 2 - 8), ly + 1, lc);
         g.fill((int) (cx + kw / 2 + 8), ly, (int) (cx + kw / 2 + 8 + line), ly + 1, lc);
      }
      // A line under the name: the book (for an enchant) and what the drop is worth.
      String under = this.underLine();
      if (under != null) {
         float k3 = Mth.clamp((s - 600) / 300F, 0F, 1F);
         if (k3 > 0) {
            float sc = Math.max(1.2F, target * 0.34F);
            g.pose().pushMatrix();
            g.pose().translate(cx, y + 11 * target + 4 - (1 - easeOutCubic(k3)) * 4);
            g.pose().scale(sc, sc);
            g.text(font, under, -font.width(under) / 2, 0, withAlpha(0xFFFFFFFF, k3 * out), true);
            g.pose().popMatrix();
         }
      }
   }
}

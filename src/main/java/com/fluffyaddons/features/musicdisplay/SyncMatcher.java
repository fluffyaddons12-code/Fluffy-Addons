package com.fluffyaddons.features.musicdisplay;

import java.util.Arrays;
import java.util.List;

/**
 * Finds how far a timed copy of the lyrics is off from the song being heard. Everything heard so far counts, not just
 * the last few seconds: each 20 ms of sound adds a little evidence for or against every possible shift, using two
 * clues: sounds starting where lines and words start, and the voice being there while something is sung.
 */
final class SyncMatcher {
   static final int BIN = 20;
   /** How far (ms) a player's report and a lyric copy together may be off; some players report over 2 s late. */
   static final int RANGE = 5000;
   /** Sound bands per 20 ms step from the helper (each as centre and side level). */
   static final int BANDS = 4;
   /** Older evidence fades with about this half-life, so a player that shifts mid-song is followed. */
   private static final double KEEP = Math.pow(0.5, BIN / 90000.0);

   /** One possible way to line the lyrics up: lyric time = song time * rate + centre + the shift found by ear. */
   record Option(List<Lyrics.Line> lines, double rate, long center, int range) {
      /** Tells the same copy apart from others when the song is played again. */
      String sig() {
         long first = -1L;
         long last = -1L;
         for (Lyrics.Line l : this.lines) {
            if (!l.instrumental()) {
               first = first < 0L ? l.time() : first;
               last = l.time();
            }
         }
         return first + ":" + last + ":" + Math.round(this.rate * 1000.0) + ":" + this.center;
      }
   }

   /** The best shift in ms, how well it fits, and whether it stands out enough to be trusted. */
   record Result(double lag, double score, double need, boolean sure) {
   }

   final Option option;
   /** A sung word is heard as a start slightly after it begins (ms). */
   private static final double ATTACK = 30.0;

   private final int lags;
   private final float[] onset;
   private final float[] sing;
   private final double[] so;
   private final double[] no;
   private final double[] sv;
   private final double[] nv;
   private double ao;
   private double av;
   private double heard;

   SyncMatcher(Option o) {
      this.option = o;
      this.lags = o.range() / BIN;
      int n = 2 * this.lags + 1;
      this.so = new double[n];
      this.no = new double[n];
      this.sv = new double[n];
      this.nv = new double[n];
      long last = 0L;
      for (Lyrics.Line l : o.lines()) {
         last = Math.max(last, Math.max(l.time(), l.end()));
      }
      int size = (int)Math.min(200000L, last / BIN + 500L);
      this.onset = new float[size];
      this.sing = new float[size];
      List<Lyrics.Line> ls = o.lines();
      for (int i = 0; i < ls.size(); i++) {
         Lyrics.Line l = ls.get(i);
         if (l.instrumental() || l.text().isBlank() || l.time() < 0L) {
            continue;
         }
         pulse(l.time(), 1.0F);
         long next = i + 1 < ls.size() ? ls.get(i + 1).time() : Long.MAX_VALUE;
         long end = Math.min(next, l.end() > l.time() ? l.end() : l.time() + 3000L);
         // Estimated word times are only rough, so they count for much less than real ones.
         float w = l.wordEnd() != null ? 0.6F : 0.15F;
         if (l.wordTime() != null) {
            for (int k = 1; k < l.wordTime().length; k++) {
               pulse(l.wordTime()[k], w);
            }
         }
         for (int b = (int)(l.time() / BIN); b < Math.min(size, end / BIN); b++) {
            this.sing[b] = 1.0F;
         }
      }
      // The same smoothing the sound goes through, so both sides look alike.
      highPass(this.onset, 100);
      highPass(this.sing, 400);
   }

   private void pulse(long at, float w) {
      int c = (int)(at / BIN);
      for (int b = Math.max(0, c - 7); b <= Math.min(this.onset.length - 1, c + 7); b++) {
         double d = (b * (double)BIN - at) / 50.0;
         this.onset[b] = Math.max(this.onset[b], w * (float)Math.exp(-0.5 * d * d));
      }
   }

   private static void highPass(float[] x, int bins) {
      float m = 0.0F;
      for (int i = 0; i < x.length; i++) {
         m += (x[i] - m) / bins;
         x[i] -= m;
      }
   }

   /** Adds one 20 ms step heard at {@code songPos} ms into the song. */
   void add(double songPos, float on, float level) {
      int at = (int)Math.round((songPos * this.option.rate() + this.option.center()) / BIN) - this.lags;
      this.ao = this.ao * KEEP + on * on;
      this.av = this.av * KEEP + level * level;
      this.heard = this.heard * KEEP + 1.0;
      for (int k = 0; k < this.so.length; k++) {
         int b = at + k;
         float o = 0.0F;
         float s = 0.0F;
         if (b >= 0 && b < this.onset.length) {
            o = this.onset[b];
            s = this.sing[b];
         }
         this.so[k] = this.so[k] * KEEP + on * o;
         this.no[k] = this.no[k] * KEEP + o * o;
         this.sv[k] = this.sv[k] * KEEP + level * s;
         this.nv[k] = this.nv[k] * KEEP + s * s;
      }
   }

   /** How far this player's reports usually are off, or NaN when that isn't known yet. Shifts far from it need more proof. */
   double usual = Double.NaN;

   private double odd(int k) {
      if (Double.isNaN(this.usual) || this.option.center() != 0L) {
         return 0.0;
      }
      double off = Math.abs((k - this.lags) * BIN + ATTACK - this.usual * this.option.rate());
      return Math.max(0.0, Math.min(1.0, (off - 400.0) / 2000.0));
   }

   /** Null until enough has been heard. */
   Result best() {
      if (this.heard < 400.0) {
         return null;
      }
      int n = this.so.length;
      double mo = Arrays.stream(this.no).average().orElse(0.0) * 0.5 + 1.0;
      double mv = Arrays.stream(this.nv).average().orElse(0.0) * 0.5 + 10.0;
      double[] s = new double[n];
      int top = 0;
      for (int k = 0; k < n; k++) {
         double a = this.so[k] / Math.sqrt((this.ao + 1.0) * (this.no[k] + mo));
         double b = this.sv[k] / Math.sqrt((this.av + 1.0) * (this.nv[k] + mv));
         s[k] = a + 0.5 * b - 0.03 * this.odd(k);
         if (s[k] > s[top]) {
            top = k;
         }
      }
      double second = Double.NEGATIVE_INFINITY;
      for (int k = 0; k < n; k++) {
         if (Math.abs(k - top) > 10) {
            second = Math.max(second, s[k]);
         }
      }
      // Between two steps: the top of the curve through the best step and its neighbours.
      double frac = 0.0;
      if (top > 0 && top < n - 1) {
         double d = s[top - 1] - 2.0 * s[top] + s[top + 1];
         if (d < 0.0) {
            frac = Math.max(-0.5, Math.min(0.5, 0.5 * (s[top - 1] - s[top + 1]) / d));
         }
      }
      double gap = (s[top] - second) / s[top];
      // A chance match gets weaker the more is heard, so little sound (or many shifts to pick from) needs a better fit.
      double need = Math.max(0.13, 0.95 / Math.sqrt(this.heard * BIN / 1000.0)) * (1.0 + 0.1 * Math.log(this.option.range() / 2500.0))
         * (Double.isNaN(this.usual) || this.option.center() != 0L ? 1.0 : 0.88 + 0.27 * this.odd(top));
      // Far from the usual shift, the first seconds alone don't count: a chance match there would throw the lyrics off.
      boolean enough = this.heard >= 1000.0 || !Double.isNaN(this.usual) && this.odd(top) < 0.3;
      boolean sure = enough && top > 0 && top < n - 1 && s[top] > need && gap > 0.15;
      return new Result((top - this.lags + frac) * BIN + ATTACK, s[top], need, sure);
   }

   /** Turns the helper's band levels into the two clues. Keeps a little history, so feed it steps in order. */
   static final class Ear {
      private final float[][] hist = new float[6][BANDS];
      private int seen;
      private float onMean;
      private float onVar = 1.0F;
      private float lvMean;
      private float lvVar = 1.0F;
      float on;
      float level;

      void reset() {
         this.seen = 0;
      }

      /**
       * One step: {@code v} holds centre and side level per band (dB * 10), starting at {@code i}. Afterwards
       * {@link #on} and {@link #level} describe the step 2 before this one (it needs to look slightly ahead).
       */
      boolean step(int[] v, int i) {
         float[] cur = this.hist[this.seen % 6];
         float lv = 0.0F;
         for (int b = 0; b < BANDS; b++) {
            // Singing sits in the centre of the mix; guitars, synths and crowds are spread to the sides.
            double c = Math.pow(10.0, v[i + b * 2] / 100.0);
            double side = Math.pow(10.0, v[i + b * 2 + 1] / 100.0);
            cur[b] = (float)(10.0 * Math.log10(Math.max(c - side, c * 0.05) + 1.0E-7));
         }
         this.seen++;
         if (this.seen < 6) {
            return false;
         }
         float flux = 0.0F;
         for (int b = 0; b < BANDS; b++) {
            float after = this.at(1)[b] + this.at(0)[b] + this.at(2)[b];
            float before = this.at(3)[b] + this.at(4)[b] + this.at(5)[b];
            flux += Math.max(0.0F, Math.min(12.0F, (after - before) / 3.0F));
            lv += this.at(2)[b];
         }
         boolean first = this.seen == 6;
         if (first) {
            this.onMean = flux;
            this.lvMean = lv;
         }
         this.onMean += (flux - this.onMean) / 100.0F;
         float d = flux - this.onMean;
         this.onVar += (d * d - this.onVar) / 300.0F;
         this.lvMean += (lv - this.lvMean) / 400.0F;
         float e = lv - this.lvMean;
         this.lvVar += (e * e - this.lvVar) / 600.0F;
         this.on = clip(d / (float)Math.sqrt(this.onVar + 0.05F));
         this.level = clip(e / (float)Math.sqrt(this.lvVar + 1.0F));
         return true;
      }

      private float[] at(int back) {
         return this.hist[(this.seen - 1 - back) % 6];
      }

      private static float clip(float x) {
         return Math.max(-3.0F, Math.min(3.0F, x));
      }
   }
}

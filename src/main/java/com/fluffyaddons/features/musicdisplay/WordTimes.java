package com.fluffyaddons.features.musicdisplay;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Gets each lyric word its real start and length from a word-timed copy of the song. */
final class WordTimes {
   /** A word stays lit through a gap up to this long; many sources end a word when its last letter starts. */
   private static final long HOLD = 1200L;
   private static final long TAIL = 800L;

   private WordTimes() {
   }

   private record Token(String text, int line, int at, long start, long end) {
   }

   private static boolean ownSyllable(char c) {
      return c >= '\u3041' && c <= '\u30FA' || c >= '\u4E00' && c <= '\u9FFF' || c >= '\uAC00' && c <= '\uD7A3';
   }

   /** The words of all sung lines; Japanese, Chinese and Korean are split per character, since copies group them differently. */
   private static List<Token> tokens(List<Lyrics.Line> ls) {
      List<Token> out = new ArrayList<>();
      for (int i = 0; i < ls.size(); i++) {
         Lyrics.Line l = ls.get(i);
         if (l.instrumental() || l.wordAt() == null) {
            continue;
         }
         for (int k = 0; k < l.wordAt().length; k++) {
            int from = l.wordAt()[k];
            int to = k + 1 < l.wordAt().length ? l.wordAt()[k + 1] : l.text().length();
            long t0 = l.wordTime()[k];
            long t1 = l.wordEnd() != null ? l.wordEnd()[k] : k + 1 < l.wordAt().length ? l.wordTime()[k + 1] : l.end();
            int first = out.size();
            int start = -1;
            StringBuilder sb = new StringBuilder();
            for (int c = from; c <= to; c++) {
               char ch = c < to ? l.text().charAt(c) : ' ';
               boolean cut = Character.isWhitespace(ch) || ch == '-' || ownSyllable(ch);
               if (cut && !sb.isEmpty()) {
                  out.add(new Token(sb.toString(), i, start, t0, t1));
                  sb.setLength(0);
               }
               if (ownSyllable(ch)) {
                  out.add(new Token(String.valueOf(ch), i, c, t0, t1));
               } else if (Character.isLetterOrDigit(ch)) {
                  if (sb.isEmpty()) {
                     start = c;
                  }
                  sb.append(Character.toLowerCase(ch));
               }
            }
            // Several pieces share the word's time by length.
            int n = out.size() - first;
            if (n > 1) {
               int total = 0;
               for (int j = first; j < out.size(); j++) {
                  total += out.get(j).text().length();
               }
               int done = 0;
               for (int j = first; j < out.size(); j++) {
                  Token t = out.get(j);
                  long a = t0 + (t1 - t0) * done / total;
                  done += t.text().length();
                  out.set(j, new Token(t.text(), t.line(), t.at(), a, t0 + (t1 - t0) * done / total));
               }
            }
         }
      }
      return out;
   }

   private static int same(String a, String b) {
      if (a.equals(b)) {
         return 3;
      }
      int n = Math.min(a.length(), b.length());
      int p = 0;
      while (p < n && a.charAt(p) == b.charAt(p)) {
         p++;
      }
      return p >= 3 && p * 3 >= Math.max(a.length(), b.length()) * 2 ? 2 : 0; // runnin / running
   }

   /** For each token of {@code a} the matching one of {@code b} in order, or -1. */
   private static int[] match(List<Token> a, List<Token> b) {
      int n = a.size();
      int m = b.size();
      int[] out = new int[n];
      Arrays.fill(out, -1);
      if ((long)n * m > 16_000_000L) {
         return out;
      }
      byte[] from = new byte[(n + 1) * (m + 1)];
      int[] prev = new int[m + 1];
      int[] cur = new int[m + 1];
      for (int i = 1; i <= n; i++) {
         for (int j = 1; j <= m; j++) {
            int s = same(a.get(i - 1).text(), b.get(j - 1).text());
            // A run of matching words beats the same words picked from all over the song.
            int go = s == 0 ? -1 : prev[j - 1] + s * 2 + (i > 1 && j > 1 && from[(i - 1) * (m + 1) + j - 1] == 1 ? 1 : 0);
            if (go >= prev[j] && go >= cur[j - 1]) {
               cur[j] = go;
               from[i * (m + 1) + j] = 1;
            } else if (prev[j] >= cur[j - 1]) {
               cur[j] = prev[j];
               from[i * (m + 1) + j] = 2;
            } else {
               cur[j] = cur[j - 1];
               from[i * (m + 1) + j] = 3;
            }
         }
         int[] t = prev;
         prev = cur;
         cur = t;
         Arrays.fill(cur, 0);
      }
      for (int i = n, j = m; i > 0 && j > 0;) {
         byte f = from[i * (m + 1) + j];
         if (f == 1) {
            out[--i] = --j;
         } else if (f == 2) {
            i--;
         } else {
            j--;
         }
      }
      return out;
   }

   /**
    * {@code base} with the word times of {@code words}, matched word by word, so it doesn't matter where either copy
    * breaks its lines or whether one was timed for another cut. Lines without a match keep their estimate. Null when
    * the two hardly have the same words.
    */
   static List<Lyrics.Line> align(List<Lyrics.Line> base, List<Lyrics.Line> words) {
      List<Token> a = tokens(base);
      List<Token> b = tokens(words);
      int[] hit = match(a, b);
      int hits = 0;
      for (int h : hit) {
         hits += h >= 0 ? 1 : 0;
      }
      if (a.isEmpty() || hits < 4 || hits * 5 < a.size() * 2) {
         return null;
      }
      int n = base.size();
      int[] first = new int[n + 1];
      Arrays.fill(first, a.size());
      for (int i = a.size() - 1; i >= 0; i--) {
         first[a.get(i).line()] = i;
      }
      for (int i = n - 1; i >= 0; i--) {
         first[i] = Math.min(first[i], first[i + 1]);
      }
      // How far each line sits from the word copy. Line times are tapped in by hand, so neighbours even them out.
      long[] shift = new long[n];
      Arrays.fill(shift, Long.MIN_VALUE);
      for (int i = 0; i < n; i++) {
         if (first[i] < first[i + 1] && hit[first[i]] >= 0) {
            shift[i] = base.get(i).time() - b.get(hit[first[i]]).start();
         }
      }
      List<Lyrics.Line> out = new ArrayList<>(base);
      for (int i = 0; i < n; i++) {
         int from = first[i];
         int count = first[i + 1] - from;
         int got = 0;
         int one = -1;
         for (int k = from; k < from + count; k++) {
            if (hit[k] >= 0) {
               got++;
               one = one < 0 ? k : one;
            }
         }
         if (count == 0 || got * 2 < count) {
            continue;
         }
         Lyrics.Line l = base.get(i);
         long by = near(shift, i);
         if (by == Long.MIN_VALUE) {
            by = l.time() - b.get(hit[one]).start();
         }
         long[] t = new long[count];
         long[] e = new long[count];
         int[] at = new int[count];
         Arrays.fill(t, -1L);
         for (int k = 0; k < count; k++) {
            at[k] = a.get(from + k).at();
            if (hit[from + k] >= 0) {
               t[k] = b.get(hit[from + k]).start() + by;
               e[k] = b.get(hit[from + k]).end() + by;
            }
         }
         // Words only this copy has: spread between their neighbours like the estimate would.
         for (int k = 0; k < count; k++) {
            if (t[k] >= 0L) {
               continue;
            }
            int next = k;
            while (next < count && t[next] < 0L) {
               next++;
            }
            long e0 = a.get(from + k).start();
            if (k == 0) {
               long back = Math.min(t[next], a.get(from + next).start() - e0);
               t[0] = t[next] - Math.max(0L, back);
            } else if (next == count) {
               t[k] = Math.max(e[k - 1], t[k - 1] + 80L);
            } else {
               long p0 = a.get(from + k - 1).start();
               long p1 = Math.max(p0 + 1L, a.get(from + next).start());
               t[k] = t[k - 1] + (t[next] - t[k - 1]) * (e0 - p0) / (p1 - p0);
            }
            e[k] = t[k] + Math.max(80L, a.get(from + k).end() - e0);
         }
         // A match from another part of the song can't be right: words of one line follow each other.
         boolean ok = Math.abs(t[0] - l.time()) < 2500L;
         for (int k = 1; k < count; k++) {
            ok &= t[k] >= t[k - 1] && t[k] - t[k - 1] < 9000L;
         }
         if (ok) {
            at[0] = 0;
            out.set(i, new Lyrics.Line(Math.max(0L, t[0]), l.text(), false, at, t, Math.max(e[count - 1], t[count - 1]), e));
         }
      }
      return hold(breaks(out));
   }

   /** Moves the breaks between lines to where the singing really stops, and drops those that were only guessed. */
   private static List<Lyrics.Line> breaks(List<Lyrics.Line> ls) {
      List<Lyrics.Line> out = new ArrayList<>();
      for (int i = 0; i < ls.size(); i++) {
         Lyrics.Line l = ls.get(i);
         Lyrics.Line before = out.isEmpty() ? null : out.get(out.size() - 1);
         if (l.instrumental() && before != null && before.wordEnd() != null) {
            long from = Math.max(l.time(), before.end() + TAIL);
            long to = i + 1 < ls.size() ? ls.get(i + 1).time() : l.end();
            if (from != l.time()) {
               if (to - from < 3000L) {
                  continue;
               }
               l = new Lyrics.Line(from, l.text(), true, l.wordAt(), new long[]{from}, to);
            }
         }
         out.add(l);
      }
      return out;
   }

   /** The middle value of the shifts around line {@code i}, or the line's own when they disagree (another cut starts here). */
   private static long near(long[] shift, int i) {
      long[] v = new long[7];
      int n = 0;
      for (int k = Math.max(0, i - 3); k <= Math.min(shift.length - 1, i + 3); k++) {
         if (shift[k] != Long.MIN_VALUE) {
            v[n++] = shift[k];
         }
      }
      if (n == 0) {
         return Long.MIN_VALUE;
      }
      Arrays.sort(v, 0, n);
      long mid = v[n / 2];
      return shift[i] != Long.MIN_VALUE && Math.abs(shift[i] - mid) > 1200L ? shift[i] : mid;
   }

   /** Keeps lines in order and real word times lit until the next word starts, unless there is a real pause. */
   static List<Lyrics.Line> hold(List<Lyrics.Line> ls) {
      List<Lyrics.Line> out = new ArrayList<>(ls);
      long next = Long.MAX_VALUE;
      for (int i = ls.size() - 1; i >= 0; i--) {
         Lyrics.Line l = ls.get(i);
         if (l.instrumental()) {
            next = l.time();
            continue;
         }
         if (l.wordEnd() == null || l.wordTime() == null) {
            next = l.time();
            continue;
         }
         int n = l.wordTime().length;
         long[] t = l.wordTime().clone();
         long[] e = l.wordEnd().clone();
         long room = next == Long.MAX_VALUE ? Long.MAX_VALUE : next - t[0];
         if (room > 0L && t[n - 1] - t[0] >= room) {
            double s = room * 0.95 / (t[n - 1] - t[0] + 1.0);
            for (int k = n - 1; k >= 0; k--) {
               e[k] = t[0] + Math.round((e[k] - t[0]) * s);
               t[k] = t[0] + Math.round((t[k] - t[0]) * s);
            }
         }
         for (int k = 0; k < n; k++) {
            long until = k + 1 < n ? t[k + 1] : next;
            long gap = until == Long.MAX_VALUE ? Long.MAX_VALUE : until - e[k];
            e[k] = k + 1 < n && gap <= HOLD ? until : gap <= 0L ? Math.max(t[k], until) : e[k] + Math.min(gap, TAIL);
         }
         out.set(i, new Lyrics.Line(l.time(), l.text(), false, l.wordAt(), t, e[n - 1], e));
         next = l.time();
      }
      return out;
   }
}

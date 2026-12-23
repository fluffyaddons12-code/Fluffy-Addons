package com.fluffyaddons.features.chatreplacements;

import java.util.ArrayList;
import java.util.List;

/**
 * The look of a chat line, written as the line itself:
 * <pre>
 * *        at least one character of anything
 * ~        exactly one character
 * {a|b}    one of these
 * ^ and $  the message starts / ends here; without them the text may stand anywhere
 * </pre>
 * Matching is plain text search from the right, so a long list of these stays cheap.
 */
final class LinePattern {
   private final boolean fromStart;
   private final boolean toEnd;
   /** The fixed texts between the stars. */
   private final String[] texts;
   /** What was picked from the first {a|b}. */
   private final String picked;

   private LinePattern(String written, String picked) {
      String s = written;
      this.fromStart = s.startsWith("^");
      if (this.fromStart) s = s.substring(1);
      this.toEnd = s.endsWith("$");
      if (this.toEnd) s = s.substring(0, s.length() - 1);
      this.texts = s.split("\\*", -1);
      this.picked = picked;
   }

   /** One pattern for every way through the {a|b} choices. */
   static List<LinePattern> of(String written) {
      List<LinePattern> all = new ArrayList<>();
      expand(written, null, all);
      return all;
   }

   private static void expand(String s, String picked, List<LinePattern> to) {
      int open = s.indexOf('{');
      if (open < 0) {
         to.add(new LinePattern(s, picked));
         return;
      }
      int close = s.indexOf('}', open);
      for (String choice : s.substring(open + 1, close).split("\\|", -1)) {
         expand(s.substring(0, open) + choice + s.substring(close + 1), picked == null ? choice : picked, to);
      }
   }

   static boolean any(List<LinePattern> patterns, String[] lines) {
      for (LinePattern p : patterns) {
         if (p.match(lines) != null) return true;
      }
      return false;
   }

   /** A message's lines. A line break at the very end doesn't start another. */
   static String[] lines(String message) {
      return (message.endsWith("\n") ? message.substring(0, message.length() - 1) : message).split("\n", -1);
   }

   /** What stood in for each star in the first line that fits, or null. */
   String[] match(String[] lines) {
      int first = this.toEnd ? lines.length - 1 : 0;
      int last = this.fromStart ? 0 : lines.length - 1;
      for (int i = first; i <= last; i++) {
         String[] stars = this.matchLine(lines[i]);
         if (stars != null) return stars;
      }
      return null;
   }

   private String[] matchLine(String line) {
      String[] stars = new String[this.texts.length - 1];
      int right = line.length();
      for (int i = this.texts.length - 1; i >= 0; i--) {
         String text = this.texts[i];
         boolean end = i == stars.length;
         int at;
         if (i == 0 && this.fromStart) {
            // Must end where the first star begins, with something left for it.
            at = 0;
            if (text.length() > right || end && this.toEnd && text.length() != line.length() || !fits(line, 0, text)) return null;
         } else if (end && (this.toEnd || text.isEmpty())) {
            at = line.length() - text.length();
            if (at < 0 || !fits(line, at, text)) return null;
         } else {
            at = lastIndexOf(line, text, right - text.length());
            if (at < 0) return null;
         }
         if (!end) stars[i] = line.substring(at + text.length(), right + 1);
         // The star before this text needs a character.
         right = at - 1;
      }
      return stars;
   }

   private static int lastIndexOf(String line, String text, int from) {
      if (text.indexOf('~') < 0) return line.lastIndexOf(text, from);
      for (int at = from; at >= 0; at--) {
         if (fits(line, at, text)) return at;
      }
      return -1;
   }

   private static boolean fits(String line, int at, String text) {
      if (text.indexOf('~') < 0) return line.startsWith(text, at);
      if (at + text.length() > line.length()) return false;
      for (int i = 0; i < text.length(); i++) {
         if (text.charAt(i) != '~' && text.charAt(i) != line.charAt(at + i)) return false;
      }
      return true;
   }

   /** Fills "$1", "$2"... with what the stars stood for, and "{}" with the choice that was picked. */
   String fill(String text, String[] stars) {
      String out = this.picked == null ? text : text.replace("{}", this.picked);
      for (int i = 0; i < stars.length; i++) out = out.replace("$" + (i + 1), stars[i]);
      return out;
   }
}

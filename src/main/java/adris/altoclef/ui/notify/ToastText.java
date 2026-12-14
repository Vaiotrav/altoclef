package adris.altoclef.ui.notify;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * Text fitting shared by the in-game toast/Activity tab (measured with Minecraft's font) and the Java2D mocks (measured
 * with the same glyph widths). Pure Java.
 */
public final class ToastText {
   /** ASCII on purpose: the game's default font has no '…'. */
   public static final String ELLIPSIS = "...";

   private ToastText() {
   }

   /** {@code s} cut to fit {@code maxWidth}, ending in "..." when cut. */
   public static String ellipsize(String s, int maxWidth, ToIntFunction<String> width) {
      if (s == null || s.isEmpty()) {
         return "";
      }

      if (width.applyAsInt(s) <= maxWidth) {
         return s;
      }

      int room = maxWidth - width.applyAsInt(ELLIPSIS);
      if (room <= 0) {
         return "";
      }

      int lo = 0;
      int hi = s.length();
      while (lo < hi) {
         int mid = (lo + hi + 1) >>> 1;
         if (width.applyAsInt(s.substring(0, mid)) <= room) {
            lo = mid;
         } else {
            hi = mid - 1;
         }
      }

      return s.substring(0, lo).stripTrailing() + ELLIPSIS;
   }

   /**
    * Greedy word wrap of one line to {@code maxWidth}; a word wider than a whole line is broken (from the current line on
    * when there is room). Leading spaces of the line are kept (indented reply lines stay indented). Never returns an
    * empty list.
    */
   public static List<String> wrap(String line, int maxWidth, ToIntFunction<String> width) {
      List<String> out = new ArrayList<>();
      String text = line == null ? "" : line;
      if (maxWidth <= 0 || width.applyAsInt(text) <= maxWidth) {
         out.add(text);
         return out;
      }

      int indentEnd = 0;
      while (indentEnd < text.length() && text.charAt(indentEnd) == ' ') {
         indentEnd++;
      }

      String firstIndent = text.substring(0, indentEnd);
      String nextIndent = text.substring(0, Math.min(indentEnd, 4));
      String current = firstIndent;
      boolean hasWord = false;
      for (String word : text.substring(indentEnd).split(" +")) {
         if (word.isEmpty()) {
            continue;
         }

         String candidate = hasWord ? current + " " + word : current + word;
         if (width.applyAsInt(candidate) <= maxWidth) {
            current = candidate;
            hasWord = true;
            continue;
         }

         if (hasWord && width.applyAsInt(nextIndent + word) <= maxWidth
            && (width.applyAsInt(current) >= maxWidth / 4 || !breakable(word))) {
            // The word goes whole to the next line, unless that leaves a nearly empty line behind ("at" alone before a
            // stack frame) and the word is code that can be broken after a '.' or '('.
            out.add(current);
            current = nextIndent + word;
            continue;
         }

         // A word wider than a whole line (a stack frame, a path), or code after a lone short word: break it, from this
         // line on when a good part of it is still free, after a '.', '(' or '/' when there is one near the end.
         if (hasWord) {
            String head = current + " ";
            if (maxWidth - width.applyAsInt(head) >= maxWidth / 4) {
               current = head;
            } else {
               out.add(current);
               current = nextIndent;
            }
         }

         String rest = word;
         while (width.applyAsInt(current + rest) > maxWidth) {
            int cut = breakPoint(rest, fitChars(current, rest, maxWidth, width));
            out.add(current + rest.substring(0, cut));
            rest = rest.substring(cut);
            current = nextIndent;
         }

         current = current + rest;
         hasWord = true;
      }

      if (hasWord || out.isEmpty()) {
         out.add(current);
      }

      return out;
   }

   /** Characters after which a long word (a stack frame, a path) is broken, when there is one near the end of a line. */
   private static final String BREAK_AFTER = ".(/\\-_:,$";

   private static boolean breakable(String word) {
      for (int i = 0; i < word.length() - 1; i++) {
         if (BREAK_AFTER.indexOf(word.charAt(i)) >= 0) {
            return true;
         }
      }

      return false;
   }

   /** Where to cut {@code word} when {@code fit} chars fit: after the last break character in the second half, else at fit. */
   private static int breakPoint(String word, int fit) {
      for (int i = fit; i > fit / 2; i--) {
         if (BREAK_AFTER.indexOf(word.charAt(i - 1)) >= 0) {
            return i;
         }
      }

      return fit;
   }

   /** How many chars of {@code word} fit after {@code prefix}: at least 1, so wrapping always makes progress. */
   private static int fitChars(String prefix, String word, int maxWidth, ToIntFunction<String> width) {
      int n = 1;
      while (n < word.length() && width.applyAsInt(prefix + word.substring(0, n + 1)) <= maxWidth) {
         n++;
      }

      return n;
   }

   /**
    * Split a free-form message into a toast's two lines {title, detail} ("" when there is no detail): the first two
    * lines of a multi-line message; a short line as it is; otherwise at the first ": " or ". " whose head fits on the
    * title line ("Type a goto target first: x y z, ..." becomes "Type a goto target first" / "x y z, ..."); otherwise
    * word-wrapped, the rest going to the detail line (which the toast cuts with "..." if needed).
    */
   public static String[] split(String text, int maxWidth, ToIntFunction<String> width) {
      String clean = ActivityLog.clean(text);
      String[] lines = clean.split("\n");
      if (lines.length >= 2) {
         return new String[]{lines[0].strip(), lines[1].strip()};
      }

      String s = clean.strip();
      if (width.applyAsInt(s) <= maxWidth) {
         return new String[]{s, ""};
      }

      for (String sep : new String[]{": ", ". "}) {
         int i = s.indexOf(sep);
         if (i > 0) {
            String head = sep.equals(". ") ? s.substring(0, i + 1) : s.substring(0, i);
            String tail = s.substring(i + sep.length()).strip();
            if (!tail.isEmpty() && width.applyAsInt(head) <= maxWidth) {
               return new String[]{head, tail};
            }
         }
      }

      List<String> wrapped = wrap(s, maxWidth, width);
      String rest = String.join(" ", wrapped.subList(1, wrapped.size())).strip();
      return new String[]{wrapped.get(0).strip(), rest};
   }

   /** "45 s", "3 min 5 s", "2 h 4 min", "less than 1 s". */
   public static String duration(long ms) {
      if (ms < 1000) {
         return "less than 1 s";
      }

      long s = ms / 1000;
      if (s < 60) {
         return s + " s";
      }

      long m = s / 60;
      if (m < 60) {
         long rest = s % 60;
         return rest == 0 ? m + " min" : m + " min " + rest + " s";
      }

      long h = m / 60;
      long rest = m % 60;
      return rest == 0 ? h + " h" : h + " h " + rest + " min";
   }

   /** First line of {@code s} ("" for null). */
   public static String firstLine(String s) {
      if (s == null) {
         return "";
      }

      int nl = s.indexOf('\n');
      return nl < 0 ? s : s.substring(0, nl);
   }
}

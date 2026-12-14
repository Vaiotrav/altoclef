package adris.altoclef.ui.autopilot.layout;

import java.util.ArrayList;
import java.util.List;

/** Word wrap and shortening with "...", measured with the real font. */
public final class Text {
   public static final String ELLIPSIS = "...";

   private Text() {
   }

   /** Shorten to fit {@code width}, ending in "..." when something was cut. */
   public static String fit(Measure m, String text, int width) {
      String s = text == null ? "" : text;
      if (m.width(s) <= width) {
         return s;
      }

      int dots = m.width(ELLIPSIS);
      if (width <= dots) {
         return "";
      }

      int lo = 0;
      int hi = s.length();
      while (lo < hi) {
         int mid = (lo + hi + 1) / 2;
         if (m.width(s.substring(0, mid)) + dots <= width) {
            lo = mid;
         } else {
            hi = mid - 1;
         }
      }

      return s.substring(0, lo).stripTrailing() + ELLIPSIS;
   }

   /** Like {@link #fit} for bold text. */
   public static String fitBold(Measure m, String text, int width) {
      return fit(m::boldWidth, text, width);
   }

   /** Wrap into lines of at most {@code width}; very long words are broken. Newlines start new lines. */
   public static List<String> wrap(Measure m, String text, int width) {
      List<String> out = new ArrayList<>();
      if (text == null || text.isEmpty() || width <= 0) {
         return out;
      }

      for (String para : text.split("\n", -1)) {
         StringBuilder line = new StringBuilder();
         for (String word : para.split(" ")) {
            if (word.isEmpty()) {
               continue;
            }

            String candidate = line.isEmpty() ? word : line + " " + word;
            if (m.width(candidate) <= width) {
               line.setLength(0);
               line.append(candidate);
               continue;
            }

            if (!line.isEmpty()) {
               out.add(line.toString());
               line.setLength(0);
            }

            String w = word;
            while (m.width(w) > width && w.length() > 1) {
               int cut = w.length() - 1;
               while (cut > 1 && m.width(w.substring(0, cut)) > width) {
                  cut--;
               }

               out.add(w.substring(0, cut));
               w = w.substring(cut);
            }

            line.append(w);
         }

         out.add(line.toString());
      }

      while (!out.isEmpty() && out.getLast().isEmpty()) {
         out.removeLast();
      }

      return out;
   }

   /** Wrap, keeping at most {@code maxLines}; the last kept line ends in "..." when text was dropped. */
   public static List<String> wrap(Measure m, String text, int width, int maxLines) {
      List<String> all = wrap(m, text, width);
      if (all.size() <= maxLines || maxLines <= 0) {
         return maxLines <= 0 ? List.of() : all;
      }

      List<String> kept = new ArrayList<>(all.subList(0, maxLines));
      String last = kept.get(maxLines - 1);
      String rest = String.join(" ", all.subList(maxLines - 1, all.size()));
      kept.set(maxLines - 1, fit(m, rest.length() > last.length() ? rest + " " + ELLIPSIS : last, width));
      if (!kept.get(maxLines - 1).endsWith(ELLIPSIS)) {
         kept.set(maxLines - 1, fit(m, last + ELLIPSIS, width));
      }

      return kept;
   }
}

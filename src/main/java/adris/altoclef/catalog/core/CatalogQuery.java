package adris.altoclef.catalog.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Search text and filters of the Catalog screen. Empty/null filters match everything. */
public final class CatalogQuery {
   public String text = "";
   /** farm, build, decoration, utility, other; null = any. */
   public String category;
   public SizeClass size;
   /** easy, medium, hard; null = any. */
   public String difficulty;
   /** Only entries tested in game (gametest) or designed and checked (design-only). */
   public boolean verifiedOnly;
   /** Only entries with a file AltoClef can build. */
   public boolean buildableOnly;
   /** A source id; null = any. */
   public String sourceId;

   public boolean matches(CatalogEntry e) {
      if (this.category != null && !this.category.equals(e.categoryGroup())) {
         return false;
      }

      if (this.size != null && this.size != e.sizeClass()) {
         return false;
      }

      if (this.difficulty != null && !this.difficulty.equals(e.difficulty)) {
         return false;
      }

      if (this.verifiedOnly && !("gametest".equals(e.verified) || "design-only".equals(e.verified))) {
         return false;
      }

      if (this.buildableOnly && !e.buildable()) {
         return false;
      }

      if (this.sourceId != null && !this.sourceId.equals(e.sourceId)) {
         return false;
      }

      String q = this.text == null ? "" : this.text.strip().toLowerCase(Locale.ROOT);
      if (q.isEmpty()) {
         return true;
      }

      String hay = haystack(e);
      for (String word : q.split("\\s+")) {
         if (!hay.contains(word)) {
            return false;
         }
      }

      return true;
   }

   /** Matching entries, best first: name hits, then tested ones, then easy ones, then by name. */
   public List<CatalogEntry> apply(List<CatalogEntry> all) {
      List<CatalogEntry> out = new ArrayList<>();
      for (CatalogEntry e : all) {
         if (this.matches(e)) {
            out.add(e);
         }
      }

      String q = this.text == null ? "" : this.text.strip().toLowerCase(Locale.ROOT);
      out.sort(Comparator.<CatalogEntry>comparingInt(e -> q.isEmpty() || e.name.toLowerCase(Locale.ROOT).contains(q) ? 0 : 1)
         .thenComparingInt(CatalogQuery::verifiedRank)
         .thenComparingInt(CatalogQuery::difficultyRank)
         .thenComparing(e -> e.name.toLowerCase(Locale.ROOT))
         .thenComparing(CatalogEntry::key));
      return out;
   }

   static int verifiedRank(CatalogEntry e) {
      return switch (e.verified) {
         case "gametest" -> 0;
         case "design-only" -> 1;
         default -> 2;
      };
   }

   static int difficultyRank(CatalogEntry e) {
      return switch (e.difficulty) {
         case "easy" -> 0;
         case "medium" -> 1;
         case "hard" -> 2;
         default -> 3;
      };
   }

   private static String haystack(CatalogEntry e) {
      StringBuilder sb = new StringBuilder();
      sb.append(e.name).append(' ').append(e.category).append(' ').append(e.description).append(' ').append(e.author).append(' ');
      for (String t : e.tags) {
         sb.append(t).append(' ');
      }

      for (String m : e.outputPerHour.keySet()) {
         sb.append(m.replace('_', ' ')).append(' ');
      }

      return sb.toString().toLowerCase(Locale.ROOT);
   }
}

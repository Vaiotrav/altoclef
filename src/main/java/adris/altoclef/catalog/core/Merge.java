package adris.altoclef.catalog.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Puts the entries of all sources together. The same file listed twice is shown once: the earlier source wins. */
public final class Merge {
   private Merge() {
   }

   /** {@code sources} in priority order (library, your lists, community repositories). */
   public static List<CatalogEntry> merge(List<List<CatalogEntry>> sources) {
      List<CatalogEntry> out = new ArrayList<>();
      Set<String> files = new HashSet<>();
      Set<String> keys = new HashSet<>();
      for (List<CatalogEntry> list : sources) {
         for (CatalogEntry e : list) {
            String file = e.primaryFile();
            String norm = file == null ? null : file.toLowerCase(Locale.ROOT);
            if (norm != null && !files.add(norm)) {
               continue;
            }

            if (!keys.add(e.key())) {
               continue;
            }

            out.add(e);
         }
      }

      return out;
   }
}

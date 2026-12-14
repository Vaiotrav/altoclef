package adris.altoclef.catalog.core;

import java.util.Locale;
import java.util.Map;

/**
 * Open licenses that allow using, copying and building from shared files (SPDX ids). A GitHub repository is used as a
 * catalog source only when GitHub reports one of these for it.
 */
public final class Licenses {
   private static final Map<String, String> OPEN = Map.ofEntries(
      Map.entry("cc0-1.0", "CC0 1.0 (public domain)"),
      Map.entry("unlicense", "The Unlicense (public domain)"),
      Map.entry("0bsd", "Zero-Clause BSD"),
      Map.entry("mit", "MIT"),
      Map.entry("mit-0", "MIT No Attribution"),
      Map.entry("isc", "ISC"),
      Map.entry("bsd-2-clause", "BSD 2-Clause"),
      Map.entry("bsd-3-clause", "BSD 3-Clause"),
      Map.entry("apache-2.0", "Apache 2.0"),
      Map.entry("zlib", "zlib"),
      Map.entry("cc-by-4.0", "CC BY 4.0 (credit the author)"),
      Map.entry("cc-by-sa-4.0", "CC BY-SA 4.0 (credit the author, share alike)"),
      Map.entry("cc-by-3.0", "CC BY 3.0 (credit the author)"),
      Map.entry("cc-by-sa-3.0", "CC BY-SA 3.0 (credit the author, share alike)"),
      Map.entry("mpl-2.0", "Mozilla Public License 2.0"),
      Map.entry("lgpl-3.0", "GNU LGPL 3.0"),
      Map.entry("gpl-3.0", "GNU GPL 3.0"),
      Map.entry("wtfpl", "WTFPL")
   );

   private Licenses() {
   }

   public static boolean isOpen(String spdxId) {
      return spdxId != null && OPEN.containsKey(spdxId.strip().toLowerCase(Locale.ROOT));
   }

   /** "CC0-1.0" -> "CC0 1.0 (public domain)"; unknown ids are shown as they are. */
   public static String describe(String spdxId) {
      if (spdxId == null || spdxId.isBlank()) {
         return "no license given";
      }

      return OPEN.getOrDefault(spdxId.strip().toLowerCase(Locale.ROOT), spdxId.strip());
   }
}

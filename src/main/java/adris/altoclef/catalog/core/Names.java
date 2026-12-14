package adris.altoclef.catalog.core;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Small text helpers for catalog entries made from file names. */
public final class Names {
   private static final Pattern MC_VERSION = Pattern.compile("(?i)\\bmc\\s?(\\d+\\.\\d+(?:\\.\\d+)?)");
   private static final Pattern PLAIN_VERSION = Pattern.compile("(?<![\\d.vV])(1\\.\\d{1,2}(?:\\.\\d{1,2})?|2\\d\\.\\d{1,2}(?:\\.\\d{1,2})?)(?![\\d.]*\\d*k)");
   private static final Pattern FLAT_SIZE = Pattern.compile("(?<!\\d)(\\d{1,3})\\s?[xX]\\s?(\\d{1,3})(?![\\d])");

   private Names() {
   }

   /** "circle-10x10" -> "Circle 10x10"; "129k_ObsidianFarm_End" -> "129k ObsidianFarm End". */
   public static String pretty(String fileBase) {
      String s = fileBase == null ? "" : fileBase.strip();
      s = s.replace('_', ' ');
      if (!s.contains(" ")) {
         s = s.replace('-', ' ');
      }

      s = s.replaceAll("\\s+", " ").strip();
      if (s.isEmpty()) {
         return "Unnamed";
      }

      return Character.toUpperCase(s.charAt(0)) + s.substring(1);
   }

   private static final java.util.regex.Pattern MADE_BY = java.util.regex.Pattern.compile("(?i)\\bby\\s+([^()]{2,40}?)\\s*(?:\\([^)]*\\)\\s*)*$");

   /** "TNT Duper by Mercury" -> "Mercury"; "Mob Switch by Scorpio (Block Stream)" -> "Scorpio"; "" when no "by someone" at the end. */
   public static String madeBy(String name) {
      if (name == null) {
         return "";
      }

      java.util.regex.Matcher m = MADE_BY.matcher(name.replace('_', ' ').strip());
      return m.find() ? m.group(1).strip() : "";
   }

   /** File name without extension. */
   public static String base(String fileName) {
      int dot = fileName.lastIndexOf('.');
      return dot > 0 ? fileName.substring(0, dot) : fileName;
   }

   public static String extension(String fileName) {
      int dot = fileName.lastIndexOf('.');
      return dot > 0 ? fileName.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
   }

   /** Lower-case id for a path: "Files/Ghast Cobble/Ghast Cobble 115.2k.litematic" -> "ghast-cobble-ghast-cobble-115-2k". */
   public static String slug(String path) {
      String s = path == null ? "" : path.toLowerCase(Locale.ROOT);
      int dot = s.lastIndexOf('.');
      if (dot > s.lastIndexOf('/')) {
         s = s.substring(0, dot);
      }

      s = s.replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
      return s.isEmpty() ? "entry" : s;
   }

   /** A name safe as a file name on every system. */
   public static String safeFileName(String name) {
      String s = name == null ? "" : name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]+", "_").strip();
      s = s.replaceAll("^\\.+", "");
      if (s.length() > 80) {
         s = s.substring(0, 80).strip();
      }

      return s.isEmpty() ? "schematic" : s;
   }

   /** "Gemini-TNT-v1.4.1+mc1.21" -> "1.21"; "Dual Core UTF Plexi 1.20+ (TNT)" -> "1.20"; "" when none. */
   public static String versionIn(String text) {
      if (text == null) {
         return "";
      }

      Matcher m = MC_VERSION.matcher(text);
      if (m.find()) {
         return m.group(1);
      }

      m = PLAIN_VERSION.matcher(text);
      return m.find() ? m.group(1) : "";
   }

   /** "circle-15x15" -> {15, 1, 15} (a flat footprint); null when the name has no "AxB". */
   public static int[] flatSizeIn(String text) {
      if (text == null) {
         return null;
      }

      Matcher m = FLAT_SIZE.matcher(text);
      if (!m.find()) {
         return null;
      }

      int a = Integer.parseInt(m.group(1));
      int b = Integer.parseInt(m.group(2));
      return a > 0 && b > 0 ? new int[]{a, 1, b} : null;
   }
}

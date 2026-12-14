package adris.altoclef.catalog.core;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Reads a catalog {@code index.json} (format 1). Unknown fields are ignored; a broken entry is skipped with a warning
 * instead of failing the whole list. File and preview paths are resolved against where the index is.
 */
public final class IndexParser {
   public static final int FORMAT = 1;
   private static final ObjectMapper JSON = new ObjectMapper();

   /** What came out of one index: the usable entries and one line per problem. */
   public record Result(List<CatalogEntry> entries, List<String> warnings, String error) {
      public boolean ok() {
         return this.error == null;
      }
   }

   private IndexParser() {
   }

   public static Result parse(String json, String location) {
      List<CatalogEntry> entries = new ArrayList<>();
      List<String> warnings = new ArrayList<>();
      JsonNode root;
      try {
         root = JSON.readTree(json);
      } catch (Exception e) {
         return new Result(entries, warnings, "not valid JSON (" + firstLine(e.getMessage()) + ")");
      }

      if (root == null || !root.isObject()) {
         return new Result(entries, warnings, "not a catalog index");
      }

      int format = root.path("format").asInt(-1);
      if (format != FORMAT) {
         return new Result(entries, warnings, format < 0 ? "no \"format\" field" : "format " + format + " is not supported (this AltoClef reads format 1)");
      }

      JsonNode list = root.path("entries");
      if (!list.isArray()) {
         return new Result(entries, warnings, "no \"entries\" list");
      }

      Set<String> ids = new HashSet<>();
      int index = 0;
      for (JsonNode node : list) {
         index++;
         try {
            CatalogEntry e = entry(node, location, warnings);
            if (e == null) {
               continue;
            }

            if (!ids.add(e.id)) {
               warnings.add("entry " + index + ": id '" + e.id + "' is used twice; the second one is skipped");
               continue;
            }

            entries.add(e);
         } catch (RuntimeException ex) {
            warnings.add("entry " + index + ": skipped (" + firstLine(ex.getMessage()) + ")");
         }
      }

      return new Result(entries, warnings, null);
   }

   private static CatalogEntry entry(JsonNode n, String location, List<String> warnings) {
      if (!n.isObject()) {
         warnings.add("an entry is not an object");
         return null;
      }

      CatalogEntry e = new CatalogEntry();
      e.id = text(n, "id");
      if (e.id.isEmpty()) {
         warnings.add("an entry has no id");
         return null;
      }

      e.name = text(n, "name");
      if (e.name.isEmpty()) {
         e.name = e.id;
      }

      e.category = text(n, "category").toLowerCase(Locale.ROOT);
      if (e.category.isEmpty()) {
         e.category = "build";
      }

      for (JsonNode t : n.path("tags")) {
         if (t.isTextual() && !t.asText().isBlank()) {
            e.tags.add(t.asText().strip());
         }
      }

      e.description = text(n, "description");
      JsonNode files = n.path("files");
      if (files.isObject()) {
         for (Iterator<Map.Entry<String, JsonNode>> it = files.fields(); it.hasNext(); ) {
            Map.Entry<String, JsonNode> f = it.next();
            String kind = f.getKey().toLowerCase(Locale.ROOT);
            if (!f.getValue().isTextual() || !(kind.equals("litematic") || kind.equals("schem") || kind.equals("schematic"))) {
               continue;
            }

            String resolved = Locations.resolve(location, f.getValue().asText());
            if (resolved == null) {
               warnings.add(e.id + ": file '" + f.getValue().asText() + "' is not allowed here (only https, or paths next to the list)");
            } else {
               e.files.put(kind, resolved);
            }
         }
      }

      JsonNode size = n.path("size");
      if (size.isArray() && size.size() == 3 && size.get(0).canConvertToInt() && size.get(1).canConvertToInt() && size.get(2).canConvertToInt()) {
         int[] s = {size.get(0).asInt(), size.get(1).asInt(), size.get(2).asInt()};
         if (s[0] > 0 && s[1] > 0 && s[2] > 0) {
            e.size = s;
         }
      }

      JsonNode materials = n.path("materials");
      if (materials.isObject()) {
         for (Iterator<Map.Entry<String, JsonNode>> it = materials.fields(); it.hasNext(); ) {
            Map.Entry<String, JsonNode> m = it.next();
            if (m.getValue().isNumber() && m.getValue().asInt() > 0) {
               e.materials.merge(bare(m.getKey()), m.getValue().asInt(), Integer::sum);
            }
         }
      }

      for (JsonNode r : n.path("requirements")) {
         if (r.isTextual() && !r.asText().isBlank()) {
            e.requirements.add(r.asText().strip());
         }
      }

      JsonNode out = n.path("outputPerHour");
      if (out.isObject()) {
         for (Iterator<Map.Entry<String, JsonNode>> it = out.fields(); it.hasNext(); ) {
            Map.Entry<String, JsonNode> m = it.next();
            if (m.getValue().isNumber() && m.getValue().asDouble() > 0) {
               e.outputPerHour.put(bare(m.getKey()), m.getValue().asDouble());
            }
         }
      }

      e.outputSource = oneOf(text(n, "outputSource"), "", "gametest", "estimate");
      e.difficulty = oneOf(text(n, "difficulty"), "", "easy", "medium", "hard");
      e.verified = oneOf(text(n, "verified"), "untested", "gametest", "design-only", "untested");
      JsonNode previews = n.path("previews");
      if (previews.isObject()) {
         for (String view : List.of("front", "top", "iso")) {
            JsonNode p = previews.path(view);
            if (p.isTextual()) {
               String resolved = Locations.resolve(location, p.asText());
               if (resolved != null) {
                  e.previews.put(view, resolved);
               }
            }
         }
      }

      e.author = text(n, "author");
      e.license = text(n, "license");
      e.minecraft = text(n, "minecraft");
      String src = text(n, "sourceUrl");
      e.sourceUrl = src.toLowerCase(Locale.ROOT).startsWith("https://") || src.toLowerCase(Locale.ROOT).startsWith("http://") ? src : "";
      return e;
   }

   /** "minecraft:iron_ingot" -> "iron_ingot"; other namespaces stay as they are. */
   public static String bare(String id) {
      String s = id == null ? "" : id.strip().toLowerCase(Locale.ROOT);
      return s.startsWith("minecraft:") ? s.substring("minecraft:".length()) : s;
   }

   private static String text(JsonNode n, String field) {
      JsonNode v = n.path(field);
      return v.isTextual() ? v.asText().strip() : v.isNumber() ? v.asText() : "";
   }

   private static String oneOf(String value, String fallback, String... allowed) {
      String v = value.toLowerCase(Locale.ROOT);
      for (String a : allowed) {
         if (a.equals(v)) {
            return a;
         }
      }

      return fallback;
   }

   private static String firstLine(String s) {
      if (s == null) {
         return "?";
      }

      int nl = s.indexOf('\n');
      return nl > 0 ? s.substring(0, nl) : s;
   }
}

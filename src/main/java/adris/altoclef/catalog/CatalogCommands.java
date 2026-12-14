package adris.altoclef.catalog;

import adris.altoclef.AltoClef;
import adris.altoclef.autopilot.core.ItemNames;
import adris.altoclef.catalog.core.CatalogEntry;
import adris.altoclef.catalog.core.CatalogQuery;
import adris.altoclef.catalog.core.Licenses;
import adris.altoclef.catalog.core.MaterialsCheck;
import adris.altoclef.catalog.core.SizeClass;
import adris.altoclef.ui.CommandDispatch;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * {@code @ap catalog ...}: the catalog from chat (the Catalog screen does the same with buttons).
 * <pre>
 * @ap catalog [search] [words] [farm|build|decoration|utility] [small|large] [tested]
 * @ap catalog show (number|id)       details, materials against what you have
 * @ap catalog get (number|id)        download, show where it goes
 * @ap catalog build | here | cancel  build it there, move the outline to where you look, forget it
 * @ap catalog refresh | sources
 * </pre>
 */
public final class CatalogCommands {
   public static final String USAGE = "catalog [words] | catalog show <n> | catalog get <n> | catalog build | catalog here | catalog cancel | catalog refresh | catalog sources";
   private static final int SHOWN = 10;
   private static List<String> lastResults = List.of();

   private CatalogCommands() {
   }

   public static void handle(AltoClef mod, List<String> words) {
      Catalog c = Catalog.get();
      String sub = words.isEmpty() ? "" : words.get(0).toLowerCase(Locale.ROOT);
      String ref = words.size() > 1 ? String.join(" ", words.subList(1, words.size())) : null;
      switch (sub) {
         case "show", "info" -> show(mod, ref);
         case "get" -> get(mod, ref);
         case "build", "confirm", "yes" -> mod.log(GetIt.get().confirm());
         case "here", "move" -> {
            if (GetIt.get().stage() == GetIt.Stage.READY) {
               GetIt.get().placeInFront();
               mod.log("Moved the outline to where you look: " + GetIt.get().where() + ".");
            } else {
               mod.log("Nothing waiting to be placed. " + p() + "ap catalog get <n> first.");
            }
         }
         case "cancel", "no" -> GetIt.get().cancel();
         case "refresh", "update" -> {
            c.refresh();
            mod.log(c.onlineChecksOn() ? "Looking online for catalog updates..." : "Online checks are off (checkCatalogUpdates in autopilot_settings.json); reloading saved lists.");
         }
         case "sources" -> sources(mod);
         case "search", "find", "list" -> search(mod, words.subList(1, words.size()));
         default -> search(mod, words);
      }
   }

   private static String p() {
      return CommandDispatch.prefix();
   }

   private static void search(AltoClef mod, List<String> words) {
      Catalog c = Catalog.get();
      c.ensureFresh();
      CatalogQuery q = new CatalogQuery();
      List<String> text = new ArrayList<>();
      for (String w : words) {
         String l = w.toLowerCase(Locale.ROOT);
         switch (l) {
            case "farm", "farms" -> q.category = "farm";
            case "build", "builds" -> q.category = "build";
            case "decoration", "decorations", "deco" -> q.category = "decoration";
            case "utility", "utilities" -> q.category = "utility";
            case "small" -> q.size = SizeClass.SMALL;
            case "large", "big" -> q.size = SizeClass.LARGE;
            case "tested", "verified" -> q.verifiedOnly = true;
            default -> text.add(w);
         }
      }

      q.text = String.join(" ", text);
      List<CatalogEntry> found = c.search(q);
      List<String> keys = new ArrayList<>();
      if (c.entries().isEmpty()) {
         mod.log(c.refreshing() ? "The catalog is still loading; try again in a moment." : "The catalog is empty. " + p() + "ap catalog sources shows why.");
         lastResults = keys;
         return;
      }

      mod.log(found.size() + " of " + c.entries().size() + " entries" + (c.refreshing() ? " (still loading)" : "") + ":");
      for (int i = 0; i < Math.min(SHOWN, found.size()); i++) {
         CatalogEntry e = found.get(i);
         keys.add(e.key());
         mod.log((i + 1) + ". " + line(e));
      }

      if (found.size() > SHOWN) {
         mod.log("... and " + (found.size() - SHOWN) + " more: add words to narrow it down.");
      }

      if (!found.isEmpty()) {
         mod.log(p() + "ap catalog show <number> for details, " + p() + "ap catalog get <number> to build one.");
      }

      lastResults = keys;
   }

   static String line(CatalogEntry e) {
      List<String> bits = new ArrayList<>();
      bits.add(e.categoryGroup());
      if (e.size != null) {
         bits.add(e.size[0] + "x" + e.size[1] + "x" + e.size[2]);
      }

      if (!e.difficulty.isEmpty()) {
         bits.add(e.difficulty);
      }

      bits.add(verifiedWord(e.verified));
      bits.add(e.sourceName);
      return e.name + " (" + String.join(", ", bits) + ")";
   }

   static String verifiedWord(String verified) {
      return switch (verified) {
         case "gametest" -> "tested";
         case "design-only" -> "checked design";
         default -> "untested";
      };
   }

   private static Optional<CatalogEntry> resolve(AltoClef mod, String ref) {
      if (ref == null || ref.isBlank()) {
         mod.log("Which one? Give its number from the last search, or its id.");
         return Optional.empty();
      }

      Optional<CatalogEntry> e = Optional.empty();
      try {
         int n = Integer.parseInt(ref.strip());
         if (n >= 1 && n <= lastResults.size()) {
            e = Catalog.get().find(lastResults.get(n - 1));
         }
      } catch (NumberFormatException ignored) {
      }

      if (e.isEmpty()) {
         e = Catalog.get().find(ref);
      }

      if (e.isEmpty()) {
         mod.log("Nothing called '" + ref + "' in the catalog. " + p() + "ap catalog <words> searches.");
      }

      return e;
   }

   private static void show(AltoClef mod, String ref) {
      Optional<CatalogEntry> found = resolve(mod, ref);
      if (found.isEmpty()) {
         return;
      }

      Catalog c = Catalog.get();
      CatalogEntry e = found.get();
      mod.log(e.name + " (" + e.categoryGroup() + (e.difficulty.isEmpty() ? "" : ", " + e.difficulty) + ", " + verifiedWord(e.verified) + ")");
      if (!e.description.isBlank()) {
         mod.log(e.description);
      }

      if (!e.tags.isEmpty()) {
         mod.log("Tags: " + String.join(", ", e.tags));
      }

      if (e.size != null) {
         mod.log("Size: " + e.sizeText() + " (width x height x length)");
      }

      for (Map.Entry<String, Double> out : e.outputPerHour.entrySet()) {
         mod.log("Makes about " + Math.round(out.getValue()) + " " + ItemNames.pretty(out.getKey()) + " per hour"
            + ("gametest".equals(e.outputSource) ? " (measured in a game test)" : " (estimate)") + ".");
      }

      if (!e.requirements.isEmpty()) {
         mod.log("Also needs: " + String.join(", ", e.requirements));
      }

      if (e.materialsKnown()) {
         MaterialsCheck.Summary s = c.materials(e);
         mod.log("Materials: you have " + s.haveTotal() + " of " + s.needTotal() + " (inventory + depot).");
         int shown = 0;
         for (MaterialsCheck.Row r : s.rows()) {
            if (shown++ >= 8) {
               mod.log("  ...");
               break;
            }

            mod.log("  " + ItemNames.pretty(r.item()) + ": " + r.have() + "/" + r.need() + (r.obtainable() ? "" : " (bring these yourself)"));
         }
      } else {
         mod.log("Materials: known once it is downloaded (" + p() + "ap catalog get " + e.id + ").");
      }

      String warning = c.versionWarning(e);
      if (!warning.isEmpty()) {
         mod.log(warning);
      }

      mod.log("By " + (e.author.isBlank() ? "unknown" : e.author) + ", " + Licenses.describe(e.license) + ". From: " + e.sourceName + ".");
      if (!e.sourceUrl.isBlank()) {
         mod.log("Page: " + e.sourceUrl);
      }
   }

   private static void get(AltoClef mod, String ref) {
      Optional<CatalogEntry> found = resolve(mod, ref);
      if (found.isEmpty()) {
         return;
      }

      mod.log("Getting " + found.get().name + "...");
      GetIt.get().start(found.get());
   }

   private static void sources(AltoClef mod) {
      Catalog c = Catalog.get();
      if (c.configProblem() != null) {
         mod.log(c.configProblem() + " (a copy was kept as .broken; defaults are used)");
      }

      for (SourceStatus s : c.statuses()) {
         mod.log(s.name() + ": " + s.message());
      }

      mod.log("Add lists in " + c.sourcesFile().getPath() + ", then " + p() + "ap catalog refresh.");
   }
}

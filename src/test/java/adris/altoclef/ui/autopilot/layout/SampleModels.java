package adris.altoclef.ui.autopilot.layout;

import adris.altoclef.autopilot.core.Plan;
import adris.altoclef.autopilot.core.Planner;
import adris.altoclef.autopilot.core.Snapshot;
import adris.altoclef.autopilot.core.Step;
import adris.altoclef.autopilot.core.StepStatus;
import adris.altoclef.autopilot.core.goals.GoalContext;
import adris.altoclef.autopilot.core.goals.Goals;
import adris.altoclef.autopilot.core.state.FarmRecord;
import adris.altoclef.autopilot.core.state.HistoryEntry;
import adris.altoclef.autopilot.core.state.Pos;
import adris.altoclef.catalog.core.CatalogEntry;
import adris.altoclef.catalog.core.IndexParser;
import adris.altoclef.catalog.core.MaterialsCheck;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Made-up but realistic screen contents for the layout tests and the mockups. */
final class SampleModels {
   static final long NOW = 1_800_000_000_000L;
   static final String ISO = "https://example.invalid/iron-farm/iso.png";
   static final String FRONT = "https://example.invalid/iron-farm/front.png";

   private SampleModels() {
   }

   /** Progress goal running, step 4 of 9, two farms, a long history, a catalog with an entry picked. */
   static UiModel running() {
      UiModel m = new UiModel();
      m.now = NOW;
      m.goals = Goals.all();
      m.mode = UiModel.Mode.RUNNING;
      m.goalId = "progress";
      Snapshot s = new Snapshot();
      s.now = NOW;
      s.inventory.put("oak_log", 12);
      Plan plan = Planner.create(Goals.byId("progress").orElseThrow(), Map.of(), s, GoalContext.defaults());
      List<Step> steps = plan.steps;
      for (int i = 0; i < steps.size(); i++) {
         Step st = steps.get(i);
         if (i < 3) {
            st.status = StepStatus.DONE;
         }
      }

      Step bed = byId(steps, "progress.bed");
      if (bed != null) {
         bed.status = StepStatus.SKIPPED;
         bed.note = "after 3 tries: no bed could be made (no wool nearby).";
      }

      Step iron = byId(steps, "progress.iron_tools");
      iron.status = StepStatus.RUNNING;
      iron.problems = 1;
      m.steps = steps;
      m.currentStepId = iron.id();
      m.stepsDone = (int)steps.stream().filter(x -> x.status == StepStatus.DONE).count();
      m.stepsSkipped = 1;
      m.nowTitle = "Getting iron ingots (5 of 8)";
      m.nowWhy = iron.spec.why;
      m.nowIcon = "iron_pickaxe";
      m.progress = 0.45;
      m.eta = "about 4 min";
      m.farms = farms();
      m.history = history();
      m.projectsWaiting = 1;
      catalog(m);
      return m;
   }

   static UiModel paused() {
      UiModel m = running();
      m.mode = UiModel.Mode.PAUSED;
      m.pauseReason = "Stopped with the Stop key (or @stop).";
      return m;
   }

   static UiModel countdown() {
      UiModel m = running();
      m.resumeInMs = 7_400;
      return m;
   }

   static UiModel fresh() {
      UiModel m = new UiModel();
      m.now = NOW;
      m.goals = Goals.all();
      m.firstRunDone = false;
      catalog(m);
      m.selected = null;
      return m;
   }

   static Step byId(List<Step> steps, String id) {
      for (Step s : steps) {
         if (s.id().equals(id)) {
            return s;
         }
      }

      return null;
   }

   static List<FarmRecord> farms() {
      List<FarmRecord> out = new ArrayList<>();
      FarmRecord iron = farm("iron-farm", "Compact iron farm", 4, NOW - 12 * 60_000L);
      iron.outputPerHour.put("iron_ingot", 320.0);
      iron.outputPerHour.put("poppy", 40.0);
      iron.lastHaul.put("iron_ingot", 64);
      iron.lastHaul.put("poppy", 9);
      out.add(iron);
      FarmRecord cane = farm("sugar-cane", "Sugar cane by the river", 2, NOW - 75 * 60_000L);
      cane.outputPerHour.put("sugar_cane", 600.0);
      cane.lastHaul.put("sugar_cane", 523);
      out.add(cane);
      FarmRecord creeper = farm("creeper", "Creeper farm", 0, 0);
      creeper.registered = false;
      out.add(creeper);
      return out;
   }

   private static FarmRecord farm(String id, String name, int chests, long collected) {
      FarmRecord f = new FarmRecord();
      f.id = id;
      f.name = name;
      f.registered = true;
      f.lastCollectedMs = collected;
      for (int i = 0; i < chests; i++) {
         f.containers.add(new Pos(i, 64, 0));
      }

      return f;
   }

   static List<HistoryEntry> history() {
      String[][] lines = {
         {"INFO", "Working on: Make iron tools."},
         {"WARN", "Problem: no progress for 5 min while mining iron. Trying a fix: look somewhere else (1 of 3)."},
         {"GOOD", "Done: Make stone tools."},
         {"BAD", "Skipped: Set your spawn with a bed, after 3 tries (no wool nearby)."},
         {"GOOD", "Emptied Compact iron farm: 64 iron ingot, 9 poppy. Stored in the depot."},
         {"GOOD", "Done: Pack some food."},
         {"INFO", "Started: Progress (9 steps)."},
         {"INFO", "Got Compact iron farm from the catalog (by AltoClef library, CC0 1.0: free to use), to build at 120, 64, -40."},
         {"GOOD", "Built Starter hut."},
         {"WARN", "Low health with monsters close: ran away and healed."},
         {"INFO", "Continuing: Keep busy."},
         {"INFO", "Interrupted (disconnect or death). I continue when you're back."},
      };
      List<HistoryEntry> out = new ArrayList<>();
      long t = NOW - 40_000;
      for (int round = 0; round < 3; round++) {
         for (String[] l : lines) {
            out.add(new HistoryEntry(t, HistoryEntry.Kind.valueOf(l[0]), l[1]));
            t -= 7 * 60_000L;
         }
      }

      return out;
   }

   static void catalog(UiModel m) {
      List<CatalogEntry> all = new ArrayList<>();
      all.add(ironFarm());
      all.add(entry("sugar-cane-farm", "Sugar cane farm (8 rows)", "farm", "easy", "design-only", new int[]{11, 4, 9},
         Map.of("sugar_cane", 8, "dirt", 40, "glass", 24, "hopper", 4, "chest", 2), "Simple zero-tick-free sugar cane farm with pistons and an observer row."));
      all.get(1).outputPerHour.put("sugar_cane", 600.0);
      all.get(1).outputSource = "estimate";
      all.add(entry("starter-hut", "Starter hut", "build", "easy", "gametest", new int[]{7, 6, 7},
         Map.of("oak_planks", 120, "oak_log", 16, "glass_pane", 6, "oak_door", 1), "A small wooden hut with a bed corner and two windows."));
      all.add(entry("watch-tower", "Stone watch tower", "build", "medium", "design-only", new int[]{9, 24, 9},
         Map.of("cobblestone", 640, "stone_bricks", 210, "oak_planks", 60, "ladder", 22), "A tall lookout with a ladder inside and a roof that keeps phantoms off."));
      CatalogEntry mobSwitch = entry("wither-mob-switch", "Wither Mob Switch by Scorpio", "utility", "", "untested", null, Map.of(),
         "Wither Mob Switch by Scorpio: a technical design shared by Scorpio (Block Stream).");
      mobSwitch.author = "DuskScorpio";
      mobSwitch.minecraft = "1.21";
      mobSwitch.sourceName = "DuskScorpio/Scorpio-File-Downloads";
      all.add(mobSwitch);
      try (InputStream in = SampleModels.class.getResourceAsStream("/catalog/example-index.json")) {
         if (in != null) {
            IndexParser.Result r = IndexParser.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8), "resource:/catalog/example-index.json");
            for (CatalogEntry e : r.entries()) {
               e.sourceId = "example";
               e.sourceName = "Example list";
               all.add(e);
            }
         }
      } catch (IOException ignored) {
      }

      m.results = all;
      m.catalogTotal = 153;
      m.selected = all.get(0);
      Map<String, Integer> inv = Map.of("cobblestone", 40, "hopper", 1, "chest", 1);
      Map<String, Integer> depot = Map.of("cobblestone", 300, "glass", 20, "oak_planks", 64);
      m.selectedCheck = MaterialsCheck.compare(m.selected.materials, inv, depot, Set.of("lava_bucket"));
      m.gameVersion = "26.4";
      m.sources = List.of(
         new UiModel.Source("Built-in library", "LIBRARY", "OK", "12 farms and builds, checked in test worlds.", 12, "https://github.com/Vaiotrav/altoclef/tree/library/library"),
         new UiModel.Source("Example list", "LIST", "OK", "From altoclef/catalog-example/index.json.", 4, ""),
         new UiModel.Source("DuskScorpio/Scorpio-File-Downloads", "GITHUB", "SAVED_COPY",
            "Shown from a saved copy: GitHub asked to wait (try again in 20 min).", 85, "https://github.com/DuskScorpio/Scorpio-File-Downloads"),
         new UiModel.Source("Greaby/minecraft-circles-schematics", "GITHUB", "OK", "CC0: free to use.", 64, "https://github.com/Greaby/minecraft-circles-schematics"),
         new UiModel.Source("My server list", "LIST", "ERROR", "Not found (404). Check the address in catalog-sources.json.", 0, ""));
   }

   static CatalogEntry ironFarm() {
      Map<String, Integer> mats = new LinkedHashMap<>();
      mats.put("cobblestone", 420);
      mats.put("glass", 96);
      mats.put("hopper", 4);
      mats.put("chest", 2);
      mats.put("lava_bucket", 1);
      mats.put("water_bucket", 2);
      mats.put("oak_planks", 64);
      CatalogEntry e = entry("iron-farm", "Compact iron farm", "farm", "medium", "gametest", new int[]{9, 21, 9}, mats,
         "Three villagers and a zombie make iron golems; lava kills them and hoppers collect the iron.");
      e.outputPerHour.put("iron_ingot", 320.0);
      e.outputPerHour.put("poppy", 40.0);
      e.outputSource = "gametest";
      e.requirements = List.of("3 villagers", "1 zombie (in a boat)");
      e.previews.put("iso", ISO);
      e.previews.put("front", FRONT);
      e.tags = List.of("iron", "golem", "villagers", "afk");
      return e;
   }

   static CatalogEntry entry(String id, String name, String category, String difficulty, String verified, int[] size, Map<String, Integer> materials,
      String description) {
      CatalogEntry e = new CatalogEntry();
      e.id = id;
      e.name = name;
      e.category = category;
      e.difficulty = difficulty;
      e.verified = verified;
      e.size = size;
      e.materials = new LinkedHashMap<>(materials);
      e.description = description;
      e.files.put("litematic", id + ".litematic");
      e.author = "AltoClef library";
      e.license = "CC0-1.0";
      e.minecraft = "26.4";
      e.sourceUrl = "https://github.com/Vaiotrav/altoclef/tree/library/library";
      e.sourceId = "library";
      e.sourceName = "Built-in library";
      return e;
   }

   static void getItReady(UiModel m) {
      m.getIt = UiModel.GetItStage.READY;
      m.getItKey = m.selected.key();
      m.getItName = m.selected.name;
      m.getItMessage = "9 x 21 x 9, you have 426 of 589 materials; missing 76 glass, 2 hoppers, 2 water buckets. You have to bring: lava bucket.";
      m.getItWhere = "118 64 -42 to 126 84 -34";
   }
}

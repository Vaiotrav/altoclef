package adris.altoclef.autopilot.core.state;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import adris.altoclef.autopilot.core.AutopilotSettings;
import adris.altoclef.autopilot.core.Plan;
import adris.altoclef.autopilot.core.Planner;
import adris.altoclef.autopilot.core.Snapshot;
import adris.altoclef.autopilot.core.StepStatus;
import adris.altoclef.autopilot.core.goals.GoalContext;
import adris.altoclef.autopilot.core.goals.Goals;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StateStoreTest {
   @TempDir
   Path dir;

   @Test
   void worldStateRoundTrip() {
      JsonStore<AutopilotFile> store = new JsonStore<>(this.dir.resolve("autopilot.json").toFile(), AutopilotFile.class, AutopilotFile::new);
      AutopilotFile file = store.load();
      WorldState w = file.world("sp:Test");
      w.mode = WorldState.Mode.RUNNING;
      Snapshot s = new Snapshot();
      w.plan = Planner.create(Goals.byId("progress").orElseThrow(), Map.of(), s, GoalContext.defaults());
      w.plan.skip("progress.bed", "no bed");
      w.home = new Pos(1, 64, -3);
      FarmRecord f = new FarmRecord();
      f.id = "creeper";
      f.containers.add(new Pos(5, 60, 5));
      w.farms.put(f.id, f);
      History.add(w.history, 10, HistoryEntry.Kind.GOOD, "Made stone tools.");
      assertTrue(store.save(file));

      AutopilotFile back = store.load();
      WorldState w2 = back.worlds.get("sp:Test");
      assertNotNull(w2);
      assertEquals(WorldState.Mode.RUNNING, w2.mode);
      assertEquals(StepStatus.SKIPPED, w2.plan.byId("progress.bed").orElseThrow().status);
      assertEquals("progress.food", w2.plan.current().orElseThrow().id());
      assertEquals(new Pos(1, 64, -3), w2.home);
      assertEquals(new Pos(5, 60, 5), w2.farms.get("creeper").containers.get(0));
      assertEquals("Made stone tools.", w2.history.get(0).text);
   }

   @Test
   void unknownFieldsAreIgnoredAndBrokenFilesAreKeptAside() throws Exception {
      File f = this.dir.resolve("autopilot.json").toFile();
      Files.writeString(f.toPath(), "{\"format\":1,\"future\":true,\"worlds\":{\"sp:A\":{\"mode\":\"PAUSED\",\"somethingNew\":[1,2]}}}");
      JsonStore<AutopilotFile> store = new JsonStore<>(f, AutopilotFile.class, AutopilotFile::new);
      assertEquals(WorldState.Mode.PAUSED, store.load().worlds.get("sp:A").mode);

      Files.writeString(f.toPath(), "{ not json");
      AutopilotFile fresh = store.load();
      assertTrue(fresh.worlds.isEmpty());
      assertNotNull(store.lastError());
      assertTrue(new File(f.getParentFile(), "autopilot.json.broken").exists());
   }

   @Test
   void settingsDefaultsAndClamping() throws Exception {
      File f = this.dir.resolve("autopilot_settings.json").toFile();
      Files.writeString(f.toPath(), "{\"retreatHealth\": 50, \"healTo\": 2, \"foodUnits\": 0, \"unknown\": 1}");
      AutopilotSettings s = new JsonStore<>(f, AutopilotSettings.class, AutopilotSettings::new).load().clamp();
      assertEquals(19, s.retreatHealth);
      assertEquals(20, s.healTo);
      assertEquals(4, s.foodUnits);
      assertTrue(s.autoResume);
      assertEquals(false, s.allowMeteorToggles);
   }

   @Test
   void historyDropsRepeatsAndOldLines() {
      List<HistoryEntry> h = new java.util.ArrayList<>();
      History.add(h, 0, HistoryEntry.Kind.WARN, "Stuck.");
      History.add(h, 5_000, HistoryEntry.Kind.WARN, "Stuck.");
      assertEquals(1, h.size());
      assertEquals(5_000, h.get(0).time);
      for (int i = 0; i < History.MAX + 10; i++) {
         History.add(h, i * 100_000L, HistoryEntry.Kind.INFO, "line " + i);
      }

      assertEquals(History.MAX, h.size());
      assertEquals("line " + (History.MAX + 9), History.newest(h, 1).get(0).text);
      assertEquals("3 min ago", History.ago(0, 200_000));
      assertEquals("2 days ago", History.ago(0, 2 * 86_400_000L));
   }

   @Test
   void logRotates() throws Exception {
      File f = this.dir.resolve("autopilot.log").toFile();
      LogFile log = new LogFile(f);
      String big = "x".repeat(10_000);
      for (int i = 0; i < 110; i++) {
         log.write(i, "INFO", big);
      }

      assertTrue(new File(f.getParentFile(), "autopilot.log.1").exists());
      assertTrue(f.length() < LogFile.MAX_BYTES);
      String last = Files.readAllLines(f.toPath()).get(0);
      assertTrue(last.contains("[INFO] x"));
   }
}

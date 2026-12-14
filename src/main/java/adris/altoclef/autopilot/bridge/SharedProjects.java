package adris.altoclef.autopilot.bridge;

import adris.altoclef.Debug;
import adris.altoclef.autopilot.core.ItemNames;
import adris.altoclef.autopilot.core.state.Pos;
import adris.altoclef.autopilot.core.state.ProjectRecord;
import adris.altoclef.autopilot.core.state.WorldState;
import adris.altoclef.catalog.GetIt;
import adris.altoclef.design.BlockGrid;
import adris.altoclef.design.Footprint;
import adris.altoclef.design.Transform;
import adris.altoclef.project.ProjectBuildTask;
import adris.altoclef.project.ProjectGatherTask;
import adris.altoclef.project.Projects;
import adris.altoclef.project.SchematicFiles;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.Dimension;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Autopilot's view of AltoClef's project list ({@code @projects}, {@code altoclef/projects.json}): what is there, what
 * each project still needs, and the task that builds one ({@code @project <n> build}'s own). What the catalog knew about
 * a project (category, requirements, output, author, license, link) is kept in Autopilot's world state, keyed by the
 * project's number. The creeper farm site, which the project list also shows, is left out: {@code @farm} builds it.
 * Game thread only.
 */
public final class SharedProjects {
   private static final long NEEDS_MAX_AGE_MS = 60_000L;
   private final Supplier<WorldState> world;
   private final Runnable onChange;
   private final Map<Integer, Needs> needs = new HashMap<>();

   /** What a project still needed at one layer, worked out from its design (that takes a moment for big designs). */
   private record Needs(int layer, int subsHash, boolean keepTerrain, long atMs, Map<String, Integer> items) {
   }

   public SharedProjects(Supplier<WorldState> world, Runnable onChange) {
      this.world = world;
      this.onChange = onChange;
   }

   public String name() {
      return "the project list";
   }

   /** "3" or "#3" -> 3; -1 if it is not a number. */
   public static int number(String id) {
      if (id == null) {
         return -1;
      }

      String s = id.trim();
      if (s.startsWith("#")) {
         s = s.substring(1);
      }

      try {
         return Integer.parseInt(s);
      } catch (NumberFormatException e) {
         return -1;
      }
   }

   /** The shared project with this number (not the creeper farm site), or null. */
   public Projects.Project project(String id) {
      int n = number(id);
      Projects.Project p = n < 0 ? null : Projects.get().project(n);
      return p == null || p.isFarm() ? null : p;
   }

   /** Every project in this world, as Autopilot sees it. */
   public List<ProjectRecord> all() {
      List<ProjectRecord> out = new ArrayList<>();
      for (Projects.Project p : Projects.get().list()) {
         if (!p.isFarm()) {
            out.add(this.view(p));
         }
      }

      return out;
   }

   public Optional<ProjectRecord> get(String id) {
      Projects.Project p = this.project(id);
      return p == null ? Optional.empty() : Optional.of(this.view(p));
   }

   /** The project to build when none is named: the one picked last if it isn't finished, else the first unfinished one. */
   public Optional<String> defaultId() {
      Projects.Project current = Projects.get().current();
      if (current != null && !current.isFarm() && !"done".equals(current.status)) {
         return Optional.of(String.valueOf(current.id));
      }

      for (Projects.Project p : Projects.get().list()) {
         if (!p.isFarm() && !"done".equals(p.status)) {
            return Optional.of(String.valueOf(p.id));
         }
      }

      return Optional.empty();
   }

   /** Unfinished projects (for "Pick a build" on the Home tab). */
   public int waiting() {
      int n = 0;
      for (Projects.Project p : Projects.get().list()) {
         if (!p.isFarm() && !"done".equals(p.status)) {
            n++;
         }
      }

      return n;
   }

   /** Remove the project from the list (its blocks stay in the world). */
   public boolean remove(String id) {
      Projects.Project p = this.project(id);
      if (p == null) {
         return false;
      }

      Projects.get().remove(p);
      this.world.get().projects.remove(String.valueOf(p.id));
      this.needs.remove(p.id);
      this.onChange.run();
      return true;
   }

   /** Remember what the catalog knew about a project that was just added to the list. */
   public void remember(Projects.Project p, ProjectRecord info) {
      info.id = String.valueOf(p.id);
      info.sharedProjectId = p.id;
      info.name = p.name;
      if (info.createdAt == 0) {
         info.createdAt = System.currentTimeMillis();
      }

      this.world.get().projects.put(info.id, info);
      this.onChange.run();
   }

   /** Note when a project was finished (for the history and the farm list). */
   public void markBuilt(String id, long now) {
      ProjectRecord info = this.world.get().projects.get(id);
      if (info != null && info.builtAt == 0) {
         info.builtAt = now;
         this.onChange.run();
      }
   }

   /** {@code @project <n> build}'s task: layer by layer, taking materials from the inventory, the depot and bank chests. */
   public Task buildTask(String id) {
      return new ProjectBuildTask(number(id));
   }

   /** How far the build is, 0..1. */
   public double builtFraction(String id) {
      Projects.Project p = this.project(id);
      return p == null ? 0.0 : p.percent() / 100.0;
   }

   /**
    * What the project still needs for the layers not built yet, by bare item id (buckets stand for water and lava), or
    * null when its design is gone. Worked out again when a layer is finished or after a minute.
    */
   public Map<String, Integer> remainingNeeds(Projects.Project p) {
      long now = System.currentTimeMillis();
      int subsHash = p.subs == null ? 0 : p.subs.hashCode();
      Needs n = this.needs.get(p.id);
      if (n == null || n.layer != p.layer || n.subsHash != subsHash || n.keepTerrain != p.keepTerrain || now - n.atMs > NEEDS_MAX_AGE_MS) {
         Map<String, Integer> items = null;
         try {
            Map<String, Integer> raw = ProjectGatherTask.remainingNeeds(p);
            if (raw != null) {
               items = new LinkedHashMap<>();
               for (Map.Entry<String, Integer> e : raw.entrySet()) {
                  if (e.getValue() != null && e.getValue() > 0) {
                     items.merge(ItemNames.bare(e.getKey()), e.getValue(), Integer::sum);
                  }
               }
            }
         } catch (RuntimeException e) {
            Debug.logInternal("Autopilot: could not count what project #" + p.id + " needs: " + e);
         }

         n = new Needs(p.layer, subsHash, p.keepTerrain, now, items);
         this.needs.put(p.id, n);
      }

      return n.items;
   }

   private ProjectRecord view(Projects.Project p) {
      String key = String.valueOf(p.id);
      ProjectRecord info = this.world.get().projects.get(key);
      if (info != null && info.sharedProjectId != p.id) {
         info = null;
      }

      ProjectRecord r = new ProjectRecord();
      r.id = key;
      r.sharedProjectId = p.id;
      r.name = p.name;
      r.status = p.status == null ? "planned" : p.status;
      r.percent = p.percent();
      r.built = "done".equals(p.status);
      r.placed = true;
      r.origin = new Pos(p.x, p.y, p.z);
      r.size = new int[]{p.w, p.h, p.l};
      r.file = p.source;
      if (!r.built) {
         Map<String, Integer> items = this.remainingNeeds(p);
         if (items == null) {
            r.designMissing = true;
         } else {
            r.materials.putAll(items);
         }
      }

      if (info != null) {
         r.category = info.category == null ? "build" : info.category;
         r.requirements.addAll(info.requirements);
         r.outputPerHour.putAll(info.outputPerHour);
         r.catalogEntryId = info.catalogEntryId;
         r.author = info.author;
         r.license = info.license;
         r.sourceUrl = info.sourceUrl;
         r.createdAt = info.createdAt;
         r.builtAt = info.builtAt;
      } else {
         r.createdAt = p.createdAt;
      }

      return r;
   }

   /**
    * Records from before the shared list (Autopilot kept its own list then): add each unfinished one to the shared list
    * at the same spot, keeping what the catalog knew about it. Runs only while nothing else is being placed (the list has
    * one placement at a time); returns how many were moved.
    */
   public int moveOldRecords() {
      // Called on joining a world: counts from the last world (same project numbers) don't apply here.
      this.needs.clear();
      WorldState ws = this.world.get();
      List<ProjectRecord> old = new ArrayList<>();
      for (ProjectRecord r : ws.projects.values()) {
         if (r.sharedProjectId < 0) {
            old.add(r);
         }
      }

      if (old.isEmpty() || Projects.get().pending() != null) {
         return 0;
      }

      int moved = 0;
      for (ProjectRecord r : old) {
         ws.projects.remove(r.id);
         if (r.built || r.file == null || r.origin == null || !new File(r.file).isFile()) {
            continue;
         }

         try {
            BlockGrid grid = SchematicFiles.read(new File(r.file)).trimmed();
            Projects.Placement placement = new Projects.Placement();
            placement.name = r.name == null ? "design" : r.name;
            placement.kind = "file";
            placement.source = GetIt.sourceName(new File(r.file));
            // Old records kept no dimension. The old Get it worked only where you stood, which is nearly always the
            // overworld; the dimension you join in (maybe the Nether after a disconnect there) says nothing about it.
            placement.dim = Dimension.OVERWORLD.name();
            placement.setTransform(new Transform(0, false, false));
            placement.facing = Footprint.HORIZONTAL[2];
            Projects.get().setPending(placement, grid);
            // Exactly where Autopilot had it (its corner), not in front of the player.
            placement.x = r.origin.x;
            placement.y = r.origin.y;
            placement.z = r.origin.z;
            Projects.Project p = Projects.get().confirm();
            if (p != null) {
               this.remember(p, r);
               moved++;
            }
         } catch (Exception e) {
            Debug.logWarning("Autopilot: could not move " + r.name + " to the project list (" + e.getMessage() + "). Use Get it again.");
            Projects.get().clearPending();
         }
      }

      this.onChange.run();
      return moved;
   }
}

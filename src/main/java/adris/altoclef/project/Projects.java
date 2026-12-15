package adris.altoclef.project;

import adris.altoclef.Debug;
import adris.altoclef.design.BlockGrid;
import adris.altoclef.design.Bom;
import adris.altoclef.design.Footprint;
import adris.altoclef.design.SchematicFormats;
import adris.altoclef.design.Transform;
import adris.altoclef.farm.CreeperFarmDesign;
import adris.altoclef.farm.FarmSite;
import adris.altoclef.util.Dimension;
import adris.altoclef.util.helpers.WorldHelper;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.BlockPos;

/**
 * Build projects per world: {@code altoclef/projects.json} plus each project's design as a Sponge schematic in
 * {@code altoclef/projects/<world>/<id>.schem} (the design as loaded or generated, before turning). A placement waiting
 * for {@code @schem confirm} is kept as the world's "pending" entry. The creeper farm site shows up as a project too.
 */
public final class Projects {
   public static final String FILE = "projects.json";
   private static final Projects INSTANCE = new Projects();
   private Root root;
   private int version;
   private final Map<String, BlockGrid> sourceGrids = new HashMap<>();
   private final Map<String, BlockGrid> transformedGrids = new HashMap<>();

   private Projects() {
   }

   public static Projects get() {
      return INSTANCE;
   }

   @JsonIgnoreProperties(ignoreUnknown = true)
   public static class Root {
      public Map<String, WorldData> worlds = new LinkedHashMap<>();
   }

   @JsonIgnoreProperties(ignoreUnknown = true)
   public static class WorldData {
      public int nextId = 1;
      public int current = -1;
      public List<Project> projects = new ArrayList<>();
      public Placement pending;
   }

   /** Where and how a design sits in the world. */
   @JsonIgnoreProperties(ignoreUnknown = true)
   public static class Placement {
      public String name = "design";
      /** file | gen | farm */
      public String kind = "file";
      /** Schematic file name, or the generator command that made it. */
      public String source = "";
      public String dim = Dimension.OVERWORLD.name();
      /** World position of the lowest north-west corner. */
      public int x;
      public int y;
      public int z;
      /** Quarter turns clockwise. */
      public int rotation;
      /** "x", "z" or "". */
      public String mirror = "";
      /** Layers meant to sit below ground level (foundations). */
      public int groundOffset;
      /** File name under altoclef/projects/<world>/. */
      public String gridFile = "";
      /** Size after turning. */
      public int w;
      public int h;
      public int l;
      /** Block id -> replacement block id or "skip". */
      public Map<String, String> subs = new LinkedHashMap<>();
      /** While placing: the block aimed at (the footprint's near edge) and the way the player looked. */
      public int ax;
      public int ay;
      public int az;
      public String facing = "south";

      /** Put the footprint in front of the anchor (after the size or anchor changed). */
      @JsonIgnore
      public void layOut() {
         int[] c = Footprint.inFront(this.ax, this.az, this.facing, this.w, this.l);
         this.x = c[0];
         this.z = c[1];
         this.y = this.ay - this.groundOffset;
      }

      @JsonIgnore
      public Transform transform() {
         return Transform.of(this.rotation * 90, this.mirror);
      }

      @JsonIgnore
      public void setTransform(Transform t) {
         this.rotation = t.rotation();
         this.mirror = t.mirror();
      }

      @JsonIgnore
      public BlockPos origin() {
         return new BlockPos(this.x, this.y, this.z);
      }

      @JsonIgnore
      public Dimension dimension() {
         try {
            return Dimension.valueOf(this.dim);
         } catch (Exception e) {
            return Dimension.OVERWORLD;
         }
      }

      @JsonIgnore
      public boolean isFarm() {
         return "farm".equals(this.kind);
      }

      /** "24x12x5" (width x height x length). */
      @JsonIgnore
      public String sizeText() {
         return this.w + "x" + this.h + "x" + this.l;
      }
   }

   @JsonIgnoreProperties(ignoreUnknown = true)
   public static class Project extends Placement {
      public int id;
      /** planned | gathering | building | paused | done */
      public String status = "planned";
      /** First layer (from the bottom, 0-based) not finished yet. */
      public int layer;
      /** Blocks known to be in place. */
      public int placed;
      /** Blocks to place in all. */
      public int total;
      /** Fly with Meteor's flight module to reach high layers. */
      public boolean flight;
      /** Leave existing blocks where the design has air (default: clear them). */
      public boolean keepTerrain;
      /** Blocks given up on (couldn't be placed). */
      public int stuck;
      public long createdAt;
      public long updatedAt;

      @JsonIgnore
      public int percent() {
         return this.total <= 0 ? (this.status.equals("done") ? 100 : 0) : Math.min(100, this.placed * 100 / this.total);
      }

      @JsonIgnore
      public String label() {
         return "#" + this.id + " " + this.name;
      }
   }

   // ---------------------------------------------------------------- persistence

   private static File file() {
      return Paths.get("altoclef", FILE).toFile();
   }

   private static File worldDir() {
      return worldDir(adris.altoclef.world.WorldKey.current());
   }

   /** A world's design folder: altoclef/projects/<slug>-<hash of the key>. */
   public static File worldDir(String key) {
      String slug = key.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_");
      if (slug.length() > 40) {
         slug = slug.substring(0, 40);
      }

      return Paths.get("altoclef", "projects", slug + "-" + Integer.toHexString(key.hashCode())).toFile();
   }

   private synchronized Root root() {
      if (this.root == null) {
         this.root = new Root();
         File f = file();
         if (f.exists()) {
            try {
               this.root = new ObjectMapper().readValue(f, Root.class);
               if (this.root.worlds == null) {
                  this.root.worlds = new LinkedHashMap<>();
               }
            } catch (Exception e) {
               Debug.logWarning("Could not read altoclef/" + FILE + ": " + e.getMessage());
               this.root = new Root();
            }
         }
      }

      return this.root;
   }

   public synchronized void save() {
      this.version++;
      try {
         File f = file();
         f.getParentFile().mkdirs();
         new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT).writeValue(f, this.root());
      } catch (Exception e) {
         Debug.logWarning("Could not write altoclef/" + FILE + ": " + e.getMessage());
      }
   }

   /** Changes whenever projects change (for screens to refresh). */
   public synchronized int version() {
      return this.version;
   }

   public synchronized WorldData world() {
      return this.root().worlds.computeIfAbsent(adris.altoclef.world.WorldKey.current(), k -> new WorldData());
   }

   // ---------------------------------------------------------------- projects

   /** Projects in this world, the creeper farm site included. */
   public synchronized List<Project> list() {
      this.syncFarm();
      return new ArrayList<>(this.world().projects);
   }

   public synchronized Project project(int id) {
      this.syncFarm();
      for (Project p : this.world().projects) {
         if (p.id == id) {
            return p;
         }
      }

      return null;
   }

   /** The selected project (last placed or picked), else the only unfinished one, else null. */
   public synchronized Project current() {
      Project p = this.project(this.world().current);
      if (p != null) {
         return p;
      }

      List<Project> open = new ArrayList<>();
      for (Project q : this.world().projects) {
         if (!q.status.equals("done")) {
            open.add(q);
         }
      }

      return open.size() == 1 ? open.get(0) : null;
   }

   public synchronized void select(int id) {
      if (this.world().current != id) {
         this.world().current = id;
         this.save();
      }
   }

   public synchronized void remove(Project p) {
      WorldData w = this.world();
      w.projects.removeIf(q -> q.id == p.id);
      if (w.current == p.id) {
         w.current = -1;
      }

      if (p.isFarm()) {
         FarmSite.get().hasSite = false;
         FarmSite.save();
      } else if (!p.gridFile.isEmpty()) {
         File f = new File(worldDir(), p.gridFile);
         if (f.exists() && !f.delete()) {
            Debug.logInternal("Could not delete " + f);
         }

         this.forgetGrids(p.gridFile);
      }

      this.save();
   }

   /** Mark changed and save. */
   public synchronized void update(Project p) {
      p.updatedAt = System.currentTimeMillis();
      this.save();
   }

   /** The creeper farm site, when there is one, is project "Creeper farm". */
   private void syncFarm() {
      WorldData w = this.world();
      Project farm = null;
      for (Project p : w.projects) {
         if (p.isFarm()) {
            farm = p;
            break;
         }
      }

      FarmSite.Site site = FarmSite.site().orElse(null);
      if (site == null) {
         if (farm != null) {
            w.projects.remove(farm);
            this.save();
         }

         return;
      }

      boolean added = false;
      if (farm == null) {
         farm = new Project();
         farm.id = w.nextId++;
         farm.kind = "farm";
         farm.name = "Creeper farm";
         farm.source = "farm";
         farm.createdAt = System.currentTimeMillis();
         w.projects.add(farm);
         added = true;
      }

      CreeperFarmDesign d = site.design();
      BlockPos o = d.origin();
      int stages = d.stages().size();
      String status = site.stage >= stages ? "done" : site.stage > 0 ? "building" : "planned";
      boolean changed = added || farm.x != o.getX() || farm.y != o.getY() || farm.z != o.getZ() || farm.layer != site.stage || farm.total != stages
         || !farm.status.equals(status) && !farm.status.equals("gathering");
      if (changed) {
         farm.dim = Dimension.OVERWORLD.name();
         farm.x = o.getX();
         farm.y = o.getY();
         farm.z = o.getZ();
         farm.w = CreeperFarmDesign.WIDTH_X;
         farm.h = d.heightY();
         farm.l = CreeperFarmDesign.LENGTH_Z;
         farm.layer = site.stage;
         farm.placed = site.stage;
         farm.total = stages;
         farm.status = status;
         this.save();
      }
   }

   // ---------------------------------------------------------------- pending placement

   public synchronized Placement pending() {
      return this.world().pending;
   }

   /** A new placement to preview (replaces any earlier one); the design is saved with it. */
   public synchronized void setPending(Placement p, BlockGrid source) throws java.io.IOException {
      p.gridFile = "pending.schem";
      this.forgetGrids(p.gridFile);
      this.writeGrid(p.gridFile, source, p.name);
      this.sourceGrids.put(this.gridKey(p.gridFile), source);
      int[] size = p.transform().size(source.width(), source.height(), source.length());
      p.w = size[0];
      p.h = size[1];
      p.l = size[2];
      p.layOut();
      this.world().pending = p;
      this.save();
   }

   /** After moving/turning the pending placement. */
   public synchronized void pendingChanged() {
      Placement p = this.pending();
      if (p != null) {
         BlockGrid src = this.sourceGrid(p);
         if (src != null) {
            int[] size = p.transform().size(src.width(), src.height(), src.length());
            p.w = size[0];
            p.h = size[1];
            p.l = size[2];
         }

         p.layOut();
      }

      this.save();
   }

   public synchronized void clearPending() {
      if (this.world().pending != null) {
         this.world().pending = null;
         File f = new File(worldDir(), "pending.schem");
         if (f.exists() && !f.delete()) {
            Debug.logInternal("Could not delete " + f);
         }

         this.forgetGrids("pending.schem");
         this.save();
      }
   }

   /** Turn the pending placement into a project; null if there is none (or its design is gone). */
   public synchronized Project confirm() throws java.io.IOException {
      WorldData w = this.world();
      Placement p = w.pending;
      if (p == null) {
         return null;
      }

      // The same design at the same place confirmed again (repeated clicks): it is already a project.
      Project same = this.existingFor(p);
      if (same != null) {
         this.clearPending();
         w.current = same.id;
         this.save();
         return same;
      }

      BlockGrid src = this.sourceGrid(p);
      if (src == null) {
         return null;
      }

      Project project = new Project();
      project.id = w.nextId++;
      project.name = p.name;
      project.kind = p.kind;
      project.source = p.source;
      project.dim = p.dim;
      project.x = p.x;
      project.y = p.y;
      project.z = p.z;
      project.rotation = p.rotation;
      project.mirror = p.mirror;
      project.groundOffset = p.groundOffset;
      project.subs = new LinkedHashMap<>(p.subs);
      project.gridFile = project.id + ".schem";
      project.createdAt = System.currentTimeMillis();
      project.updatedAt = project.createdAt;
      File from = new File(worldDir(), p.gridFile);
      File to = new File(worldDir(), project.gridFile);
      Files.copy(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
      this.sourceGrids.put(this.gridKey(project.gridFile), src);
      BlockGrid grid = this.grid(project);
      project.w = grid.width();
      project.h = grid.height();
      project.l = grid.length();
      project.total = Bom.of(grid, project.subs, McStates::itemExists).cells();
      w.projects.add(project);
      w.current = project.id;
      w.pending = null;
      if (!from.delete()) {
         Debug.logInternal("Could not delete " + from);
      }

      this.forgetGrids("pending.schem");
      this.save();
      return project;
   }

   // ---------------------------------------------------------------- duplicates

   /** Same design, same place, same turn: the same project. Null for the farm (it is never a copy). */
   public static String signature(Placement p) {
      return p.isFarm() ? null : adris.altoclef.world.ProjectDedup.signature(p.kind, p.source, p.name, p.dim, p.x, p.y, p.z, p.rotation, p.mirror);
   }

   /** Of copies, keep the one built furthest, then the oldest. */
   private static final java.util.Comparator<Project> KEEP_FIRST = java.util.Comparator.comparingInt((Project p) -> -p.placed)
      .thenComparingInt(p -> -p.layer)
      .thenComparingLong(p -> p.createdAt)
      .thenComparingInt(p -> p.id);

   /** A project that is this placement already (see {@link #signature}), or null. */
   public synchronized Project existingFor(Placement p) {
      String sig = signature(p);
      if (sig == null) {
         return null;
      }

      for (Project q : this.world().projects) {
         if (sig.equals(signature(q))) {
            return q;
         }
      }

      return null;
   }

   /** Copies in this world (every copy but the one kept). */
   public synchronized List<Project> duplicates() {
      return adris.altoclef.world.ProjectDedup.duplicates(this.world().projects, Projects::signature, KEEP_FIRST);
   }

   /** Remove every copy (keeps the one built furthest, else the oldest); returns what was removed. */
   public synchronized List<Project> removeDuplicates() {
      List<Project> dups = this.duplicates();
      for (Project p : dups) {
         this.remove(p);
      }

      return dups;
   }

   // ---------------------------------------------------------------- world keys

   /** The projects file and design folders as a per-world store, for linking and forgetting worlds. */
   public adris.altoclef.world.WorldStore worldStore() {
      return new adris.altoclef.world.WorldStore() {
         @Override
         public String name() {
            return "projects";
         }

         @Override
         public List<File> files() {
            return List.of(file());
         }

         @Override
         public java.util.Set<String> keys() {
            synchronized (Projects.this) {
               java.util.Set<String> out = new java.util.LinkedHashSet<>();
               Projects.this.root().worlds.forEach((k, w) -> {
                  if (w != null && (!w.projects.isEmpty() || w.pending != null)) {
                     out.add(k);
                  }
               });
               return out;
            }
         }

         @Override
         public String summary(String key) {
            synchronized (Projects.this) {
               WorldData w = Projects.this.root().worlds.get(key);
               if (w == null || w.projects.isEmpty() && w.pending == null) {
                  return null;
               }

               int n = w.projects.size();
               String text = n + (n == 1 ? " project" : " projects");
               return w.pending != null ? text + " + a design being placed" : text;
            }
         }

         @Override
         public long lastChange(String key) {
            synchronized (Projects.this) {
               WorldData w = Projects.this.root().worlds.get(key);
               long t = 0;
               if (w != null) {
                  for (Project p : w.projects) {
                     t = Math.max(t, Math.max(p.updatedAt, p.createdAt));
                  }
               }

               return t;
            }
         }

         @Override
         public int merge(String from, String to) {
            return Projects.this.mergeWorlds(from, to);
         }

         @Override
         public void forget(String key) {
            synchronized (Projects.this) {
               // The design files stay on disk (in their world folder).
               if (Projects.this.root().worlds.remove(key) != null) {
                  Projects.this.sourceGrids.clear();
                  Projects.this.transformedGrids.clear();
                  Projects.this.save();
               }
            }
         }
      };
   }

   /**
    * Move every project of world {@code from} into {@code to}: ids that are taken are renumbered, each design file is
    * copied into the target's folder under its new name and the original is renamed to {@code <name>.bak-world-key}.
    */
   private synchronized int mergeWorlds(String from, String to) {
      WorldData a = this.root().worlds.get(from);
      if (a == null || from.equals(to) || a.projects.isEmpty() && a.pending == null) {
         return 0;
      }

      WorldData b = this.root().worlds.computeIfAbsent(to, k -> new WorldData());
      File fromDir = worldDir(from);
      File toDir = worldDir(to);
      java.util.Set<String> files = new java.util.HashSet<>();
      String[] names = toDir.list();
      if (names != null) {
         files.addAll(List.of(names));
      }

      List<adris.altoclef.world.ProjectMerge.Entry> target = new ArrayList<>();
      for (Project p : b.projects) {
         target.add(new adris.altoclef.world.ProjectMerge.Entry(p.id, p.gridFile, p.isFarm()));
      }

      List<adris.altoclef.world.ProjectMerge.Entry> incoming = new ArrayList<>();
      for (Project p : a.projects) {
         incoming.add(new adris.altoclef.world.ProjectMerge.Entry(p.id, p.gridFile, p.isFarm()));
      }

      var plan = adris.altoclef.world.ProjectMerge.plan(target, b.nextId, incoming, files);
      List<Project> moved = new ArrayList<>();
      Map<Integer, Integer> newIds = new HashMap<>();
      for (int i = 0; i < a.projects.size(); i++) {
         Project p = a.projects.get(i);
         var m = plan.moves().get(i);
         if (m.dropped()) {
            continue;
         }

         if (!m.oldFile().isEmpty()) {
            try {
               moveDesign(new File(fromDir, m.oldFile()), new File(toDir, m.newFile()));
            } catch (Exception e) {
               Debug.logWarning("Could not move the design of " + p.label() + " (" + e.getMessage() + "); it stays in the old world's list.");
               continue;
            }
         }

         newIds.put(p.id, m.newId());
         p.id = m.newId();
         p.gridFile = m.newFile();
         b.projects.add(p);
         moved.add(p);
      }

      a.projects.removeAll(moved);
      b.nextId = Math.max(b.nextId, plan.nextId());
      if (b.current < 0 && newIds.containsKey(a.current)) {
         b.current = newIds.get(a.current);
      }

      if (a.pending != null && b.pending == null) {
         try {
            if (a.pending.gridFile != null && !a.pending.gridFile.isEmpty()) {
               moveDesign(new File(fromDir, a.pending.gridFile), new File(toDir, "pending.schem"));
               a.pending.gridFile = "pending.schem";
            }

            b.pending = a.pending;
            a.pending = null;
         } catch (Exception e) {
            Debug.logWarning("Could not move the design being placed: " + e.getMessage());
         }
      }

      if (a.projects.isEmpty() && a.pending == null) {
         this.root().worlds.remove(from);
      }

      this.sourceGrids.clear();
      this.transformedGrids.clear();
      this.save();
      return moved.size();
   }

   /** Copy a design to its new place, then rename the original to {@code <name>.bak-world-key}. A missing file is skipped. */
   private static void moveDesign(File from, File to) throws java.io.IOException {
      if (!from.isFile()) {
         return;
      }

      to.getParentFile().mkdirs();
      Files.copy(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
      File bak = new File(from.getParentFile(), from.getName() + adris.altoclef.world.WorldRegistry.BACKUP_SUFFIX);
      if (!bak.exists()) {
         Files.move(from.toPath(), bak.toPath());
      }
   }

   // ---------------------------------------------------------------- designs

   private String gridKey(String gridFile) {
      return adris.altoclef.world.WorldKey.current() + "|" + gridFile;
   }

   private void forgetGrids(String gridFile) {
      String key = this.gridKey(gridFile);
      this.sourceGrids.remove(key);
      this.transformedGrids.keySet().removeIf(k -> k.startsWith(key + "|"));
   }

   private void writeGrid(String gridFile, BlockGrid grid, String name) throws java.io.IOException {
      File dir = worldDir();
      dir.mkdirs();
      File f = new File(dir, gridFile);
      try (OutputStream out = new FileOutputStream(f)) {
         SchematicFormats.writeSponge(grid, out, name, McStates.dataVersion());
      }
   }

   /** The design as loaded or generated (before turning), or null if its file is missing or broken. */
   public synchronized BlockGrid sourceGrid(Placement p) {
      if (p.isFarm() || p.gridFile == null || p.gridFile.isEmpty()) {
         return null;
      }

      String key = this.gridKey(p.gridFile);
      BlockGrid g = this.sourceGrids.get(key);
      if (g == null) {
         File f = new File(worldDir(), p.gridFile);
         if (!f.exists()) {
            return null;
         }

         try (InputStream in = new FileInputStream(f)) {
            g = SchematicFormats.read(in, f.getName(), McStates::legacy);
            this.sourceGrids.put(key, g);
         } catch (Exception e) {
            Debug.logWarning("Could not read the design of " + p.name + " (" + f + "): " + e.getMessage());
            return null;
         }
      }

      return g;
   }

   /** The design turned as placed (cached), or null. */
   public synchronized BlockGrid grid(Placement p) {
      BlockGrid src = this.sourceGrid(p);
      if (src == null) {
         return null;
      }

      String key = this.gridKey(p.gridFile) + "|" + p.rotation + p.mirror;
      BlockGrid g = this.transformedGrids.get(key);
      if (g == null) {
         g = src.transformed(p.transform());
         if (this.transformedGrids.size() > 6) {
            this.transformedGrids.clear();
         }

         this.transformedGrids.put(key, g);
      }

      return g;
   }

   /** Blocks to place after a change of substitutions. */
   public synchronized void recount(Project p) {
      BlockGrid g = this.grid(p);
      if (g != null) {
         p.total = Bom.of(g, p.subs, McStates::itemExists).cells();
      }

      this.update(p);
   }

   /** The world's current dimension name, as stored. */
   public static String currentDim() {
      return WorldHelper.getCurrentDimension().name();
   }
}

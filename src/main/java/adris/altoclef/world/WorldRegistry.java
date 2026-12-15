package adris.altoclef.world;

import adris.altoclef.Debug;
import adris.altoclef.bank.FurnaceBank;
import adris.altoclef.depot.Depot;
import adris.altoclef.farm.FarmSite;
import adris.altoclef.journal.JobJournal;
import adris.altoclef.project.Projects;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Which saved worlds are the same world: {@code altoclef/worlds.json} keeps aliases (old key -> key), names for keys, and
 * which one-time migrations ran. Linking two worlds merges every per-world store (backing each file up first to
 * {@code <name>.bak-world-key}) and records the alias, so the old key leads to the same data from then on.
 */
public final class WorldRegistry {
   public static final String FILE = "worlds.json";
   public static final String BACKUP_SUFFIX = ".bak-world-key";
   public static final String MIGRATION_V1 = "v1-legacy-keys";
   private static final WorldRegistry INSTANCE = new WorldRegistry();
   private Root root;
   /** Read without a lock (stores call resolve() inside their own locks). Replaced, never changed in place. */
   private volatile Map<String, String> snapshot;
   private final List<WorldStore> extraStores = new ArrayList<>();

   private WorldRegistry() {
   }

   public static WorldRegistry get() {
      return INSTANCE;
   }

   @JsonIgnoreProperties(ignoreUnknown = true)
   public static class Root {
      /** Old key -> the key its data is filed under now. */
      public Map<String, String> aliases = new LinkedHashMap<>();
      /** Key -> a name a person recognises (Realm or server name). */
      public Map<String, String> labels = new LinkedHashMap<>();
      public List<String> migrations = new ArrayList<>();
      /** The key holding the old Realm address keys merged by the first migration, until it is linked to a Realm. */
      public String legacyGroup;
      /** What was linked or forgotten, newest last (kept short). */
      public List<String> history = new ArrayList<>();
   }

   /** One saved world, for lists. */
   public record Entry(String key, String label, String summary, String aliasOf, boolean current, long lastChange) {
   }

   /** What a link moved, per store name. */
   public record LinkResult(String from, String to, Map<String, Integer> moved) {
      public int count(String store) {
         return this.moved.getOrDefault(store, 0);
      }

      public boolean any() {
         return this.moved.values().stream().anyMatch(n -> n > 0);
      }
   }

   // ---------------------------------------------------------------- stores

   /** Another per-world store (code from other features can add theirs). */
   public synchronized void register(WorldStore store) {
      if (this.extraStores.stream().noneMatch(s -> s.name().equals(store.name()))) {
         this.extraStores.add(store);
      }
   }

   public synchronized List<WorldStore> stores() {
      List<WorldStore> out = new ArrayList<>();
      out.add(Depot.get().worldStore());
      out.add(Projects.get().worldStore());
      out.add(FurnaceBank.get().worldStore());
      out.add(FarmSite.worldStore());
      out.add(JobJournal.get().worldStore());
      out.addAll(this.extraStores);
      return out;
   }

   private WorldStore store(String name) {
      for (WorldStore s : this.stores()) {
         if (s.name().equals(name)) {
            return s;
         }
      }

      return null;
   }

   // ---------------------------------------------------------------- persistence

   private static File file() {
      return Paths.get("altoclef", FILE).toFile();
   }

   private synchronized Root root() {
      if (this.root == null) {
         this.root = new Root();
         File f = file();
         if (f.exists()) {
            try {
               this.root = new ObjectMapper().readValue(f, Root.class);
            } catch (Exception e) {
               Debug.logWarning("Could not read altoclef/" + FILE + " (" + e.getMessage() + "); linked worlds are not known until it is fixed.");
               this.backup(f);
               this.root = new Root();
            }
         }

         if (this.root.aliases == null) {
            this.root.aliases = new LinkedHashMap<>();
         }

         if (this.root.labels == null) {
            this.root.labels = new LinkedHashMap<>();
         }

         if (this.root.migrations == null) {
            this.root.migrations = new ArrayList<>();
         }

         if (this.root.history == null) {
            this.root.history = new ArrayList<>();
         }

         this.snapshot = Map.copyOf(this.root.aliases);
      }

      return this.root;
   }

   private synchronized void save() {
      this.snapshot = Map.copyOf(this.root().aliases);
      try {
         File f = file();
         f.getParentFile().mkdirs();
         File tmp = new File(f.getParentFile(), FILE + ".tmp");
         new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT).writeValue(tmp, this.root());
         try {
            Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
         } catch (Exception e) {
            Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING);
         }
      } catch (Exception e) {
         Debug.logWarning("Could not write altoclef/" + FILE + ": " + e.getMessage());
      }
   }

   /** Copy {@code f} to {@code f.bak-world-key} unless that backup exists already (the first backup is the original). */
   public boolean backup(File f) {
      try {
         if (f == null || !f.isFile()) {
            return false;
         }

         File bak = new File(f.getParentFile(), f.getName() + BACKUP_SUFFIX);
         if (!bak.exists()) {
            Files.copy(f.toPath(), bak.toPath());
         }

         return true;
      } catch (Exception e) {
         Debug.logWarning("Could not back up " + f + ": " + e.getMessage());
         return false;
      }
   }

   private void backupAll() {
      for (WorldStore s : this.stores()) {
         for (File f : s.files()) {
            this.backup(f);
         }
      }

      this.backup(file());
   }

   private synchronized void note(String line) {
      List<String> h = this.root().history;
      h.add(java.time.LocalDateTime.now().withNano(0) + " " + line);
      while (h.size() > 50) {
         h.remove(0);
      }

      Debug.logDetail("Worlds: " + line);
   }

   // ---------------------------------------------------------------- keys

   /** The key data is filed under for {@code raw}. Lock-free. */
   public String resolve(String raw) {
      Map<String, String> s = this.snapshot;
      if (s == null) {
         this.root();
         s = this.snapshot;
      }

      return new WorldAliases(s).resolve(raw);
   }

   public synchronized boolean isAlias(String key) {
      return this.root().aliases.containsKey(key);
   }

   public synchronized String legacyGroup() {
      return this.root().legacyGroup;
   }

   public synchronized void setLabel(String key, String label) {
      if (key != null && label != null && !label.isBlank() && !label.equals(this.root().labels.get(key))) {
         this.root().labels.put(key, label);
         this.save();
      }
   }

   public synchronized String label(String key) {
      return this.root().labels.get(key);
   }

   /** The key has data that tells a world apart (depot, projects, bank, farm). */
   public boolean hasData(String key) {
      for (WorldStore s : this.stores()) {
         if (s.counts() && s.summary(key) != null) {
            return true;
         }
      }

      return false;
   }

   /** Keys with data in any store. */
   public Set<String> keysWithData() {
      Set<String> out = new LinkedHashSet<>();
      for (WorldStore s : this.stores()) {
         out.addAll(s.keys());
      }

      return out;
   }

   /** Saved worlds: keys with data and keys with aliases; the current world first, then newest first. */
   public List<Entry> entries() {
      String current = WorldKey.current();
      Set<String> keys = new LinkedHashSet<>(this.keysWithData());
      Map<String, String> aliases;
      synchronized (this) {
         aliases = new LinkedHashMap<>(this.root().aliases);
      }

      keys.addAll(aliases.keySet());
      List<Entry> out = new ArrayList<>();
      for (String k : keys) {
         List<String> parts = new ArrayList<>();
         long last = 0;
         for (WorldStore s : this.stores()) {
            String sum = s.summary(k);
            if (sum != null) {
               parts.add(sum);
               last = Math.max(last, s.lastChange(k));
            }
         }

         String alias = aliases.get(k);
         if (parts.isEmpty() && alias == null) {
            continue;
         }

         String label = this.label(k);
         out.add(new Entry(k, label == null ? WorldKeys.describe(k) : label, String.join(", ", parts), alias == null ? null : this.resolve(k),
            k.equals(current), last));
      }

      out.sort(Comparator.comparing((Entry e) -> !e.current()).thenComparing(e -> e.aliasOf() != null).thenComparing(Comparator.comparingLong(Entry::lastChange).reversed()));
      return out;
   }

   // ---------------------------------------------------------------- link / forget

   /**
    * {@code from} is the same world as {@code to}: merge its data into {@code to} and remember the alias. Newer wins where
    * both have one thing (a depot per dimension, a furnace bank...); the older stays under the old key. Projects are all
    * kept (renumbered when ids clash). Returns null when they already are one world.
    */
   public LinkResult link(String from, String to, String why) {
      String src = this.resolve(from);
      String dst = this.resolve(to);
      if (src == null || dst == null || src.equals(dst)) {
         return null;
      }

      this.backupAll();
      Map<String, Integer> moved = new LinkedHashMap<>();
      for (WorldStore s : this.stores()) {
         try {
            moved.put(s.name(), s.merge(src, dst));
         } catch (Exception e) {
            Debug.logError("Could not merge the " + s.name() + " of " + src + " into " + dst, e);
         }
      }

      synchronized (this) {
         WorldAliases a = new WorldAliases(this.root().aliases);
         a.link(src, dst);
         if (!from.equals(src)) {
            a.link(from, dst);
         }

         if (src.equals(this.root().legacyGroup)) {
            this.root().legacyGroup = null;
         }

         String label = this.root().labels.get(src);
         if (label != null && !this.root().labels.containsKey(dst)) {
            this.root().labels.put(dst, label);
         }

         this.note("linked " + src + " -> " + dst + " (" + why + "): " + moved);
         this.save();
      }

      JobJournal.get().worldLinked();
      return new LinkResult(src, dst, moved);
   }

   /** Undo an alias, or delete a world's saved data (after a backup) and every alias leading to it. */
   public String forget(String key) {
      synchronized (this) {
         if (this.root().aliases.containsKey(key)) {
            String to = this.root().aliases.remove(key);
            this.note("unlinked " + key + " (was " + to + ")");
            this.save();
            return "unlinked";
         }
      }

      boolean had = false;
      this.backupAll();
      for (WorldStore s : this.stores()) {
         if (s.summary(key) != null) {
            had = true;
         }

         s.forget(key);
      }

      synchronized (this) {
         List<String> removed = new WorldAliases(this.root().aliases).unlinkAllTo(key);
         if (key.equals(this.root().legacyGroup)) {
            this.root().legacyGroup = null;
         }

         this.root().labels.remove(key);
         this.note("forgot " + key + (removed.isEmpty() ? "" : " and its aliases " + removed));
         this.save();
         return had || !removed.isEmpty() ? "forgotten" : null;
      }
   }

   // ---------------------------------------------------------------- migration

   /** Once: tidy keys saved by older versions (see {@link LegacyMigration}). Runs at start-up, before any world. */
   public void migrate() {
      synchronized (this) {
         if (this.root().migrations.contains(MIGRATION_V1)) {
            return;
         }
      }

      try {
         Set<String> keys = this.keysWithData();
         Map<String, Long> depotTime = new HashMap<>();
         Map<String, Long> anyTime = new HashMap<>();
         WorldStore depot = this.store("depot");
         for (String k : keys) {
            long any = 0;
            for (WorldStore s : this.stores()) {
               if (s.summary(k) != null) {
                  any = Math.max(any, s.lastChange(k));
               }
            }

            anyTime.put(k, any);
            if (depot != null && depot.summary(k) != null) {
               depotTime.put(k, depot.lastChange(k));
            }
         }

         LegacyMigration.Plan plan = LegacyMigration.plan(keys, depotTime, anyTime);
         for (LegacyMigration.Link l : plan.links()) {
            this.link(l.from(), l.to(), "older version's key");
         }

         synchronized (this) {
            if (plan.legacyGroup() != null) {
               this.root().legacyGroup = this.resolve(plan.legacyGroup());
               this.root().labels.putIfAbsent(this.root().legacyGroup, "your Realm (old addresses)");
               this.note("old Realm addresses merged into " + this.root().legacyGroup);
            }

            this.root().migrations.add(MIGRATION_V1);
            this.save();
         }
      } catch (Exception e) {
         Debug.logError("Could not tidy the saved worlds (altoclef/" + FILE + ")", e);
      }
   }
}

package adris.altoclef.bank;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.trackers.storage.ContainerCache;
import adris.altoclef.util.Dimension;
import adris.altoclef.util.helpers.WorldHelper;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.io.File;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The "furnace bank": a row of furnaces plus storage chests, saved per world in {@code altoclef/furnace_bank.json}.
 *
 * <p>Holds the saved positions, a runtime cache of what each furnace held when last opened, and the active
 * {@code @smelt} job (so a job that yielded to other queued work can be resumed).</p>
 */
public final class FurnaceBank {
   public static final String FILE = "furnace_bank.json";
   /** A bank is used for AltoClef's own smelting only within this distance (blocks, same dimension). */
   public static final double AUTO_USE_RANGE = 300.0;
   private static final FurnaceBank INSTANCE = new FurnaceBank();
   private final Map<BlockPos, FurnaceState> furnaceStates = new HashMap<>();
   private Root root;
   private SmeltJob job;

   private FurnaceBank() {
   }

   public static FurnaceBank get() {
      return INSTANCE;
   }

   // ---------------------------------------------------------------- persistence

   @JsonIgnoreProperties(ignoreUnknown = true)
   public static class Root {
      public Map<String, BankData> worlds = new LinkedHashMap<>();
   }

   @JsonIgnoreProperties(ignoreUnknown = true)
   public static class BankData {
      public String dimension = Dimension.OVERWORLD.name();
      public List<int[]> furnaces = new ArrayList<>();
      public List<int[]> chests = new ArrayList<>();
      /** Row direction (x/z step), used to append chests at the end of the row. */
      public int stepX;
      public int stepZ;
      /** Last known contents per chest ("x,y,z" -> item id -> count), refreshed whenever a bank chest is opened. */
      public Map<String, Map<String, Integer>> chestItems = new LinkedHashMap<>();
   }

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
      try {
         File f = file();
         f.getParentFile().mkdirs();
         new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT).writeValue(f, this.root());
      } catch (Exception e) {
         Debug.logWarning("Could not write altoclef/" + FILE + ": " + e.getMessage());
      }
   }

   /**
    * Key for the current world (kept for callers): see {@link adris.altoclef.world.WorldKey}. Realms are keyed by Realm id,
    * servers by the typed address, singleplayer worlds by level name; old keys of the same world are followed.
    */
   public static String worldKey() {
      return adris.altoclef.world.WorldKey.current();
   }

   /** The furnace bank file as a per-world store, for linking and forgetting worlds. */
   public adris.altoclef.world.WorldStore worldStore() {
      return new adris.altoclef.world.WorldStore() {
         @Override
         public String name() {
            return "furnace bank";
         }

         @Override
         public List<File> files() {
            return List.of(file());
         }

         @Override
         public java.util.Set<String> keys() {
            synchronized (FurnaceBank.this) {
               return new java.util.LinkedHashSet<>(FurnaceBank.this.root().worlds.keySet());
            }
         }

         @Override
         public String summary(String key) {
            synchronized (FurnaceBank.this) {
               BankData d = FurnaceBank.this.root().worlds.get(key);
               return d == null ? null : "furnace bank (" + d.furnaces.size() + " furnaces)";
            }
         }

         @Override
         public long lastChange(String key) {
            return 0;
         }

         @Override
         public int merge(String from, String to) {
            synchronized (FurnaceBank.this) {
               // No time stamp: the target's bank stays; the old one stays under the old key.
               var o = adris.altoclef.world.WorldMerge.mergeSingle(FurnaceBank.this.root().worlds, from, to, d -> d.furnaces.isEmpty(), d -> 0L);
               if (o == adris.altoclef.world.WorldMerge.Outcome.MOVED) {
                  FurnaceBank.this.furnaceStates.clear();
                  FurnaceBank.this.save();
                  FurnaceBank.this.refreshProtected();
                  return 1;
               }

               return 0;
            }
         }

         @Override
         public void forget(String key) {
            synchronized (FurnaceBank.this) {
               if (FurnaceBank.this.root().worlds.remove(key) != null) {
                  FurnaceBank.this.furnaceStates.clear();
                  FurnaceBank.this.save();
                  FurnaceBank.this.refreshProtected();
               }
            }
         }
      };
   }

   public synchronized Optional<BankData> data() {
      return Optional.ofNullable(this.root().worlds.get(worldKey()));
   }

   public synchronized void set(Dimension dimension, List<BlockPos> furnaces, List<BlockPos> chests, int stepX, int stepZ) {
      BankData d = new BankData();
      d.dimension = dimension.name();
      furnaces.forEach(p -> d.furnaces.add(new int[]{p.getX(), p.getY(), p.getZ()}));
      chests.forEach(p -> d.chests.add(new int[]{p.getX(), p.getY(), p.getZ()}));
      d.stepX = stepX;
      d.stepZ = stepZ;
      this.root().worlds.put(worldKey(), d);
      this.furnaceStates.clear();
      this.save();
      this.refreshProtected();
   }

   public synchronized boolean forget() {
      boolean had = this.root().worlds.remove(worldKey()) != null;
      this.furnaceStates.clear();
      this.job = null;
      this.save();
      this.refreshProtected();
      return had;
   }

   public synchronized void addChest(BlockPos pos) {
      this.data().ifPresent(d -> {
         d.chests.add(new int[]{pos.getX(), pos.getY(), pos.getZ()});
         this.save();
         this.refreshProtected();
      });
   }

   // ---------------------------------------------------------------- queries

   public boolean exists() {
      return this.data().isPresent();
   }

   public List<BlockPos> furnaces() {
      return this.data().map(d -> toPos(d.furnaces)).orElse(List.of());
   }

   public List<BlockPos> chests() {
      return this.data().map(d -> toPos(d.chests)).orElse(List.of());
   }

   public Optional<Dimension> dimension() {
      return this.data().map(d -> {
         try {
            return Dimension.valueOf(d.dimension);
         } catch (Exception e) {
            return Dimension.OVERWORLD;
         }
      });
   }

   private static List<BlockPos> toPos(List<int[]> list) {
      List<BlockPos> result = new ArrayList<>(list.size());
      for (int[] p : list) {
         if (p != null && p.length >= 3) {
            result.add(new BlockPos(p[0], p[1], p[2]));
         }
      }

      return result;
   }

   /** Centre of the row (for distance checks and walking there). */
   public Optional<BlockPos> center() {
      List<BlockPos> f = this.furnaces();
      return f.isEmpty() ? Optional.empty() : Optional.of(f.get(f.size() / 2));
   }

   public boolean inBankDimension() {
      return this.dimension().map(d -> d == WorldHelper.getCurrentDimension()).orElse(false);
   }

   /** True when AltoClef's own smelting should use the bank: same dimension, within {@link #AUTO_USE_RANGE} blocks. */
   public boolean usableFromHere(AltoClef mod) {
      if (mod == null || mod.getPlayer() == null || !this.exists() || !this.inBankDimension()) {
         return false;
      }

      Optional<BlockPos> c = this.center();
      return c.isPresent() && c.get().distToCenterSqr(mod.getPlayer().position()) <= AUTO_USE_RANGE * AUTO_USE_RANGE;
   }

   private volatile java.util.Set<Long> protectedSet = java.util.Set.of();
   private volatile Dimension protectedDimension;
   private volatile long protectedRefreshedAt;

   private void refreshProtected() {
      java.util.Set<Long> set = new java.util.HashSet<>();
      Optional<BankData> d = this.data();
      d.ifPresent(b -> {
         b.furnaces.forEach(p -> set.add(BlockPos.asLong(p[0], p[1], p[2])));
         b.chests.forEach(p -> set.add(BlockPos.asLong(p[0], p[1], p[2])));
      });
      this.protectedSet = set;
      this.protectedDimension = this.dimension().orElse(null);
      this.protectedRefreshedAt = System.currentTimeMillis();
   }

   /**
    * Bank blocks are protected from Baritone breaking/placing (wired through Settings#isPositionExplicitlyProtected).
    * Called on Baritone's hot path, so it reads a cached set refreshed every couple of seconds.
    */
   public boolean isProtected(BlockPos pos) {
      if (System.currentTimeMillis() - this.protectedRefreshedAt > 2000L) {
         this.refreshProtected();
      }

      java.util.Set<Long> set = this.protectedSet;
      return !set.isEmpty() && set.contains(pos.asLong()) && this.protectedDimension == WorldHelper.getCurrentDimension();
   }

   public static String itemId(Item item) {
      return BuiltInRegistries.ITEM.getKey(item).toString();
   }

   public static Item itemById(String id) {
      try {
         Identifier key = Identifier.parse(id);
         return BuiltInRegistries.ITEM.containsKey(key) ? BuiltInRegistries.ITEM.getValue(key) : Items.AIR;
      } catch (Exception e) {
         return Items.AIR;
      }
   }

   private static String posKey(BlockPos pos) {
      return pos.getX() + "," + pos.getY() + "," + pos.getZ();
   }

   /** Copy AltoClef's live container cache of bank chests into the saved snapshot (survives restarts). */
   public synchronized void refreshChestSnapshot(AltoClef mod) {
      Optional<BankData> d = this.data();
      if (d.isEmpty() || mod == null) {
         return;
      }

      boolean changed = false;
      for (BlockPos pos : this.chests()) {
         Optional<ContainerCache> cache = mod.getItemStorage().getContainerAtPosition(pos);
         if (cache.isEmpty()) {
            continue;
         }

         Map<String, Integer> counts = new LinkedHashMap<>();
         for (Item item : BuiltInRegistries.ITEM) {
            int c = cache.get().getItemCount(item);
            if (c > 0) {
               counts.put(itemId(item), c);
            }
         }

         if (!counts.equals(d.get().chestItems.get(posKey(pos)))) {
            d.get().chestItems.put(posKey(pos), counts);
            changed = true;
         }
      }

      if (changed) {
         this.save();
      }
   }

   /** Items of these kinds in the bank chests (live cache per chest when known, else the saved snapshot). */
   public int chestCount(AltoClef mod, Item... items) {
      Optional<BankData> d = this.data();
      if (d.isEmpty()) {
         return 0;
      }

      int total = 0;
      for (BlockPos pos : this.chests()) {
         Optional<ContainerCache> cache = mod == null ? Optional.empty() : mod.getItemStorage().getContainerAtPosition(pos);
         if (cache.isPresent()) {
            total += cache.get().getItemCount(items);
            continue;
         }

         Map<String, Integer> snap = d.get().chestItems.get(posKey(pos));
         if (snap != null) {
            for (Item item : items) {
               total += snap.getOrDefault(itemId(item), 0);
            }
         }
      }

      return total;
   }

   // ---------------------------------------------------------------- furnace runtime cache

   /** What a bank furnace held when last opened. */
   public static class FurnaceState {
      public ItemStack input = ItemStack.EMPTY;
      public ItemStack fuel = ItemStack.EMPTY;
      public ItemStack output = ItemStack.EMPTY;
      /** Remaining burn time of the current fuel item, in "items smelted". */
      public double burnLeft;
      /** Progress of the item being cooked, 0..1. */
      public double cookProgress;
      public long seenAtMs;

      /** Estimated time (ms) when the input slot will be empty. */
      public long estimatedDoneAt() {
         double itemsLeft = Math.max(0.0, this.input.getCount() - this.cookProgress);
         return this.seenAtMs + (long)(itemsLeft * 10_000L);
      }
   }

   public synchronized FurnaceState state(BlockPos pos) {
      return this.furnaceStates.get(pos);
   }

   public synchronized void putState(BlockPos pos, FurnaceState state) {
      this.furnaceStates.put(pos.immutable(), state);
   }

   // ---------------------------------------------------------------- @smelt job

   /** An explicit {@code @smelt} job; survives yielding to other queued commands. */
   public static class SmeltJob {
      public final String name;
      public final Item[] outputs;
      public final String materials;
      public final Item[] materialItems;
      public final int target;
      public int collected;

      public SmeltJob(String name, Item[] outputs, String materials, Item[] materialItems, int target) {
         this.name = name;
         this.outputs = outputs;
         this.materials = materials;
         this.materialItems = materialItems;
         this.target = target;
      }

      public boolean done() {
         return this.collected >= this.target;
      }
   }

   public synchronized SmeltJob job() {
      return this.job;
   }

   public synchronized void setJob(SmeltJob job) {
      this.job = job;
   }
}

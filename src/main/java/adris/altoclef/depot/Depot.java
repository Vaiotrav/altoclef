package adris.altoclef.depot;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.bank.FurnaceBank;
import adris.altoclef.depot.plan.ItemCategory;
import adris.altoclef.eventbus.EventBus;
import adris.altoclef.eventbus.events.ClientTickEvent;
import adris.altoclef.util.Dimension;
import adris.altoclef.util.helpers.WorldHelper;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.Vec3;

/**
 * The depot: the chests and barrels around one spot, with a saved copy of what each holds.
 *
 * <p>One depot per world and dimension, saved in {@code altoclef/depot.json}. {@code @depot set} records every chest
 * (any kind, a double chest counts once) and barrel within the radius; shulker boxes, ender chests, hoppers, droppers,
 * dispensers and furnaces are left out (they belong to machines or move with you). Whenever one of those containers is
 * open (by you or by the bot) its contents are copied into the depot's cache, so the depot knows what it holds without
 * opening everything again.</p>
 */
public final class Depot {
   public static final String FILE = "depot.json";
   public static final int DEFAULT_RADIUS = 8;
   private static final Depot INSTANCE = new Depot();
   private Root root;
   private boolean subscribed;
   private boolean dirty;
   private long lastSaveMs;
   private Box openBox;
   private int openTicks;
   // Protected positions of the current depot, rebuilt when the depot changes.
   private Set<BlockPos> protectedCache;
   private Object protectedFor;
   private int version;

   private Depot() {
   }

   public static Depot get() {
      return INSTANCE;
   }

   // ---------------------------------------------------------------- model

   @JsonIgnoreProperties(ignoreUnknown = true)
   public static class Root {
      /** world key ({@link adris.altoclef.world.WorldKey}) -> dimension name -> depot */
      public Map<String, Map<String, DepotData>> worlds = new LinkedHashMap<>();
   }

   @JsonIgnoreProperties(ignoreUnknown = true)
   public static class DepotData {
      public int[] center = new int[3];
      public int radius = DEFAULT_RADIUS;
      public List<Box> containers = new ArrayList<>();
      public long setAt;
      /** The expansion wall ({@code @depot expand}): startX, startZ, y, dirX, dirZ, faceX, faceZ; null until first used. */
      public int[] wall;
      /** Cells of the expansion wall filled so far (two per double chest). */
      public int wallCells;
      /** Temporary blocks the bot put down while labelling (removed at the next sort if a job was cut short). */
      public List<int[]> tempBlocks = new ArrayList<>();

      public adris.altoclef.depot.plan.WallPlanner.Wall wallPlan() {
         return this.wall == null || this.wall.length < 7 ? null
            : new adris.altoclef.depot.plan.WallPlanner.Wall(this.wall[0], this.wall[1], this.wall[2], this.wall[3], this.wall[4], this.wall[5], this.wall[6]);
      }

      public BlockPos centerPos() {
         return new BlockPos(this.center[0], this.center[1], this.center[2]);
      }
   }

   /** One container (a double chest is one box with {@code other} set). */
   @JsonIgnoreProperties(ignoreUnknown = true)
   public static class Box {
      public int[] pos;
      /** The other half of a double chest, or null. */
      public int[] other;
      public String kind = "chest";
      public int slots = 27;
      /** Empty slots when last seen, -1 if never opened. */
      public int free = -1;
      /** item id -> count, when last seen */
      public Map<String, Integer> items = new LinkedHashMap<>();
      /** When last seen open (ms), 0 = never. */
      public long seen;
      /** Sort label ({@link ItemCategory} name), or null. */
      public String category;

      public BlockPos blockPos() {
         return new BlockPos(this.pos[0], this.pos[1], this.pos[2]);
      }

      public BlockPos otherPos() {
         return this.other == null ? null : new BlockPos(this.other[0], this.other[1], this.other[2]);
      }

      public boolean covers(BlockPos p) {
         return p != null && (p.equals(this.blockPos()) || p.equals(this.otherPos()));
      }

      public boolean known() {
         return this.seen > 0;
      }

      public ItemCategory label() {
         return ItemCategory.parse(this.category);
      }

      public int count(Item item) {
         return this.items.getOrDefault(id(item), 0);
      }

      /** Free slots, or a full container's worth if never opened. */
      public int freeOrGuess() {
         return this.free >= 0 ? this.free : this.slots;
      }

      public String describe() {
         BlockPos p = this.blockPos();
         return (this.other != null ? "double " : "") + this.kind + " at " + p.getX() + " " + p.getY() + " " + p.getZ();
      }
   }

   // ---------------------------------------------------------------- ids

   public static String id(Item item) {
      Identifier key = BuiltInRegistries.ITEM.getKey(item);
      return "minecraft".equals(key.getNamespace()) ? key.getPath() : key.toString();
   }

   public static Item item(String id) {
      Identifier key = Identifier.tryParse(id.contains(":") ? id : "minecraft:" + id);
      if (key == null) {
         return Items.AIR;
      }

      return BuiltInRegistries.ITEM.getValue(key);
   }

   public static ItemCategory category(Item item) {
      boolean block = item instanceof BlockItem;
      boolean food = item.components().has(DataComponents.FOOD);
      boolean gear = item.components().has(DataComponents.TOOL) || item.components().has(DataComponents.WEAPON)
         || item.components().has(DataComponents.EQUIPPABLE) && !block || item.components().has(DataComponents.MAX_DAMAGE);
      return ItemCategory.of(id(item), block, food, gear);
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
               if (this.root.worlds == null) {
                  this.root.worlds = new LinkedHashMap<>();
               }
            } catch (Exception e) {
               Debug.logWarning("Could not read altoclef/" + FILE + " (" + e.getMessage() + "); the depot has to be set again (@depot set).");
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
         File tmp = new File(f.getParentFile(), FILE + ".tmp");
         new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT).writeValue(tmp, this.root());
         try {
            Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
         } catch (Exception e) {
            Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING);
         }

         this.dirty = false;
         this.lastSaveMs = System.currentTimeMillis();
      } catch (Exception e) {
         Debug.logWarning("Could not write altoclef/" + FILE + ": " + e.getMessage());
      }
   }

   private void changed() {
      this.dirty = true;
      this.version++;
   }

   /** Bumped whenever the depot or its cached contents change (for UIs). */
   public synchronized int version() {
      return this.version;
   }

   // ---------------------------------------------------------------- access

   /** The depot of the current world and dimension. */
   public synchronized Optional<DepotData> data() {
      Map<String, DepotData> dims = this.root().worlds.get(adris.altoclef.world.WorldKey.current());
      return dims == null ? Optional.empty() : Optional.ofNullable(dims.get(WorldHelper.getCurrentDimension().name()));
   }

   public synchronized boolean exists() {
      return this.data().isPresent() && !this.data().get().containers.isEmpty();
   }

   /** Dimensions of this world that have a depot (for "your depot is in the Nether" messages). */
   public synchronized List<Dimension> dimensions() {
      List<Dimension> out = new ArrayList<>();
      Map<String, DepotData> dims = this.root().worlds.get(adris.altoclef.world.WorldKey.current());
      if (dims != null) {
         for (String d : dims.keySet()) {
            try {
               out.add(Dimension.valueOf(d));
            } catch (Exception ignored) {
            }
         }
      }

      return out;
   }

   public synchronized List<Box> boxes() {
      return this.data().map(d -> d.containers).orElse(List.of());
   }

   public synchronized Optional<Box> box(BlockPos pos) {
      for (Box b : this.boxes()) {
         if (b.covers(pos)) {
            return Optional.of(b);
         }
      }

      return Optional.empty();
   }

   /** Distance from the player to the depot centre (infinite without a depot in this dimension). */
   public synchronized double distance() {
      AltoClef mod = AltoClef.getInstance();
      Optional<DepotData> d = this.data();
      if (d.isEmpty() || mod == null || mod.getPlayer() == null) {
         return Double.POSITIVE_INFINITY;
      }

      return mod.getPlayer().position().distanceTo(Vec3.atCenterOf(d.get().centerPos()));
   }

   /** A depot in this dimension within the {@code depotRange} setting (0 = never use it automatically). */
   public synchronized boolean usable() {
      AltoClef mod = AltoClef.getInstance();
      int range = mod != null && mod.getModSettings() != null ? mod.getModSettings().getDepotRange() : 300;
      return range > 0 && this.exists() && this.distance() <= range;
   }

   public synchronized int count(Item... items) {
      int total = 0;
      for (Box b : this.boxes()) {
         for (Item item : items) {
            total += b.count(item);
         }
      }

      return total;
   }

   /** item id -> count over the whole depot. */
   public synchronized Map<String, Integer> totals() {
      Map<String, Integer> totals = new LinkedHashMap<>();
      for (Box b : this.boxes()) {
         b.items.forEach((k, v) -> totals.merge(k, v, Integer::sum));
      }

      return totals;
   }

   public synchronized int freeSlots() {
      int free = 0;
      for (Box b : this.boxes()) {
         free += b.freeOrGuess();
      }

      return free;
   }

   public synchronized int capacity() {
      int slots = 0;
      for (Box b : this.boxes()) {
         slots += b.slots;
      }

      return slots;
   }

   public synchronized int unknownCount() {
      int n = 0;
      for (Box b : this.boxes()) {
         if (!b.known()) {
            n++;
         }
      }

      return n;
   }

   /** Depot containers are never broken or built over by the bot. */
   public synchronized boolean isProtected(BlockPos pos) {
      Optional<DepotData> d = this.data();
      if (d.isEmpty()) {
         return false;
      }

      if (this.protectedCache == null || this.protectedFor != d.get() || this.protectedCacheVersion != this.version) {
         Set<BlockPos> set = new HashSet<>();
         for (Box b : d.get().containers) {
            set.add(b.blockPos());
            if (b.otherPos() != null) {
               set.add(b.otherPos());
            }
         }

         this.protectedCache = set;
         this.protectedFor = d.get();
         this.protectedCacheVersion = this.version;
      }

      return this.protectedCache.contains(pos);
   }

   private int protectedCacheVersion = -1;

   // ---------------------------------------------------------------- set / detect

   /** Is this a block the depot uses (any chest kind, or a barrel)? */
   public static boolean isDepotBlock(BlockState state) {
      return state.getBlock() instanceof ChestBlock || state.getBlock() instanceof BarrelBlock;
   }

   /** Find the depot containers within {@code radius} (a box around {@code center}); double chests merged. */
   public static List<Box> detect(AltoClef mod, BlockPos center, int radius) {
      List<Box> found = new ArrayList<>();
      Set<BlockPos> seen = new HashSet<>();
      // The furnace bank's chests belong to the bank (fuel and farm materials), not to the depot.
      if (FurnaceBank.get().exists() && FurnaceBank.get().inBankDimension()) {
         seen.addAll(FurnaceBank.get().chests());
      }

      int dy = Math.min(radius, 6);
      for (BlockPos p : BlockPos.betweenClosed(center.offset(-radius, -dy, -radius), center.offset(radius, dy, radius))) {
         BlockPos pos = p.immutable();
         if (seen.contains(pos) || !mod.getChunkTracker().isChunkLoaded(pos)) {
            continue;
         }

         BlockState state = mod.getWorld().getBlockState(pos);
         if (!isDepotBlock(state)) {
            continue;
         }

         Box box = new Box();
         box.kind = id(state.getBlock().asItem());
         box.slots = 27;
         BlockPos main = pos;
         BlockPos other = null;
         if (state.getBlock() instanceof ChestBlock && state.hasProperty(ChestBlock.TYPE) && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            BlockPos partner = ChestBlock.getConnectedBlockPos(pos, state);
            if (seen.contains(partner)) {
               continue;
            }

            BlockState ps = mod.getWorld().getBlockState(partner);
            if (ps.getBlock() == state.getBlock() && ps.hasProperty(ChestBlock.TYPE) && ps.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
               // The LEFT half names the double chest, so either half finds the same box.
               boolean thisLeft = state.getValue(ChestBlock.TYPE) == ChestType.LEFT;
               main = thisLeft ? pos : partner;
               other = thisLeft ? partner : pos;
               box.slots = 54;
            }
         }

         seen.add(main);
         if (other != null) {
            seen.add(other);
         }

         box.pos = new int[]{main.getX(), main.getY(), main.getZ()};
         box.other = other == null ? null : new int[]{other.getX(), other.getY(), other.getZ()};
         found.add(box);
      }

      found.sort(wallOrder(center));
      return found;
   }

   /** Containers sorted along the depot (by angle around the centre, then bottom to top): neighbours stay together. */
   public static Comparator<Box> wallOrder(BlockPos center) {
      return Comparator.<Box>comparingDouble(b -> {
            double ax = (b.pos[0] + (b.other != null ? b.other[0] : b.pos[0])) / 2.0 - center.getX();
            double az = (b.pos[2] + (b.other != null ? b.other[2] : b.pos[2])) / 2.0 - center.getZ();
            double a = Math.atan2(az, ax);
            return Math.round(a * 32) / 32.0;
         })
         .thenComparingInt(b -> b.pos[1])
         .thenComparingInt(b -> b.pos[0])
         .thenComparingInt(b -> b.pos[2]);
   }

   /** Set (or re-set) the depot here. Contents and labels of containers that were already in it are kept. */
   public synchronized DepotData set(AltoClef mod, BlockPos center, int radius) {
      List<Box> found = detect(mod, center, radius);
      Map<String, DepotData> dims = this.root().worlds.computeIfAbsent(adris.altoclef.world.WorldKey.current(), k -> new LinkedHashMap<>());
      DepotData old = dims.get(WorldHelper.getCurrentDimension().name());
      if (old != null) {
         for (Box b : found) {
            for (Box o : old.containers) {
               if (o.covers(b.blockPos()) && o.slots == b.slots) {
                  b.items = o.items;
                  b.free = o.free;
                  b.seen = o.seen;
                  b.category = o.category;
               }
            }
         }
      }

      DepotData d = new DepotData();
      d.center = new int[]{center.getX(), center.getY(), center.getZ()};
      d.radius = radius;
      d.containers = found;
      d.setAt = System.currentTimeMillis();
      if (old != null && old.wall != null && old.centerPos().distManhattan(center) <= 2 * radius) {
         d.wall = old.wall;
         d.wallCells = old.wallCells;
      }

      if (old != null && old.tempBlocks != null) {
         d.tempBlocks = old.tempBlocks;
      }

      dims.put(WorldHelper.getCurrentDimension().name(), d);
      this.changed();
      this.save();
      return d;
   }

   /**
    * Look again for containers within the depot radius (new chests are added, removed ones dropped). Only while the
    * whole depot area is loaded, so standing far away never drops containers; false if skipped.
    */
   public synchronized boolean redetect(AltoClef mod) {
      Optional<DepotData> d = this.data();
      if (d.isEmpty()) {
         return false;
      }

      BlockPos c = d.get().centerPos();
      int r = d.get().radius;
      for (int cx = c.getX() - r >> 4; cx <= c.getX() + r >> 4; cx++) {
         for (int cz = c.getZ() - r >> 4; cz <= c.getZ() + r >> 4; cz++) {
            if (!mod.getChunkTracker().isChunkLoaded(new BlockPos(cx << 4, c.getY(), cz << 4))) {
               return false;
            }
         }
      }

      this.set(mod, c, r);
      return true;
   }

   /** Add a container (e.g. one the bot just placed) without a full re-scan. */
   public synchronized void addDetected(AltoClef mod, BlockPos pos) {
      Optional<DepotData> d = this.data();
      if (d.isEmpty() || this.box(pos).isPresent()) {
         return;
      }

      for (Box b : detect(mod, pos, 1)) {
         if (b.covers(pos)) {
            // A chest placed next to a single chest turns it into a double: replace the single.
            d.get().containers.removeIf(o -> b.covers(o.blockPos()) || o.otherPos() != null && b.covers(o.otherPos()));
            d.get().containers.add(b);
            d.get().containers.sort(wallOrder(d.get().centerPos()));
            this.changed();
            this.save();
            return;
         }
      }
   }

   public synchronized void setWall(adris.altoclef.depot.plan.WallPlanner.Wall wall, int cells) {
      this.data().ifPresent(d -> {
         d.wall = new int[]{wall.startX(), wall.startZ(), wall.y(), wall.dirX(), wall.dirZ(), wall.faceX(), wall.faceZ()};
         d.wallCells = cells;
         this.changed();
         this.save();
      });
   }

   public synchronized void addTempBlock(BlockPos pos) {
      this.data().ifPresent(d -> {
         if (d.tempBlocks == null) {
            d.tempBlocks = new ArrayList<>();
         }

         d.tempBlocks.add(new int[]{pos.getX(), pos.getY(), pos.getZ()});
         this.changed();
         this.save();
      });
   }

   public synchronized void removeTempBlock(BlockPos pos) {
      this.data().ifPresent(d -> {
         if (d.tempBlocks != null && d.tempBlocks.removeIf(a -> a[0] == pos.getX() && a[1] == pos.getY() && a[2] == pos.getZ())) {
            this.changed();
            this.save();
         }
      });
   }

   public synchronized List<BlockPos> tempBlocks() {
      List<BlockPos> out = new ArrayList<>();
      this.data().ifPresent(d -> {
         if (d.tempBlocks != null) {
            for (int[] a : d.tempBlocks) {
               out.add(new BlockPos(a[0], a[1], a[2]));
            }
         }
      });
      return out;
   }

   public synchronized void forget() {
      Map<String, DepotData> dims = this.root().worlds.get(adris.altoclef.world.WorldKey.current());
      if (dims != null && dims.remove(WorldHelper.getCurrentDimension().name()) != null) {
         this.changed();
         this.save();
      }
   }

   public synchronized void setLabel(Box box, ItemCategory category) {
      String c = category == null ? null : category.name();
      if (!java.util.Objects.equals(box.category, c)) {
         box.category = c;
         this.changed();
      }
   }

   // ---------------------------------------------------------------- world keys

   /** The depot file as a per-world store, for linking and forgetting worlds. */
   public adris.altoclef.world.WorldStore worldStore() {
      return new adris.altoclef.world.WorldStore() {
         @Override
         public String name() {
            return "depot";
         }

         @Override
         public List<File> files() {
            return List.of(file());
         }

         @Override
         public Set<String> keys() {
            synchronized (Depot.this) {
               Set<String> out = new java.util.LinkedHashSet<>();
               Depot.this.root().worlds.forEach((k, v) -> {
                  if (v != null && !v.isEmpty()) {
                     out.add(k);
                  }
               });
               return out;
            }
         }

         @Override
         public String summary(String key) {
            synchronized (Depot.this) {
               Map<String, DepotData> dims = Depot.this.root().worlds.get(key);
               if (dims == null || dims.isEmpty()) {
                  return null;
               }

               List<String> parts = new ArrayList<>();
               dims.forEach((dim, d) -> parts.add(dim.toLowerCase(java.util.Locale.ROOT) + " " + d.center[0] + " " + d.center[1] + " " + d.center[2] + ", "
                  + d.containers.size() + " containers"));
               return "depot (" + String.join("; ", parts) + ")";
            }
         }

         @Override
         public long lastChange(String key) {
            synchronized (Depot.this) {
               Map<String, DepotData> dims = Depot.this.root().worlds.get(key);
               long t = 0;
               if (dims != null) {
                  for (DepotData d : dims.values()) {
                     t = Math.max(t, d.setAt);
                     for (Box b : d.containers) {
                        t = Math.max(t, b.seen);
                     }
                  }
               }

               return t;
            }
         }

         @Override
         public int merge(String from, String to) {
            synchronized (Depot.this) {
               // Newest depot per dimension wins; an older one at another place stays under the old key.
               var r = adris.altoclef.world.WorldMerge.mergePerDimension(Depot.this.root().worlds, from, to, d -> d.setAt);
               if (r.changed() > 0) {
                  Depot.this.changed();
                  Depot.this.save();
               }

               return r.changed();
            }
         }

         @Override
         public void forget(String key) {
            synchronized (Depot.this) {
               if (Depot.this.root().worlds.remove(key) != null) {
                  Depot.this.changed();
                  Depot.this.save();
               }
            }
         }
      };
   }

   /** The saved containers of a world's depot in a dimension (for recognising a world by its depot), or empty. */
   public synchronized List<adris.altoclef.world.DepotMatch.Expected> savedBoxes(String key, String dimension) {
      List<adris.altoclef.world.DepotMatch.Expected> out = new ArrayList<>();
      Map<String, DepotData> dims = this.root().worlds.get(key);
      DepotData d = dims == null ? null : dims.get(dimension);
      if (d != null) {
         for (Box b : d.containers) {
            if (b.pos != null && b.pos.length >= 3) {
               out.add(new adris.altoclef.world.DepotMatch.Expected(b.pos[0], b.pos[1], b.pos[2], b.kind));
            }
         }
      }

      return out;
   }

   // ---------------------------------------------------------------- live cache updates

   public synchronized void init() {
      if (!this.subscribed) {
         this.subscribed = true;
         EventBus.subscribe(ClientTickEvent.class, evt -> this.tick());
      }
   }

   private synchronized void tick() {
      Player player = Minecraft.getInstance().player;
      AltoClef mod = AltoClef.getInstance();
      if (player == null || mod == null || !AltoClef.inGame()) {
         this.openBox = null;
         if (this.dirty) {
            this.save();
         }

         return;
      }

      AbstractContainerMenu menu = player.containerMenu;
      Box box = null;
      if (menu instanceof ChestMenu && menu != player.inventoryMenu) {
         Optional<BlockPos> last = mod.getItemStorage().getLastBlockPosInteraction();
         if (last.isPresent()) {
            box = this.box(last.get()).orElse(null);
         }
      }

      if (box != null) {
         if (box != this.openBox) {
            this.openBox = box;
            this.openTicks = 0;
         }

         // Copy a few ticks after opening (the server sends the contents), then every half second while open.
         if (++this.openTicks == 3 || this.openTicks % 10 == 0) {
            this.snapshot(box, menu);
         }
      } else if (this.openBox != null) {
         this.openBox = null;
         this.save();
      }

      if (this.dirty && System.currentTimeMillis() - this.lastSaveMs > 10_000L) {
         this.save();
      }
   }

   /** Copy what the open container holds into its box. */
   public synchronized void snapshot(Box box, AbstractContainerMenu menu) {
      int containerSlots = menu.slots.size() - 36;
      if (containerSlots <= 0) {
         return;
      }

      Map<String, Integer> items = new LinkedHashMap<>();
      int free = 0;
      for (int i = 0; i < containerSlots; i++) {
         ItemStack stack = menu.getSlot(i).getItem();
         if (stack.isEmpty()) {
            free++;
         } else {
            items.merge(id(stack.getItem()), stack.getCount(), Integer::sum);
         }
      }

      if (!items.equals(box.items) || box.free != free || box.slots != containerSlots || !box.known()) {
         box.items = items;
         box.free = free;
         box.slots = containerSlots;
         this.changed();
      }

      box.seen = System.currentTimeMillis();
   }

   /** Snapshot now if this box is the open container (tasks call this right after moving items). */
   public synchronized void snapshotIfOpen(Box box) {
      Player player = Minecraft.getInstance().player;
      if (player != null && player.containerMenu instanceof ChestMenu && box != null) {
         this.snapshot(box, player.containerMenu);
      }
   }

   // ---------------------------------------------------------------- text

   public static String dimName(Dimension d) {
      return switch (d) {
         case NETHER -> "Nether";
         case END -> "End";
         default -> "Overworld";
      };
   }

   /** "No depot" message that says what to do. */
   public static String missingMessage() {
      AltoClef mod = AltoClef.getInstance();
      String p = mod != null ? mod.getModSettings().getCommandPrefix() : "@";
      List<Dimension> dims = get().dimensions();
      if (!dims.isEmpty()) {
         return "No depot in this dimension (yours is in the " + dimName(dims.get(0)) + "). Go there, or stand among chests here and run " + p + "depot set.";
      }

      return "No depot yet: stand among your chests and run " + p + "depot set (or press 'Set depot here' in the H screen, Depot tab).";
   }
}

package adris.altoclef.design;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A box of block states: width (x) by height (y) by length (z), stored as palette indexes, layer by layer
 * ({@code index = (y * length + z) * width + x}, the Sponge schematic order). Palette entry 0 is always air; palette
 * entries are canonical {@link BlockStateString} text. Pure Java, so generators, transforms and file formats can be
 * unit tested.
 */
public final class BlockGrid {
   private final int width;
   private final int height;
   private final int length;
   private final int[] cells;
   private final List<String> palette = new ArrayList<>();
   private final Map<String, Integer> index = new HashMap<>();
   /** Raw (not yet canonical) text seen before, to skip re-parsing. */
   private final Map<String, Integer> rawIndex = new HashMap<>();

   public BlockGrid(int width, int height, int length) {
      if (width <= 0 || height <= 0 || length <= 0) {
         throw new IllegalArgumentException("Empty grid " + width + "x" + height + "x" + length);
      }

      long volume = (long)width * height * length;
      if (volume > 64_000_000L) {
         throw new IllegalArgumentException("Grid too big: " + width + "x" + height + "x" + length);
      }

      this.width = width;
      this.height = height;
      this.length = length;
      this.cells = new int[(int)volume];
      this.idOf(BlockStateString.AIR);
   }

   public int width() {
      return this.width;
   }

   public int height() {
      return this.height;
   }

   public int length() {
      return this.length;
   }

   public int volume() {
      return this.cells.length;
   }

   public boolean inside(int x, int y, int z) {
      return x >= 0 && y >= 0 && z >= 0 && x < this.width && y < this.height && z < this.length;
   }

   private int at(int x, int y, int z) {
      return (y * this.length + z) * this.width + x;
   }

   /** Palette index at a cell (0 = air); out of bounds reads as air. */
   public int id(int x, int y, int z) {
      return this.inside(x, y, z) ? this.cells[this.at(x, y, z)] : 0;
   }

   /** Block state text at a cell; out of bounds reads as air. */
   public String get(int x, int y, int z) {
      return this.palette.get(this.id(x, y, z));
   }

   public BlockStateString state(int x, int y, int z) {
      return BlockStateString.parse(this.get(x, y, z));
   }

   public void set(int x, int y, int z, String state) {
      if (this.inside(x, y, z)) {
         this.cells[this.at(x, y, z)] = this.idOf(state);
      }
   }

   public void set(int x, int y, int z, BlockStateString state) {
      this.set(x, y, z, state.toString());
   }

   public void setId(int x, int y, int z, int id) {
      if (id < 0 || id >= this.palette.size()) {
         throw new IllegalArgumentException("No palette entry " + id);
      }

      if (this.inside(x, y, z)) {
         this.cells[this.at(x, y, z)] = id;
      }
   }

   /** The palette index for a state (added if new). Accepts any spelling; stores canonical text. */
   public int idOf(String state) {
      Integer raw = this.rawIndex.get(state);
      if (raw != null) {
         return raw;
      }

      BlockStateString parsed = BlockRenames.modern(BlockStateString.parse(state));
      String canonical = parsed.isAir() ? BlockStateString.AIR : parsed.toString();
      Integer id = this.index.get(canonical);
      if (id == null) {
         id = this.palette.size();
         this.palette.add(canonical);
         this.index.put(canonical, id);
      }

      this.rawIndex.put(state, id);
      return id;
   }

   /** Palette entries (canonical state text), index 0 = air. */
   public List<String> palette() {
      return Collections.unmodifiableList(this.palette);
   }

   /** Cells that are neither air nor structure void. */
   public int solidCount() {
      boolean[] solid = this.solidPalette();
      int n = 0;
      for (int c : this.cells) {
         if (solid[c]) {
            n++;
         }
      }

      return n;
   }

   /** Per palette index: true unless air or structure void. */
   public boolean[] solidPalette() {
      boolean[] solid = new boolean[this.palette.size()];
      for (int i = 0; i < solid.length; i++) {
         BlockStateString s = BlockStateString.parse(this.palette.get(i));
         solid[i] = !s.isAir() && !s.isVoid();
      }

      return solid;
   }

   /** How many cells use each palette index. */
   public int[] counts() {
      int[] counts = new int[this.palette.size()];
      for (int c : this.cells) {
         counts[c]++;
      }

      return counts;
   }

   /** Fill a box (inclusive corners, clipped to the grid). */
   public void fill(int x0, int y0, int z0, int x1, int y1, int z1, String state) {
      int id = this.idOf(state);
      for (int y = Math.max(0, Math.min(y0, y1)); y <= Math.min(this.height - 1, Math.max(y0, y1)); y++) {
         for (int z = Math.max(0, Math.min(z0, z1)); z <= Math.min(this.length - 1, Math.max(z0, z1)); z++) {
            for (int x = Math.max(0, Math.min(x0, x1)); x <= Math.min(this.width - 1, Math.max(x0, x1)); x++) {
               this.cells[this.at(x, y, z)] = id;
            }
         }
      }
   }

   /** A copy turned and/or mirrored (see {@link Transform}); block states are turned with it. */
   public BlockGrid transformed(Transform t) {
      if (t.isIdentity()) {
         return this.copy();
      }

      int[] size = t.size(this.width, this.height, this.length);
      BlockGrid out = new BlockGrid(size[0], size[1], size[2]);
      int[] map = new int[this.palette.size()];
      for (int i = 0; i < map.length; i++) {
         map[i] = out.idOf(StateTransform.apply(this.palette.get(i), t));
      }

      for (int y = 0; y < this.height; y++) {
         for (int z = 0; z < this.length; z++) {
            for (int x = 0; x < this.width; x++) {
               int[] p = t.apply(x, z, this.width, this.length);
               out.cells[out.at(p[0], y, p[1])] = map[this.cells[this.at(x, y, z)]];
            }
         }
      }

      return out;
   }

   /** A copy with every palette entry mapped through {@code f} (a null result becomes air). */
   public BlockGrid mapped(java.util.function.UnaryOperator<String> f) {
      BlockGrid out = new BlockGrid(this.width, this.height, this.length);
      int[] map = new int[this.palette.size()];
      for (int i = 0; i < map.length; i++) {
         String to = f.apply(this.palette.get(i));
         map[i] = out.idOf(to == null ? BlockStateString.AIR : to);
      }

      for (int i = 0; i < this.cells.length; i++) {
         out.cells[i] = map[this.cells[i]];
      }

      return out;
   }

   public BlockGrid copy() {
      BlockGrid out = new BlockGrid(this.width, this.height, this.length);
      int[] map = new int[this.palette.size()];
      for (int i = 0; i < map.length; i++) {
         map[i] = out.idOf(this.palette.get(i));
      }

      for (int i = 0; i < this.cells.length; i++) {
         out.cells[i] = map[this.cells[i]];
      }

      return out;
   }

   /** The smallest box holding every non-air, non-void cell (this grid itself if it is already tight or empty). */
   public BlockGrid trimmed() {
      boolean[] solid = this.solidPalette();
      int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
      int maxX = -1, maxY = -1, maxZ = -1;
      for (int y = 0; y < this.height; y++) {
         for (int z = 0; z < this.length; z++) {
            for (int x = 0; x < this.width; x++) {
               if (solid[this.cells[this.at(x, y, z)]]) {
                  minX = Math.min(minX, x);
                  minY = Math.min(minY, y);
                  minZ = Math.min(minZ, z);
                  maxX = Math.max(maxX, x);
                  maxY = Math.max(maxY, y);
                  maxZ = Math.max(maxZ, z);
               }
            }
         }
      }

      if (maxX < 0 || minX == 0 && minY == 0 && minZ == 0 && maxX == this.width - 1 && maxY == this.height - 1 && maxZ == this.length - 1) {
         return this;
      }

      BlockGrid out = new BlockGrid(maxX - minX + 1, maxY - minY + 1, maxZ - minZ + 1);
      for (int y = minY; y <= maxY; y++) {
         for (int z = minZ; z <= maxZ; z++) {
            for (int x = minX; x <= maxX; x++) {
               out.set(x - minX, y - minY, z - minZ, this.get(x, y, z));
            }
         }
      }

      return out;
   }

   @Override
   public String toString() {
      return this.width + "x" + this.height + "x" + this.length;
   }
}

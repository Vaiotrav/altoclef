package adris.altoclef.design;

import adris.altoclef.design.Nbt.Compound;
import adris.altoclef.design.Nbt.ListTag;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.IntFunction;

/**
 * Reads and writes schematic files as {@link BlockGrid}s, pure Java:
 * <ul>
 *    <li>Sponge {@code .schem} versions 1-3 (WorldEdit) - read and write (version 2);</li>
 *    <li>Litematica {@code .litematic} - read (all regions merged) and write (one region);</li>
 *    <li>vanilla structure {@code .nbt} (structure blocks) - read; cells it leaves out become structure void;</li>
 *    <li>MCEdit/Schematica {@code .schematic} - read, with a caller-supplied table from legacy id*16+data to a state.</li>
 * </ul>
 */
public final class SchematicFormats {
   public static final List<String> EXTENSIONS = List.of("schem", "litematic", "schematic", "nbt");

   private SchematicFormats() {
   }

   /** A file's extension without the dot, lower case ("" if none). */
   public static String extension(String fileName) {
      int dot = fileName.lastIndexOf('.');
      return dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
   }

   public static boolean isSchematicFile(String fileName) {
      return EXTENSIONS.contains(extension(fileName));
   }

   /**
    * Read a schematic file.
    *
    * @param legacy legacy block table for {@code .schematic} files: (id * 16 + data) -> state text, or null for "air"
    */
   public static BlockGrid read(InputStream in, String fileName, IntFunction<String> legacy) throws IOException {
      Nbt.Named named = Nbt.read(in);
      Compound root = named.root();
      return switch (extension(fileName)) {
         case "schem" -> readSponge(root);
         case "litematic" -> readLitematic(root);
         case "nbt" -> readStructure(root);
         case "schematic" -> root.containsKey("Palette") || root.containsKey("Blocks") && root.get("Blocks") instanceof Compound
            ? readSponge(root)
            : readMcEdit(root, legacy);
         default -> {
            // Unknown extension: guess from the content.
            if (root.containsKey("Regions")) {
               yield readLitematic(root);
            } else if (root.containsKey("Palette") || root.containsKey("Schematic")) {
               yield readSponge(root);
            } else if (root.containsKey("size") && root.containsKey("blocks")) {
               yield readStructure(root);
            }

            yield readMcEdit(root, legacy);
         }
      };
   }

   // ------------------------------------------------------------ Sponge (.schem)

   static BlockGrid readSponge(Compound root) throws IOException {
      Compound s = root.getCompound("Schematic") != null ? root.getCompound("Schematic") : root;
      int w = s.getInt("Width", 0) & 0xFFFF;
      int h = s.getInt("Height", 0) & 0xFFFF;
      int l = s.getInt("Length", 0) & 0xFFFF;
      Compound palette;
      byte[] data;
      Compound blocks = s.getCompound("Blocks");
      if (blocks != null) {
         // Version 3.
         palette = blocks.getCompound("Palette");
         data = blocks.getByteArray("Data");
      } else {
         palette = s.getCompound("Palette");
         data = s.getByteArray("BlockData");
      }

      if (w <= 0 || h <= 0 || l <= 0 || palette == null || data == null) {
         throw new IOException("Not a Sponge schematic (missing size, palette or block data)");
      }

      BlockGrid grid = new BlockGrid(w, h, l);
      String[] byIndex = new String[maxIndex(palette) + 1];
      for (Map.Entry<String, Object> e : palette.entrySet()) {
         if (e.getValue() instanceof Number n && n.intValue() >= 0 && n.intValue() < byIndex.length) {
            byIndex[n.intValue()] = e.getKey();
         }
      }

      int[] ids = new int[byIndex.length];
      for (int i = 0; i < ids.length; i++) {
         ids[i] = grid.idOf(byIndex[i] == null ? BlockStateString.AIR : byIndex[i]);
      }

      int pos = 0;
      int cell = 0;
      int volume = w * h * l;
      while (cell < volume) {
         int value = 0;
         int shift = 0;
         int b;
         do {
            if (pos >= data.length) {
               throw new IOException("Schematic block data ends early (" + cell + "/" + volume + ")");
            }

            b = data[pos++];
            value |= (b & 0x7F) << shift;
            shift += 7;
            if (shift > 35) {
               throw new IOException("Bad varint in block data");
            }
         } while ((b & 0x80) != 0);

         int x = cell % w;
         int z = cell / w % l;
         int y = cell / (w * l);
         grid.setId(x, y, z, value >= 0 && value < ids.length ? ids[value] : 0);
         cell++;
      }

      return grid;
   }

   private static int maxIndex(Compound palette) {
      int max = 0;
      for (Object v : palette.values()) {
         if (v instanceof Number n) {
            max = Math.max(max, n.intValue());
         }
      }

      return Math.min(max, 1 << 20);
   }

   /** Sponge schematic version 2 (read by WorldEdit, Litematica, Baritone and most tools). */
   public static void writeSponge(BlockGrid grid, OutputStream out, String name, int dataVersion) throws IOException {
      List<String> palette = grid.palette();
      int[] counts = grid.counts();
      // Only palette entries in use, air first.
      int[] remap = new int[palette.size()];
      Compound pal = new Compound();
      int next = 0;
      for (int i = 0; i < palette.size(); i++) {
         if (i == 0 || counts[i] > 0) {
            remap[i] = next;
            pal.put(palette.get(i), next++);
         }
      }

      ByteArrayOutputStream data = new ByteArrayOutputStream();
      for (int y = 0; y < grid.height(); y++) {
         for (int z = 0; z < grid.length(); z++) {
            for (int x = 0; x < grid.width(); x++) {
               int v = remap[grid.id(x, y, z)];
               while ((v & ~0x7F) != 0) {
                  data.write(v & 0x7F | 0x80);
                  v >>>= 7;
               }

               data.write(v);
            }
         }
      }

      Compound root = Nbt.compound(
         "Version", 2,
         "DataVersion", dataVersion,
         "Width", (short)grid.width(),
         "Height", (short)grid.height(),
         "Length", (short)grid.length(),
         "Offset", new int[]{0, 0, 0},
         "PaletteMax", next,
         "Palette", pal,
         "BlockData", data.toByteArray(),
         "BlockEntities", Nbt.emptyCompoundList(),
         "Metadata", Nbt.compound("Name", name, "Author", "AltoClef", "Date", System.currentTimeMillis())
      );
      Nbt.write(out, "Schematic", root, true);
   }

   // ------------------------------------------------------------ Litematica (.litematic)

   static BlockGrid readLitematic(Compound root) throws IOException {
      Compound regions = root.getCompound("Regions");
      if (regions == null || regions.isEmpty()) {
         throw new IOException("Not a Litematica schematic (no regions)");
      }

      record Region(int x0, int y0, int z0, int sx, int sy, int sz, String[] palette, long[] states) {
      }

      List<Region> list = new ArrayList<>();
      int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
      int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
      for (Object o : regions.values()) {
         if (!(o instanceof Compound r)) {
            continue;
         }

         Compound pos = r.getCompound("Position");
         Compound size = r.getCompound("Size");
         ListTag pal = r.getList("BlockStatePalette");
         long[] states = r.getLongArray("BlockStates");
         if (pos == null || size == null || pal == null || states == null) {
            continue;
         }

         int sx = size.getInt("x", 0), sy = size.getInt("y", 0), sz = size.getInt("z", 0);
         if (sx == 0 || sy == 0 || sz == 0) {
            continue;
         }

         // A negative size means the region extends the other way from its position.
         int x0 = pos.getInt("x", 0) + (sx < 0 ? sx + 1 : 0);
         int y0 = pos.getInt("y", 0) + (sy < 0 ? sy + 1 : 0);
         int z0 = pos.getInt("z", 0) + (sz < 0 ? sz + 1 : 0);
         sx = Math.abs(sx);
         sy = Math.abs(sy);
         sz = Math.abs(sz);
         String[] palette = new String[pal.size()];
         for (int i = 0; i < palette.length; i++) {
            palette[i] = pal.get(i) instanceof Compound c ? stateFromCompound(c) : BlockStateString.AIR;
         }

         list.add(new Region(x0, y0, z0, sx, sy, sz, palette, states));
         minX = Math.min(minX, x0);
         minY = Math.min(minY, y0);
         minZ = Math.min(minZ, z0);
         maxX = Math.max(maxX, x0 + sx - 1);
         maxY = Math.max(maxY, y0 + sy - 1);
         maxZ = Math.max(maxZ, z0 + sz - 1);
      }

      if (list.isEmpty()) {
         throw new IOException("Litematica schematic has no readable regions");
      }

      BlockGrid grid = new BlockGrid(maxX - minX + 1, maxY - minY + 1, maxZ - minZ + 1);
      for (Region r : list) {
         int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(r.palette.length - 1));
         long mask = (1L << bits) - 1L;
         int[] ids = new int[r.palette.length];
         for (int i = 0; i < ids.length; i++) {
            ids[i] = grid.idOf(r.palette[i]);
         }

         long volume = (long)r.sx * r.sy * r.sz;
         if ((volume * bits + 63) / 64 > r.states.length) {
            throw new IOException("Litematica region data is too short");
         }

         for (int y = 0; y < r.sy; y++) {
            for (int z = 0; z < r.sz; z++) {
               for (int x = 0; x < r.sx; x++) {
                  long index = ((long)y * r.sz + z) * r.sx + x;
                  int v = (int)getPacked(r.states, index, bits, mask);
                  int id = v < ids.length ? ids[v] : 0;
                  // The grid starts as air; a later region's air doesn't erase an earlier region's blocks.
                  if (id != 0) {
                     grid.setId(r.x0 - minX + x, r.y0 - minY + y, r.z0 - minZ + z, id);
                  }
               }
            }
         }
      }

      return grid;
   }

   /** Litematica's packed array: entries of {@code bits} bits, back to back, possibly spanning two longs. */
   static long getPacked(long[] arr, long index, int bits, long mask) {
      long startOffset = index * bits;
      int startArr = (int)(startOffset >> 6);
      int endArr = (int)(((index + 1) * bits - 1) >> 6);
      int startBit = (int)(startOffset & 63);
      if (startArr == endArr) {
         return arr[startArr] >>> startBit & mask;
      }

      int endOffset = 64 - startBit;
      return (arr[startArr] >>> startBit | arr[endArr] << endOffset) & mask;
   }

   static void setPacked(long[] arr, long index, int bits, long value) {
      long startOffset = index * bits;
      int startArr = (int)(startOffset >> 6);
      int endArr = (int)(((index + 1) * bits - 1) >> 6);
      int startBit = (int)(startOffset & 63);
      long mask = (1L << bits) - 1L;
      arr[startArr] = arr[startArr] & ~(mask << startBit) | (value & mask) << startBit;
      if (startArr != endArr) {
         int endOffset = 64 - startBit;
         int bitsInEnd = bits - endOffset;
         arr[endArr] = arr[endArr] >>> bitsInEnd << bitsInEnd | (value & mask) >> endOffset;
      }
   }

   /** One-region Litematica schematic (format version 6). */
   public static void writeLitematic(BlockGrid grid, OutputStream out, String name, int dataVersion) throws IOException {
      List<String> palette = grid.palette();
      int[] counts = grid.counts();
      int[] remap = new int[palette.size()];
      ListTag pal = new ListTag(Nbt.COMPOUND);
      for (int i = 0; i < palette.size(); i++) {
         if (i == 0 || counts[i] > 0) {
            remap[i] = pal.size();
            pal.add(stateToCompound(palette.get(i)));
         }
      }

      int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(pal.size() - 1));
      long volume = (long)grid.volume();
      long[] states = new long[(int)((volume * bits + 63) / 64)];
      for (int y = 0; y < grid.height(); y++) {
         for (int z = 0; z < grid.length(); z++) {
            for (int x = 0; x < grid.width(); x++) {
               long index = ((long)y * grid.length() + z) * grid.width() + x;
               setPacked(states, index, bits, remap[grid.id(x, y, z)]);
            }
         }
      }

      long now = System.currentTimeMillis();
      Compound size = Nbt.compound("x", grid.width(), "y", grid.height(), "z", grid.length());
      Compound region = Nbt.compound(
         "Position", Nbt.compound("x", 0, "y", 0, "z", 0),
         "Size", size,
         "BlockStatePalette", pal,
         "BlockStates", states,
         "TileEntities", Nbt.emptyCompoundList(),
         "Entities", Nbt.emptyCompoundList(),
         "PendingBlockTicks", Nbt.emptyCompoundList(),
         "PendingFluidTicks", Nbt.emptyCompoundList()
      );
      Compound regions = new Compound();
      regions.put(name, region);
      Compound root = Nbt.compound(
         "MinecraftDataVersion", dataVersion,
         "Version", 6,
         "SubVersion", 1,
         "Metadata", Nbt.compound(
            "Name", name,
            "Author", "AltoClef",
            "Description", "",
            "RegionCount", 1,
            "TimeCreated", now,
            "TimeModified", now,
            "TotalBlocks", grid.solidCount(),
            "TotalVolume", grid.volume(),
            "EnclosingSize", Nbt.compound("x", grid.width(), "y", grid.height(), "z", grid.length())
         ),
         "Regions", regions
      );
      Nbt.write(out, "", root, true);
   }

   /** {Name: "minecraft:x", Properties: {k: v}} -> state text. */
   static String stateFromCompound(Compound c) {
      String name = c.getString("Name", BlockStateString.AIR);
      Compound props = c.getCompound("Properties");
      if (props == null || props.isEmpty()) {
         return BlockStateString.parse(name).toString();
      }

      TreeMap<String, String> p = new TreeMap<>();
      for (Map.Entry<String, Object> e : props.entrySet()) {
         p.put(e.getKey(), String.valueOf(e.getValue()));
      }

      return BlockStateString.of(name, p).toString();
   }

   static Compound stateToCompound(String state) {
      BlockStateString s = BlockStateString.parse(state);
      Compound c = Nbt.compound("Name", s.block());
      if (!s.props().isEmpty()) {
         Compound props = new Compound();
         s.props().forEach(props::put);
         c.put("Properties", props);
      }

      return c;
   }

   // ------------------------------------------------------------ vanilla structure (.nbt)

   static BlockGrid readStructure(Compound root) throws IOException {
      ListTag size = root.getList("size");
      ListTag blocks = root.getList("blocks");
      ListTag palette = root.getList("palette");
      if (palette == null && root.getList("palettes") != null && !root.getList("palettes").isEmpty()
         && root.getList("palettes").get(0) instanceof ListTag first) {
         palette = first;
      }

      if (size == null || size.size() != 3 || blocks == null || palette == null) {
         throw new IOException("Not a structure file (missing size, palette or blocks)");
      }

      int w = ((Number)size.get(0)).intValue();
      int h = ((Number)size.get(1)).intValue();
      int l = ((Number)size.get(2)).intValue();
      if (w <= 0 || h <= 0 || l <= 0) {
         throw new IOException("Empty structure");
      }

      BlockGrid grid = new BlockGrid(w, h, l);
      // Cells not listed are left alone when the structure is placed: structure void.
      grid.fill(0, 0, 0, w - 1, h - 1, l - 1, BlockStateString.VOID);
      int[] ids = new int[palette.size()];
      for (int i = 0; i < ids.length; i++) {
         ids[i] = grid.idOf(palette.get(i) instanceof Compound c ? stateFromCompound(c) : BlockStateString.AIR);
      }

      for (Object o : blocks) {
         if (!(o instanceof Compound b)) {
            continue;
         }

         ListTag pos = b.getList("pos");
         int state = b.getInt("state", -1);
         if (pos == null || pos.size() != 3 || state < 0 || state >= ids.length) {
            continue;
         }

         grid.setId(((Number)pos.get(0)).intValue(), ((Number)pos.get(1)).intValue(), ((Number)pos.get(2)).intValue(), ids[state]);
      }

      return grid;
   }

   // ------------------------------------------------------------ MCEdit / Schematica (.schematic)

   static BlockGrid readMcEdit(Compound root, IntFunction<String> legacy) throws IOException {
      int w = root.getInt("Width", 0) & 0xFFFF;
      int h = root.getInt("Height", 0) & 0xFFFF;
      int l = root.getInt("Length", 0) & 0xFFFF;
      byte[] blocks = root.getByteArray("Blocks");
      byte[] data = root.getByteArray("Data");
      byte[] add = root.getByteArray("AddBlocks");
      if (w <= 0 || h <= 0 || l <= 0 || blocks == null || blocks.length < w * h * l) {
         throw new IOException("Not an MCEdit schematic (missing size or blocks)");
      }

      // Schematica files may carry their own name -> id table.
      Compound mapping = root.getCompound("SchematicaMapping");
      String[] mapped = null;
      if (mapping != null) {
         mapped = new String[4096];
         for (Map.Entry<String, Object> e : mapping.entrySet()) {
            if (e.getValue() instanceof Number n && n.intValue() >= 0 && n.intValue() < mapped.length) {
               mapped[n.intValue()] = e.getKey();
            }
         }
      }

      BlockGrid grid = new BlockGrid(w, h, l);
      java.util.HashMap<Integer, Integer> cache = new java.util.HashMap<>();
      for (int i = 0; i < w * h * l; i++) {
         int id = blocks[i] & 0xFF;
         if (add != null && (i >> 1) < add.length) {
            int nibble = (i & 1) == 0 ? add[i >> 1] & 0x0F : (add[i >> 1] & 0xF0) >> 4;
            id |= nibble << 8;
         }

         int meta = data != null && i < data.length ? data[i] & 0x0F : 0;
         int key = id << 4 | meta;
         final String[] names = mapped;
         int pid = cache.computeIfAbsent(key, k -> {
            String state;
            if (names != null) {
               state = names[k >> 4];
            } else {
               state = legacy == null ? null : legacy.apply(k);
            }

            return grid.idOf(state == null ? BlockStateString.AIR : state);
         });
         int x = i % w;
         int z = i / w % l;
         int y = i / (w * l);
         grid.setId(x, y, z, pid);
      }

      return grid;
   }
}

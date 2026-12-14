package adris.altoclef.design;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class SchematicFormatsTest {
   private static BlockGrid sample(int w, int h, int l, int kinds, long seed) {
      BlockGrid g = new BlockGrid(w, h, l);
      Random r = new Random(seed);
      for (int y = 0; y < h; y++) {
         for (int z = 0; z < l; z++) {
            for (int x = 0; x < w; x++) {
               int k = r.nextInt(kinds);
               if (k > 0) {
                  g.set(x, y, z, "minecraft:test_block_" + k + (k % 3 == 0 ? "[facing=north,half=top]" : ""));
               }
            }
         }
      }

      return g;
   }

   private static void assertSameBlocks(BlockGrid a, BlockGrid b) {
      assertEquals(a.width(), b.width());
      assertEquals(a.height(), b.height());
      assertEquals(a.length(), b.length());
      for (int y = 0; y < a.height(); y++) {
         for (int z = 0; z < a.length(); z++) {
            for (int x = 0; x < a.width(); x++) {
               assertEquals(a.get(x, y, z), b.get(x, y, z), "at " + x + "," + y + "," + z);
            }
         }
      }
   }

   @Test
   void spongeRoundTripWithMultiByteVarints() throws IOException {
      // 300 kinds: palette indexes above 127 need two varint bytes.
      BlockGrid g = sample(9, 4, 7, 300, 1);
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      SchematicFormats.writeSponge(g, out, "test", 4000);
      BlockGrid back = SchematicFormats.read(new ByteArrayInputStream(out.toByteArray()), "x.schem", null);
      assertSameBlocks(g, back);
   }

   @Test
   void litematicRoundTripWithEntriesSpanningLongs() throws IOException {
      // 5 kinds -> 3 bits per entry, so entries cross 64-bit boundaries.
      for (int kinds : new int[]{2, 5, 37, 1000}) {
         BlockGrid g = sample(11, 3, 5, kinds, kinds);
         ByteArrayOutputStream out = new ByteArrayOutputStream();
         SchematicFormats.writeLitematic(g, out, "test", 4000);
         BlockGrid back = SchematicFormats.read(new ByteArrayInputStream(out.toByteArray()), "x.litematic", null);
         assertSameBlocks(g, back);
      }
   }

   @Test
   void packedArrayMatchesLitematicaLayout() {
      long[] arr = new long[3];
      int bits = 5;
      for (int i = 0; i < 38; i++) {
         SchematicFormats.setPacked(arr, i, bits, i % 32);
      }

      for (int i = 0; i < 38; i++) {
         assertEquals(i % 32, SchematicFormats.getPacked(arr, i, bits, 31));
      }

      // Entry 12 starts at bit 60: 4 bits in the first long, 1 in the second.
      assertEquals(12 & 0xF, (int)(arr[0] >>> 60));
      assertEquals(12 >> 4, (int)(arr[1] & 1));
   }

   @Test
   void litematicNegativeSizeRegionIsPlacedFromItsFarCorner() throws IOException {
      Nbt.Compound palette0 = Nbt.compound("Name", "minecraft:air");
      Nbt.Compound palette1 = Nbt.compound("Name", "minecraft:stone");
      long[] states = new long[1];
      // 2x1x1 region, both cells stone (index 1, 2 bits each).
      SchematicFormats.setPacked(states, 0, 2, 1);
      SchematicFormats.setPacked(states, 1, 2, 1);
      Nbt.Compound region = Nbt.compound(
         "Position", Nbt.compound("x", 5, "y", 0, "z", 0),
         "Size", Nbt.compound("x", -2, "y", 1, "z", 1),
         "BlockStatePalette", Nbt.list(Nbt.COMPOUND, List.of(palette0, palette1)),
         "BlockStates", states
      );
      Nbt.Compound other = Nbt.compound(
         "Position", Nbt.compound("x", 0, "y", 0, "z", 0),
         "Size", Nbt.compound("x", 1, "y", 1, "z", 1),
         "BlockStatePalette", Nbt.list(Nbt.COMPOUND, List.of(palette0, Nbt.compound("Name", "minecraft:dirt"))),
         "BlockStates", new long[]{1L}
      );
      Nbt.Compound regions = new Nbt.Compound();
      regions.put("a", region);
      regions.put("b", other);
      BlockGrid g = SchematicFormats.readLitematic(Nbt.compound("Regions", regions));
      // Region a covers x 4..5, region b x 0: grid x 0..5.
      assertEquals(6, g.width());
      assertEquals("minecraft:dirt", g.get(0, 0, 0));
      assertEquals("minecraft:air", g.get(3, 0, 0));
      assertEquals("minecraft:stone", g.get(4, 0, 0));
      assertEquals("minecraft:stone", g.get(5, 0, 0));
   }

   @Test
   void structureFileLeavesUnlistedCellsAsVoid() throws IOException {
      Nbt.Compound root = Nbt.compound(
         "DataVersion", 4000,
         "size", Nbt.list(Nbt.INT, List.of(2, 1, 2)),
         "palette", Nbt.list(Nbt.COMPOUND, List.of(
            Nbt.compound("Name", "minecraft:oak_planks"),
            Nbt.compound("Name", "minecraft:oak_stairs", "Properties", Nbt.compound("facing", "east", "half", "bottom"))
         )),
         "blocks", Nbt.list(Nbt.COMPOUND, List.of(
            Nbt.compound("pos", Nbt.list(Nbt.INT, List.of(0, 0, 0)), "state", 0),
            Nbt.compound("pos", Nbt.list(Nbt.INT, List.of(1, 0, 1)), "state", 1)
         ))
      );
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      Nbt.write(out, "", root, true);
      BlockGrid g = SchematicFormats.read(new ByteArrayInputStream(out.toByteArray()), "house.nbt", null);
      assertEquals("minecraft:oak_planks", g.get(0, 0, 0));
      assertEquals("minecraft:oak_stairs[facing=east,half=bottom]", g.get(1, 0, 1));
      assertEquals(BlockStateString.VOID, g.get(1, 0, 0));
      assertEquals(2, g.solidCount());
   }

   @Test
   void mcEditUsesTheLegacyTableAndAddBlocks() throws IOException {
      byte[] blocks = {1, 1, 0, (byte)200};
      byte[] data = {0, 1, 0, 0};
      byte[] add = {0, 0x10};
      Nbt.Compound root = Nbt.compound("Width", (short)2, "Height", (short)1, "Length", (short)2, "Materials", "Alpha",
         "Blocks", blocks, "Data", data, "AddBlocks", add);
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      Nbt.write(out, "Schematic", root, true);
      BlockGrid g = SchematicFormats.read(new ByteArrayInputStream(out.toByteArray()), "old.schematic", key -> switch (key) {
         case 16 -> "minecraft:stone";
         case 17 -> "minecraft:granite";
         case (256 + 200) << 4 -> "minecraft:some_high_id_block";
         default -> null;
      });
      assertEquals("minecraft:stone", g.get(0, 0, 0));
      assertEquals("minecraft:granite", g.get(1, 0, 0));
      assertEquals("minecraft:air", g.get(0, 0, 1));
      // Cell 3: AddBlocks high nibble of byte 1 = 1 -> id 256 + 200.
      assertEquals("minecraft:some_high_id_block", g.get(1, 0, 1));
   }

   @Test
   void garbageIsRejected() {
      assertThrows(IOException.class, () -> SchematicFormats.read(new ByteArrayInputStream(new byte[]{1, 2, 3}), "x.schem", null));
   }

   @Test
   void trimmedCropsToBlocks() {
      BlockGrid g = new BlockGrid(5, 5, 5);
      g.set(1, 2, 3, "minecraft:stone");
      g.set(2, 2, 3, "minecraft:stone");
      BlockGrid t = g.trimmed();
      assertEquals(2, t.width());
      assertEquals(1, t.height());
      assertEquals(1, t.length());
      assertEquals("minecraft:stone", t.get(1, 0, 0));
   }
}

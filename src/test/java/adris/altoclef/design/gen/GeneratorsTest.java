package adris.altoclef.design.gen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import adris.altoclef.design.BlockGrid;
import adris.altoclef.design.BlockStateString;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GeneratorsTest {
   /** Every block the building generators may use: all of them are in the bot's catalogue (it can gather them). */
   private static final Set<String> ALLOWED = Set.of("air", "andesite", "andesite_stairs", "barrel", "birch_door", "birch_fence", "birch_log", "birch_planks",
      "birch_pressure_plate", "birch_stairs", "bookshelf", "bricks", "calcite", "campfire", "chest", "chiseled_deepslate", "chiseled_sandstone",
      "chiseled_stone_bricks", "cobbled_deepslate", "cobbled_deepslate_stairs", "cobblestone", "cobblestone_stairs", "cracked_deepslate_bricks",
      "cracked_deepslate_tiles", "cracked_stone_bricks", "crafting_table", "cut_sandstone", "dark_oak_door", "dark_oak_fence", "dark_oak_log",
      "dark_oak_planks", "dark_oak_pressure_plate", "dark_oak_stairs", "deepslate_brick_slab", "deepslate_brick_stairs", "deepslate_brick_wall",
      "deepslate_bricks", "deepslate_tile_stairs", "deepslate_tiles", "furnace", "glass_pane", "iron_bars", "ladder", "lantern", "mossy_cobblestone",
      "mossy_cobblestone_stairs", "mossy_stone_brick_slab", "mossy_stone_brick_stairs", "mossy_stone_brick_wall", "mossy_stone_bricks", "oak_door", "oak_fence",
      "oak_leaves", "oak_log", "oak_planks", "oak_pressure_plate", "oak_stairs", "polished_andesite", "polished_deepslate", "polished_deepslate_slab",
      "polished_deepslate_stairs", "polished_deepslate_wall", "polished_granite", "polished_granite_stairs", "sandstone", "sandstone_slab", "sandstone_stairs",
      "sandstone_wall", "smoker", "smooth_sandstone", "smooth_sandstone_slab", "smooth_sandstone_stairs", "spruce_door", "spruce_fence", "spruce_log",
      "spruce_planks", "spruce_pressure_plate", "spruce_stairs", "spruce_trapdoor", "stone", "stone_brick_slab", "stone_brick_stairs", "stone_brick_wall",
      "stone_bricks", "stone_stairs", "structure_void", "vine", "white_bed");

   private static List<GenResult> everything(long seed) {
      List<GenResult> out = new ArrayList<>();
      for (String style : Style.NAMES) {
         out.add(WallGen.generate(24, 12, style, seed, true));
         out.add(WallGen.generate(9, 7, style, seed, true));
         out.add(WallGen.generate(40, 22, style, seed, false));
         out.add(TowerGen.generate(5, 20, style, seed));
         out.add(TowerGen.generate(3, 8, style, seed));
         out.add(CastleGen.generate(32, style, seed));
      }

      for (String style : HouseGen.STYLES) {
         out.add(HouseGen.generate(9, 7, 2, style, seed));
         out.add(HouseGen.generate(5, 5, 1, style, seed));
         out.add(HouseGen.generate(14, 10, 3, style, seed));
      }

      return out;
   }

   private static Map<String, Integer> counts(BlockGrid g) {
      Map<String, Integer> out = new HashMap<>();
      int[] counts = g.counts();
      for (int i = 0; i < counts.length; i++) {
         if (counts[i] > 0) {
            out.merge(BlockStateString.parse(g.palette().get(i)).block().replace("minecraft:", ""), counts[i], Integer::sum);
         }
      }

      return out;
   }

   private static String dump(BlockGrid g) {
      StringBuilder sb = new StringBuilder(g.width() + "x" + g.height() + "x" + g.length() + ";");
      for (int y = 0; y < g.height(); y++) {
         for (int z = 0; z < g.length(); z++) {
            for (int x = 0; x < g.width(); x++) {
               sb.append(g.get(x, y, z)).append('|');
            }
         }
      }

      return sb.toString();
   }

   @Test
   void sameSeedSameDesign() {
      assertEquals(dump(WallGen.generate(24, 12, "overgrown", 7, true).grid()), dump(WallGen.generate(24, 12, "overgrown", 7, true).grid()));
      assertEquals(dump(HouseGen.generate(9, 7, 2, "spruce", 7).grid()), dump(HouseGen.generate(9, 7, 2, "spruce", 7).grid()));
      assertEquals(dump(TowerGen.generate(5, 20, "sand", 7).grid()), dump(TowerGen.generate(5, 20, "sand", 7).grid()));
      assertEquals(dump(CastleGen.generate(40, "stone", 7).grid()), dump(CastleGen.generate(40, "stone", 7).grid()));
   }

   @Test
   void otherSeedOtherDesign() {
      assertNotEquals(dump(WallGen.generate(24, 12, "stone", 1, true).grid()), dump(WallGen.generate(24, 12, "stone", 2, true).grid()));
      assertNotEquals(dump(HouseGen.generate(9, 7, 2, "oak", 1).grid()), dump(HouseGen.generate(9, 7, 2, "oak", 2).grid()));
      assertNotEquals(dump(CastleGen.generate(40, "stone", 1).grid()), dump(CastleGen.generate(40, "stone", 2).grid()));
   }

   @Test
   void onlyGatherableBlocks() {
      for (long seed = 1; seed <= 3; seed++) {
         for (GenResult r : everything(seed)) {
            for (String state : r.grid().palette()) {
               String id = BlockStateString.parse(state).block();
               assertTrue(id.startsWith("minecraft:"), state);
               assertTrue(ALLOWED.contains(id.substring("minecraft:".length())), r.name() + " uses " + state);
            }
         }
      }
   }

   @Test
   void sizes() {
      GenResult wall = WallGen.generate(24, 12, "stone", 3, true);
      assertEquals(24, wall.grid().width());
      assertEquals(13, wall.grid().height(), "height plus one foundation layer");
      assertEquals(1, wall.groundOffset());
      assertEquals(7, wall.grid().length(), "4 deep at 12 high, plus the front plinth and the inner steps");
      GenResult tall = WallGen.generate(30, 20, "stone", 3, true);
      assertEquals(21, tall.grid().height());
      assertEquals(8, tall.grid().length(), "5 deep from 18 high");
      // Out of range numbers are brought into range.
      assertEquals(WallGen.MAX_LENGTH, WallGen.generate(5000, 12, "stone", 1, true).grid().width());
      assertEquals(WallGen.MIN_HEIGHT + 1, WallGen.generate(24, 1, "stone", 1, true).grid().height());
      GenResult house = HouseGen.generate(9, 7, 2, "oak", 3);
      assertEquals(11, house.grid().width(), "9 wide plus the chimney and gable overhang");
      assertEquals(11, house.grid().length(), "7 deep plus overhangs");
      GenResult tower = TowerGen.generate(5, 20, "stone", 3);
      assertEquals(TowerGen.size(5), tower.grid().width());
      assertEquals(tower.grid().width(), tower.grid().length());
      GenResult castle = CastleGen.generate(40, "stone", 3);
      assertEquals(40, castle.grid().width());
      assertEquals(40, castle.grid().length());
      assertEquals(CastleGen.MIN_SIZE, CastleGen.generate(3, "stone", 3).grid().width());
   }

   @Test
   void wallHasItsParts() {
      Map<String, Integer> c = counts(WallGen.generate(24, 12, "stone", 4, true).grid());
      assertTrue(c.getOrDefault("ladder", 0) >= 8, "a ladder up to the walkway: " + c);
      assertTrue(c.getOrDefault("lantern", 0) >= 2, "lanterns: " + c);
      assertTrue(c.getOrDefault("stone_brick_stairs", 0) > 20, "plinth, string course and corbels are stairs: " + c);
      assertTrue(c.getOrDefault("stone_brick_wall", 0) > 5, "walkway railing: " + c);
      assertFalse(counts(WallGen.generate(24, 12, "stone", 4, false).grid()).containsKey("lantern"), "nolanterns");
      assertTrue(counts(WallGen.generate(24, 12, "overgrown", 4, true).grid()).containsKey("vine"), "overgrown walls have vines");
      assertTrue(counts(WallGen.generate(24, 12, "sand", 4, true).grid()).containsKey("sandstone"));
      assertTrue(counts(WallGen.generate(24, 12, "deepslate", 4, true).grid()).containsKey("deepslate_bricks"));
   }

   @Test
   void wallHasArrowSlitsAndBattlements() {
      BlockGrid g = WallGen.generate(24, 12, "stone", 5, true).grid();
      int top = g.height() - 1;
      // Battlements: gaps (crenels) between merlons along the front of the top layer.
      int gaps = 0;
      int merlons = 0;
      for (int x = 0; x < g.width(); x++) {
         BlockStateString s = g.state(x, top, 1);
         if (s.isAir() || s.isVoid()) {
            gaps++;
         } else {
            merlons++;
         }
      }

      assertTrue(gaps >= 4 && merlons >= 8, "crenellation: " + gaps + " gaps, " + merlons + " merlons");
      // Arrow slits: air cells inside the wall's core below the walkway.
      int slitCells = 0;
      for (int x = 0; x < g.width(); x++) {
         for (int y = 2; y < g.height() - 5; y++) {
            if (g.state(x, y, 3).isAir()) {
               slitCells++;
            }
         }
      }

      assertTrue(slitCells >= 4, "slits through the wall: " + slitCells);
   }

   @Test
   void houseHasItsParts() {
      Map<String, Integer> c = counts(HouseGen.generate(9, 7, 2, "oak", 4).grid());
      assertEquals(2, c.getOrDefault("oak_door", 0), "one door (two halves): " + c);
      assertEquals(2, c.getOrDefault("white_bed", 0), "a bed upstairs (two halves): " + c);
      assertTrue(c.getOrDefault("glass_pane", 0) >= 4, "windows: " + c);
      assertTrue(c.containsKey("campfire"), "chimney: " + c);
      assertTrue(c.getOrDefault("ladder", 0) >= 4, "ladder upstairs: " + c);
      assertTrue(c.getOrDefault("calcite", 0) > 10, "white panels: " + c);
      assertTrue(c.getOrDefault("oak_log", 0) > 10, "timber frame: " + c);
      assertTrue(c.getOrDefault("spruce_stairs", 0) > 20, "roof: " + c);
      assertTrue(c.containsKey("crafting_table") && c.containsKey("chest"), "furniture: " + c);
   }

   @Test
   void towerAndCastleHaveTheirParts() {
      Map<String, Integer> t = counts(TowerGen.generate(5, 20, "stone", 4).grid());
      assertTrue(t.getOrDefault("ladder", 0) >= 15, "ladder to the top: " + t);
      assertTrue(t.getOrDefault("spruce_door", 0) == 2, "a door: " + t);
      assertTrue(t.getOrDefault("spruce_stairs", 0) > 20, "cone roof: " + t);
      BlockGrid castle = CastleGen.generate(40, "stone", 4).grid();
      Map<String, Integer> c = counts(castle);
      assertTrue(c.containsKey("iron_bars"), "a portcullis in the gate: " + c);
      assertTrue(c.getOrDefault("ladder", 0) > 40, "ladders in walls, towers and keep: " + c);
      assertEquals(4, c.getOrDefault("spruce_door", 0), "the keep's double door: " + c);
      // Corner towers are entered from the wall walkways: a doorway at walkway height (12 high walls: walk at 8).
      int tc = 7;
      for (int[] cell : new int[][]{{tc + 4, tc}, {tc + 5, tc}, {tc, tc + 4}, {tc, tc + 5}}) {
         assertTrue(castle.state(cell[0], 10, cell[1]).isAir() && castle.state(cell[0], 11, cell[1]).isAir(), "doorway at " + cell[0] + " " + cell[1]);
         assertFalse(castle.state(cell[0], 9, cell[1]).isAir(), "floor under the doorway at " + cell[0] + " " + cell[1]);
      }
   }

   @Test
   void laddersAndLanternsHang() {
      for (GenResult r : everything(6)) {
         BlockGrid g = r.grid();
         for (int y = 0; y < g.height(); y++) {
            for (int z = 0; z < g.length(); z++) {
               for (int x = 0; x < g.width(); x++) {
                  BlockStateString s = g.state(x, y, z);
                  String id = s.block();
                  if (id.equals("minecraft:ladder")) {
                     int[] back = switch (s.get("facing")) {
                        case "north" -> new int[]{0, 0, 1};
                        case "south" -> new int[]{0, 0, -1};
                        case "east" -> new int[]{-1, 0, 0};
                        default -> new int[]{1, 0, 0};
                     };
                     BlockStateString behind = g.state(x + back[0], y, z + back[2]);
                     assertTrue(Shapes.isFullOpaque(behind), r.name() + ": ladder at " + x + " " + y + " " + z + " has " + behind + " behind it");
                  } else if (id.equals("minecraft:lantern")) {
                     boolean hanging = "true".equals(s.get("hanging"));
                     BlockStateString support = g.state(x, hanging ? y + 1 : y - 1, z);
                     assertFalse(support.isAir() || support.isVoid(), r.name() + ": lantern at " + x + " " + y + " " + z + " hangs on nothing");
                  }
               }
            }
         }
      }
   }

   @Test
   void hiddenBlocksBecomeFiller() {
      BlockGrid g = new BlockGrid(3, 4, 3);
      g.fill(0, 0, 0, 2, 3, 2, "minecraft:stone_bricks");
      g.set(0, 3, 0, "minecraft:air");
      Finish.apply(g, 1, "minecraft:cobblestone");
      assertEquals("minecraft:cobblestone", g.get(1, 1, 1), "fully enclosed");
      assertEquals("minecraft:cobblestone", g.get(1, 0, 1), "below ground and enclosed");
      assertEquals("minecraft:stone_bricks", g.get(0, 1, 0), "on the outside");
      assertEquals("minecraft:stone_bricks", g.get(1, 3, 1), "top is open to the sky");
      BlockGrid h = new BlockGrid(3, 3, 1);
      h.set(1, 2, 0, "minecraft:stone");
      Finish.apply(h, 1, "minecraft:cobblestone");
      assertTrue(h.state(0, 0, 0).isVoid(), "air below ground is left alone (structure void)");
      assertTrue(h.state(0, 2, 0).isVoid(), "empty columns are not cleared");
   }

   @Test
   void foundationUnderTheFootprint() {
      for (GenResult r : everything(9)) {
         BlockGrid g = r.grid();
         int under = 0;
         int columns = 0;
         for (int x = 0; x < g.width(); x++) {
            for (int z = 0; z < g.length(); z++) {
               if (!g.state(x, 1, z).isAir() && !g.state(x, 1, z).isVoid()) {
                  columns++;
                  if (!g.state(x, 0, z).isAir() && !g.state(x, 0, z).isVoid()) {
                     under++;
                  }
               }
            }
         }

         assertTrue(under >= columns * 0.9, r.name() + ": foundation under " + under + " of " + columns + " ground blocks");
      }
   }
}

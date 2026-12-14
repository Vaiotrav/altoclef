package adris.altoclef.design;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

class BomTest {
   /** Items that exist in this fake registry. */
   private static final Set<String> ITEMS = Set.of(
      "oak_door", "oak_slab", "stone_bricks", "torch", "oak_sign", "white_bed", "candle", "sea_pickle", "snow", "flower_pot", "poppy",
      "wheat_seeds", "oak_stairs", "redstone", "cake", "red_candle", "dirt", "sunflower", "azalea", "stone_brick_wall", "zombie_head"
   );
   private static final Predicate<String> EXISTS = id -> id.startsWith("minecraft:") && ITEMS.contains(id.substring("minecraft:".length()));

   private static Bom bomOf(String... states) {
      BlockGrid g = new BlockGrid(states.length, 1, 1);
      for (int i = 0; i < states.length; i++) {
         g.set(i, 0, 0, states[i]);
      }

      return Bom.of(g, Map.of(), EXISTS);
   }

   @Test
   void doorsAndBedsCountOnce() {
      Bom b = bomOf("oak_door[half=lower,facing=north]", "oak_door[half=upper,facing=north]", "white_bed[part=foot]", "white_bed[part=head]",
         "sunflower[half=lower]", "sunflower[half=upper]");
      assertEquals(1, b.items().get("minecraft:oak_door"));
      assertEquals(1, b.items().get("minecraft:white_bed"));
      assertEquals(1, b.items().get("minecraft:sunflower"));
      assertEquals(3, b.cells());
   }

   @Test
   void doubleSlabsCountTwoAndCountsMultiply() {
      Bom b = bomOf("oak_slab[type=double]", "oak_slab[type=bottom]", "candle[candles=3,lit=false]", "sea_pickle[pickles=4,waterlogged=true]",
         "snow[layers=5]");
      assertEquals(3, b.items().get("minecraft:oak_slab"));
      assertEquals(3, b.items().get("minecraft:candle"));
      assertEquals(4, b.items().get("minecraft:sea_pickle"));
      assertEquals(5, b.items().get("minecraft:snow"));
      assertEquals(1, b.water());
   }

   @Test
   void waterloggedAndFluidSources() {
      Bom b = bomOf("oak_stairs[waterlogged=true,facing=east]", "water[level=0]", "water[level=3]", "lava[level=0]");
      assertEquals(2, b.water());
      assertEquals(1, b.lava());
      assertEquals(1, b.items().get("minecraft:oak_stairs"));
   }

   @Test
   void wallVariantsCropsAndPotsUseTheirItems() {
      Bom b = bomOf("wall_torch[facing=north]", "oak_wall_sign[facing=east]", "wheat[age=7]", "potted_poppy", "potted_azalea_bush",
         "redstone_wire[power=0]", "zombie_wall_head[facing=south]", "red_candle_cake[lit=false]", "farmland[moisture=7]");
      assertEquals(1, b.items().get("minecraft:torch"));
      assertEquals(1, b.items().get("minecraft:oak_sign"));
      assertEquals(1, b.items().get("minecraft:wheat_seeds"));
      assertEquals(2, b.items().get("minecraft:flower_pot"));
      assertEquals(1, b.items().get("minecraft:poppy"));
      assertEquals(1, b.items().get("minecraft:azalea"));
      assertEquals(1, b.items().get("minecraft:redstone"));
      assertEquals(1, b.items().get("minecraft:zombie_head"));
      assertEquals(1, b.items().get("minecraft:cake"));
      assertEquals(1, b.items().get("minecraft:red_candle"));
      assertEquals(1, b.items().get("minecraft:dirt"));
   }

   @Test
   void unobtainablesAreListedApartAndAirIsFree() {
      Bom b = bomOf("bedrock", "bedrock", "spawner", "command_block[conditional=false,facing=up]", "barrier", "light[level=15]",
         "infested_stone", "air", "cave_air", "structure_void", "stone_bricks");
      assertEquals(2, b.unobtainable().get("minecraft:bedrock"));
      assertEquals(1, b.unobtainable().get("minecraft:spawner"));
      assertEquals(1, b.unobtainable().get("minecraft:command_block"));
      assertEquals(1, b.unobtainable().get("minecraft:barrier"));
      assertEquals(1, b.unobtainable().get("minecraft:light"));
      assertEquals(1, b.unobtainable().get("minecraft:infested_stone"));
      assertEquals(Map.of("minecraft:stone_bricks", 1), b.items());
      assertEquals(1, b.cells());
      // Bedrock first: most cells.
      assertEquals("minecraft:bedrock", b.unobtainable().keySet().iterator().next());
   }

   @Test
   void substitutionsReplaceOrSkip() {
      BlockGrid g = new BlockGrid(3, 1, 1);
      g.set(0, 0, 0, "bedrock");
      g.set(1, 0, 0, "barrier");
      g.set(2, 0, 0, "stone_brick_wall[east=low]");
      Bom b = Bom.of(g, Map.of("minecraft:bedrock", "minecraft:stone_bricks", "minecraft:barrier", Bom.SKIP), EXISTS);
      assertEquals(1, b.items().get("minecraft:stone_bricks"));
      assertTrue(b.unobtainable().isEmpty());
      assertEquals(2, b.cells());
      assertNull(Bom.substitute(BlockStateString.parse("barrier"), Map.of("minecraft:barrier", "air")));
   }

   @Test
   void unknownBlocksWithoutAnItemAreUnobtainable() {
      Bom b = bomOf("minecraft:made_up_block", "othermod:thing");
      assertEquals(2, b.unobtainable().size());
      assertFalse(b.items().containsKey("minecraft:made_up_block"));
   }

   @Test
   void layersCountOnlyTheirCells() {
      BlockGrid g = new BlockGrid(2, 3, 1);
      g.fill(0, 0, 0, 1, 2, 0, "stone_bricks");
      assertEquals(2, Bom.ofLayers(g, 1, 1, Map.of(), EXISTS).items().get("minecraft:stone_bricks"));
      assertEquals(6, Bom.of(g, Map.of(), EXISTS).totalItems());
   }

   @Test
   void substitutedGridForSaving() {
      BlockGrid g = new BlockGrid(3, 1, 1);
      g.set(0, 0, 0, "minecraft:bedrock");
      g.set(1, 0, 0, "minecraft:stone_brick_stairs[facing=east,half=bottom,shape=straight,waterlogged=false]");
      g.set(2, 0, 0, "minecraft:barrier");
      Map<String, String> subs = new java.util.LinkedHashMap<>();
      subs.put("minecraft:bedrock", "stone");
      subs.put("minecraft:stone_brick_stairs", "minecraft:oak_stairs");
      subs.put("minecraft:barrier", Bom.SKIP);
      BlockGrid out = Bom.substituted(g, subs);
      assertEquals("minecraft:stone", out.get(0, 0, 0));
      assertEquals("minecraft:oak_stairs[facing=east,half=bottom,shape=straight,waterlogged=false]", out.get(1, 0, 0));
      assertEquals("minecraft:air", out.get(2, 0, 0));
      // The original is untouched, and no substitutions means the same grid.
      assertEquals("minecraft:bedrock", g.get(0, 0, 0));
      assertSame(g, Bom.substituted(g, Map.of()));
   }

   @Test
   void oldBlockNamesReadAsTodays() {
      BlockGrid g = new BlockGrid(3, 1, 1);
      g.set(0, 0, 0, "grass");
      g.set(1, 0, 0, "minecraft:wall_sign[facing=north]");
      g.set(2, 0, 0, "minecraft:stone_slab[type=bottom]");
      assertEquals("minecraft:short_grass", g.get(0, 0, 0));
      assertEquals("minecraft:oak_wall_sign[facing=north]", g.get(1, 0, 0));
      // Today's stone slab stays a stone slab; only 1.13 data means the smooth one.
      assertEquals("minecraft:stone_slab[type=bottom]", g.get(2, 0, 0));
      assertEquals("minecraft:smooth_stone_slab[type=double]", BlockRenames.from113(BlockStateString.parse("minecraft:stone_slab[type=double]")).toString());
      Bom bom = Bom.of(g, Map.of(), id -> id.equals("minecraft:short_grass") || id.equals("minecraft:oak_sign") || id.equals("minecraft:stone_slab"));
      assertEquals(1, bom.items().get("minecraft:short_grass"));
      assertEquals(1, bom.items().get("minecraft:oak_sign"));
      assertTrue(bom.unobtainable().isEmpty());
   }
}

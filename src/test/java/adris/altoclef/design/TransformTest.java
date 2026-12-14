package adris.altoclef.design;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TransformTest {
   private static String t(String state, Transform tr) {
      return StateTransform.apply(BlockStateString.parse(state), tr).toString();
   }

   @Test
   void quarterTurnMovesNorthEdgeToEastEdgeAndTurnsFacing() {
      Transform cw = new Transform(1, false, false);
      // 5 wide (x), 3 long (z): north edge cell (0, z=0) -> east edge.
      assertArrayEquals(new int[]{2, 0}, cw.apply(0, 0, 5, 3));
      assertArrayEquals(new int[]{0, 4}, cw.apply(4, 2, 5, 3));
      assertArrayEquals(new int[]{3, 5, 5}, cw.size(5, 5, 3));
      assertEquals("minecraft:oak_stairs[facing=east,half=bottom,shape=straight]", t("oak_stairs[facing=north,half=bottom,shape=straight]", cw));
   }

   @Test
   void fourQuarterTurnsAreIdentity() {
      Transform tr = Transform.NONE;
      for (int i = 0; i < 4; i++) {
         tr = tr.turnedClockwise();
      }

      assertTrue(tr.isIdentity());
   }

   @Test
   void mirrorBothWaysIsHalfTurn() {
      Transform m = new Transform(0, true, true);
      assertEquals(2, m.rotation());
      assertEquals("", m.mirror());
   }

   @Test
   void axisSwapsOnQuarterTurnOnly() {
      assertEquals("minecraft:oak_log[axis=z]", t("oak_log[axis=x]", new Transform(1, false, false)));
      assertEquals("minecraft:oak_log[axis=x]", t("oak_log[axis=x]", new Transform(2, false, false)));
      assertEquals("minecraft:oak_log[axis=y]", t("oak_log[axis=y]", new Transform(3, false, false)));
   }

   @Test
   void signRotationTurnsAndMirrors() {
      // 0 = facing south. A quarter turn clockwise: south -> west = 4.
      assertEquals("minecraft:oak_sign[rotation=4]", t("oak_sign[rotation=0]", new Transform(1, false, false)));
      // Mirror z (north/south): south (0) -> north (8).
      assertEquals("minecraft:oak_sign[rotation=8]", t("oak_sign[rotation=0]", Transform.of(0, "z")));
      // Mirror x (east/west): west (4) -> east (12).
      assertEquals("minecraft:oak_sign[rotation=12]", t("oak_sign[rotation=4]", Transform.of(0, "x")));
   }

   @Test
   void sideConnectionsMoveWithTheirSide() {
      String fence = "oak_fence[east=false,north=true,south=false,waterlogged=false,west=true]";
      assertEquals("minecraft:oak_fence[east=true,north=true,south=false,waterlogged=false,west=false]", t(fence, new Transform(1, false, false)));
      assertEquals("minecraft:oak_fence[east=true,north=true,south=false,waterlogged=false,west=false]", t(fence, Transform.of(0, "x")));
   }

   @Test
   void mirrorSwapsStairShapeHingeAndChestHalf() {
      Transform mx = Transform.of(0, "x");
      assertEquals("minecraft:stone_stairs[facing=west,half=top,shape=inner_right]", t("stone_stairs[facing=east,half=top,shape=inner_left]", mx));
      assertEquals("minecraft:oak_door[facing=north,half=lower,hinge=right,open=false]", t("oak_door[facing=north,half=lower,hinge=left,open=false]", mx));
      assertEquals("minecraft:chest[facing=north,type=right]", t("chest[facing=north,type=left]", mx));
      // A turn alone keeps handedness.
      assertEquals("minecraft:stone_stairs[facing=south,half=top,shape=inner_left]", t("stone_stairs[facing=east,half=top,shape=inner_left]", new Transform(1, false, false)));
   }

   @Test
   void railShapesTurn() {
      Transform cw = new Transform(1, false, false);
      assertEquals("minecraft:rail[shape=east_west]", t("rail[shape=north_south]", cw));
      assertEquals("minecraft:rail[shape=ascending_south]", t("rail[shape=ascending_east]", cw));
      // north_east corner turned clockwise: north->east, east->south = south_east.
      assertEquals("minecraft:rail[shape=south_east]", t("rail[shape=north_east]", cw));
      assertEquals("minecraft:rail[shape=north_west]", t("rail[shape=north_east]", Transform.of(0, "x")));
   }

   @Test
   void worldMirrorAfterQuarterTurnFlipsTheOtherSourceAxis() {
      Transform turned = new Transform(1, false, false);
      Transform m = turned.mirroredInWorld("x");
      assertTrue(m.mirrorZ());
      // Check on a cell: mirroring the turned grid along world x equals the transform's own mapping.
      int w = 4, l = 3;
      for (int x = 0; x < w; x++) {
         for (int z = 0; z < l; z++) {
            int[] p = turned.apply(x, z, w, l);
            int[] size = turned.size(w, 1, l);
            int[] expected = {size[0] - 1 - p[0], p[1]};
            assertArrayEquals(expected, m.apply(x, z, w, l));
         }
      }
   }

   @Test
   void gridTransformMovesBlocksAndStates() {
      BlockGrid g = new BlockGrid(3, 1, 2);
      g.set(0, 0, 0, "minecraft:furnace[facing=north,lit=false]");
      BlockGrid r = g.transformed(new Transform(1, false, false));
      assertEquals(2, r.width());
      assertEquals(3, r.length());
      assertEquals("minecraft:furnace[facing=east,lit=false]", r.get(1, 0, 0));
      assertEquals(1, r.solidCount());
   }
}

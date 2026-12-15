package adris.altoclef.portal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import adris.altoclef.portal.PortalPlan.Cell;
import adris.altoclef.portal.PortalPlan.Kind;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PortalPlanTest {
   /** Superflat: solid up to y = 63, air above; individual blocks can be overridden. */
   private static final class Flat implements PortalPlan.Terrain {
      final int top;
      final Map<Cell, Kind> blocks = new HashMap<>();

      Flat(int top) {
         this.top = top;
      }

      Flat put(int x, int y, int z, Kind k) {
         this.blocks.put(new Cell(x, y, z), k);
         return this;
      }

      @Override
      public Kind at(int x, int y, int z) {
         Kind k = this.blocks.get(new Cell(x, y, z));
         if (k != null) {
            return k;
         }

         return y <= this.top ? Kind.SOLID : Kind.CLEAR;
      }
   }

   @Test
   void frameIsAValidMinimalPortal() {
      // 2x3 inside, 10 obsidian, no corners: every inside cell has obsidian or inside next to it in the plane.
      assertEquals(10, PortalPlan.FRAME.size());
      assertEquals(6, PortalPlan.INTERIOR.size());
      Set<Cell> expected = new HashSet<>();
      for (int y = -1; y <= 3; y++) {
         for (int z = -1; z <= 2; z++) {
            boolean corner = (y == -1 || y == 3) && (z == -1 || z == 2);
            boolean inside = y >= 0 && y <= 2 && z >= 0 && z <= 1;
            if (!corner && !inside) {
               expected.add(new Cell(0, y, z));
            }
         }
      }

      assertEquals(expected, new HashSet<>(PortalPlan.FRAME));
      for (Cell c : PortalPlan.INTERIOR) {
         assertFalse(PortalPlan.FRAME.contains(c));
      }
   }

   @Test
   void everyFrameCellIsCastOnSomethingAlreadyThere() {
      // Casting order: each cell's cup floor is ground, mold, or an earlier frame cell (never a later one).
      Set<Cell> done = new HashSet<>();
      for (Cell f : PortalPlan.FRAME) {
         Cell below = f.plus(0, -1, 0);
         boolean ground = below.y() <= -2;
         boolean frameBelow = PortalPlan.FRAME.contains(below);
         assertTrue(ground || !frameBelow || done.contains(below), "frame below " + f + " is cast first");
         done.add(f);
      }
   }

   @Test
   void castCupEnclosesLavaOnAllSidesAndBelow() {
      List<Cell> cup = PortalPlan.CAST;
      for (Cell side : List.of(new Cell(0, -1, 0), new Cell(1, 0, 0), new Cell(-1, 0, 0), new Cell(0, 0, 1), new Cell(0, 0, -1))) {
         assertTrue(cup.contains(side), "cup has " + side);
      }
   }

   @Test
   void standingSpotIsOutsideThePortalPlane() {
      for (Cell f : PortalPlan.FRAME) {
         Cell s = PortalPlan.stand(f);
         assertEquals(-1, s.x(), "stand next to the plane, not in it");
         assertFalse(PortalPlan.INTERIOR.contains(s));
         // The water goes above the lava, never where the bot stands.
         assertFalse(PortalPlan.water(f).equals(s));
      }
   }

   @Test
   void moldNeverOverlapsFrameAndStaysNearThePortal() {
      Set<Cell> mold = PortalPlan.moldCells();
      for (Cell m : mold) {
         assertFalse(PortalPlan.FRAME.contains(m));
         assertTrue(m.x() >= -1 && m.x() <= 1);
         assertTrue(m.z() >= -2 && m.z() <= 3);
         assertTrue(m.y() >= -2 && m.y() <= 4);
      }

      // The whole inside is used as mold for the sides; it is cleared before lighting.
      assertTrue(mold.containsAll(PortalPlan.INTERIOR));
   }

   @Test
   void superflatSiteIsRightWhereThePlayerStands() {
      Flat world = new Flat(63);
      Optional<Cell> site = PortalPlan.findSite(world, new Cell(10, 64, 20), 6);
      assertTrue(site.isPresent());
      // Bottom frame on the ground (y 64), inside from y 65.
      assertEquals(new Cell(10, 65, 20), site.get());
   }

   @Test
   void moldCountOnFlatGround() {
      Flat world = new Flat(63);
      int n = PortalPlan.moldBlocksNeeded(world, new Cell(0, 65, 0));
      // Every mold cell above the ground is empty; ground cells already serve as the floor.
      long groundMold = PortalPlan.moldCells().stream().filter(c -> c.y() <= -2).count();
      assertEquals(PortalPlan.moldCells().size() - groundMold + PortalPlan.SPARE_MOLD_BLOCKS, n);
      assertTrue(n < 64, "one stack is enough: " + n);
   }

   @Test
   void movesAwayFromAHouseMadeOfPlanks() {
      Flat world = new Flat(63);
      // A plank wall right next to the player: lava must not be poured within 3 blocks of it.
      for (int y = 64; y <= 67; y++) {
         for (int z = -3; z <= 3; z++) {
            world.put(2, y, z, Kind.FLAMMABLE);
         }
      }

      Cell feet = new Cell(0, 64, 0);
      assertEquals("flammable blocks nearby", PortalPlan.whyNot(world, new Cell(0, 65, 0)));
      Optional<Cell> site = PortalPlan.findSite(world, feet, 8);
      assertTrue(site.isPresent());
      Cell o = site.get();
      assertNull(PortalPlan.whyNot(world, o));
      // Far enough from the wall at x = 2 in x, or past its end in z.
      boolean farX = o.x() + PortalPlan.CLEAR_MAX_X + PortalPlan.FLAMMABLE_MARGIN < 2 || o.x() + PortalPlan.CLEAR_MIN_X - PortalPlan.FLAMMABLE_MARGIN > 2;
      boolean farZ = o.z() + PortalPlan.CLEAR_MAX_Z + PortalPlan.FLAMMABLE_MARGIN < -3 || o.z() + PortalPlan.CLEAR_MIN_Z - PortalPlan.FLAMMABLE_MARGIN > 3;
      assertTrue(farX || farZ, "site " + o);
   }

   @Test
   void neverNextToWater() {
      Flat world = new Flat(63);
      world.put(0, 63, 3, Kind.LIQUID);
      assertEquals("water or lava nearby", PortalPlan.whyNot(world, new Cell(0, 65, 0)));
      Optional<Cell> site = PortalPlan.findSite(world, new Cell(0, 64, 0), 6);
      assertTrue(site.isPresent());
      assertNull(PortalPlan.whyNot(world, site.get()));
   }

   @Test
   void needsFlatGroundAndRoom() {
      Flat world = new Flat(63);
      world.put(1, 63, 2, Kind.CLEAR); // a hole in the floor
      assertEquals("ground not flat", PortalPlan.whyNot(world, new Cell(0, 65, 0)));
      world = new Flat(63);
      world.put(0, 68, 1, Kind.SOLID); // a block hanging in the way
      assertEquals("not enough room", PortalPlan.whyNot(world, new Cell(0, 65, 0)));
      world = new Flat(63);
      world.put(0, 65, 3, Kind.OTHER); // a chest where a mold block goes
      assertEquals("something in the way of the mold", PortalPlan.whyNot(world, new Cell(0, 65, 0)));
   }

   @Test
   void findsGroundALittleBelowTheFeet() {
      Flat world = new Flat(60); // the player is standing on a pillar, ground 3 below
      Cell feet = new Cell(0, 64, 0);
      for (int y = 61; y <= 63; y++) {
         world.put(0, y, 0, Kind.SOLID);
      }

      Optional<Cell> site = PortalPlan.findSite(world, feet, 6);
      assertTrue(site.isPresent());
      assertEquals(62, site.get().y());
   }

   @Test
   void noSiteInATightCave() {
      PortalPlan.Terrain cave = (x, y, z) -> y == 64 && Math.abs(x) <= 1 && Math.abs(z) <= 1 ? Kind.CLEAR : Kind.SOLID;
      assertTrue(PortalPlan.findSite(cave, new Cell(0, 64, 0), 6).isEmpty());
      assertNotNull(PortalPlan.whyNot(cave, new Cell(0, 65, 0)));
   }

   @Test
   void parsesCommandWords() {
      assertEquals(new PortalPlan.Options(true, false), PortalPlan.parseOptions(""));
      assertEquals(new PortalPlan.Options(true, false), PortalPlan.parseOptions(null));
      assertEquals(new PortalPlan.Options(true, true), PortalPlan.parseOptions("enter"));
      assertEquals(new PortalPlan.Options(false, false), PortalPlan.parseOptions("obsidian"));
      assertEquals(new PortalPlan.Options(false, true), PortalPlan.parseOptions(" Obsidian  ENTER "));
      assertEquals(new PortalPlan.Options(true, true), PortalPlan.parseOptions("bucket enter"));
      IllegalArgumentException e = org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> PortalPlan.parseOptions("now"));
      assertTrue(e.getMessage().contains("now"));
   }
}

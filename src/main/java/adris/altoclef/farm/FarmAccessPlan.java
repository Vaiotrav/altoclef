package adris.altoclef.farm;

import java.util.function.IntFunction;

/**
 * The permanent way up to a creeper farm from the sea: a cobblestone pillar at farm-local x 21, z 11 from the sea
 * surface up to the collection room, a ladder on its west side (x 20) from one block above the sea up to the corridor
 * floor, and a step under the ladder at the sea surface to climb onto out of the water. The corridor floor above the
 * ladder becomes a ladder too (the hatch), so one ladder runs from the sea to the AFK platform. On a new site the
 * column comes first and a ladder in the hatch's place gets the builder onto the pillar; the room's floor replaces it
 * (that ladder drops into the sea) and the hatch is opened again once the floor is in.
 *
 * <p>Heights are "dy", relative to the farm's bottom floor (see {@link CreeperFarmDesign}); pure numbers, no Minecraft
 * classes, so the layout is unit-tested.</p>
 */
public final class FarmAccessPlan {
   /** The ocean's top water block (sea level 63 is the air above it). */
   public static final int SEA_Y = 62;
   public static final int PILLAR_X = 21;
   public static final int LADDER_X = 20;
   public static final int Z = 11;
   /** The farm's own pillar starts at the room floor; the access pillar goes up to it (included, as the hatch's support). */
   public static final int TOP_DY = -29;
   /** The corridor floor over the ladder, opened into a ladder once the farm is built. */
   public static final int HATCH_DY = -29;

   public enum Kind {
      NONE,
      /** Cobblestone (any full block will do). */
      PILLAR,
      /** Cobblestone at the sea surface under the ladder. */
      STEP,
      LADDER
   }

   private FarmAccessPlan() {
   }

   /** The lowest level: the sea surface. */
   public static int bottomDy(int baseY) {
      return SEA_Y - baseY;
   }

   /** Whether the collection room is high enough above the sea for a ladder up to it. */
   public static boolean possible(int baseY) {
      return bottomDy(baseY) < TOP_DY - 2;
   }

   /** What the access column has at farm-local (x, dy, z): the pillar, the step, a ladder, or nothing (the hatch is separate). */
   public static Kind kindAt(int x, int dy, int z, int baseY) {
      int bottom = bottomDy(baseY);
      if (!possible(baseY) || z != Z || dy < bottom || dy > TOP_DY) {
         return Kind.NONE;
      }

      if (x == PILLAR_X) {
         return Kind.PILLAR;
      }

      if (x == LADDER_X && dy < TOP_DY) {
         return dy == bottom ? Kind.STEP : Kind.LADDER;
      }

      return Kind.NONE;
   }

   /** New cobblestone it takes: the pillar below the farm's own (which starts at the room floor) and the step. */
   public static int cobblestone(int baseY) {
      return possible(baseY) ? TOP_DY - bottomDy(baseY) + 1 : 0;
   }

   /** Ladders it takes: from above the step to under the corridor floor, the hatch, and the one used to climb onto the pillar on a new site. */
   public static int ladders(int baseY) {
      if (!possible(baseY)) {
         return 0;
      }

      int column = (TOP_DY - 1) - (bottomDy(baseY) + 1) + 1;
      return column + 2;
   }

   /** What a block of the column is, for {@link #safeDrop}. */
   public enum Space {
      AIR,
      WATER,
      RUNG,
      /** Anything else: a block to land on. */
      BLOCK
   }

   /**
    * Whether going down a ladder column from {@code fromY} to {@code seaY} is safe all the way: rungs slow the way down,
    * and each gap between them must end in water, in a drop of at most three blocks (no fall damage), or on a run of at
    * least four rungs (a fast fall can pass a rung or two between ticks, but not four in a row).
    */
   public static boolean safeDrop(IntFunction<Space> column, int fromY, int seaY) {
      int air = 0;
      for (int y = fromY; y >= seaY; y--) {
         Space s = column.apply(y);
         if (s == Space.WATER) {
            return true;
         }

         if (s == Space.RUNG) {
            int run = 0;
            while (run < 4 && y - run >= seaY && column.apply(y - run) == Space.RUNG) {
               run++;
            }

            if (air > 3 && run < 4) {
               return false;
            }

            air = 0;
         } else if (s == Space.BLOCK) {
            return air <= 3;
         } else {
            air++;
         }
      }

      return false;
   }

   /** How many blocks high the climb is, from the step to the corridor floor. */
   public static int height(int baseY) {
      return possible(baseY) ? TOP_DY - bottomDy(baseY) : 0;
   }
}

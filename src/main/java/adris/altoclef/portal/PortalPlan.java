package adris.altoclef.portal;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Layout and site choice for {@code @portal}. Pure Java (no Minecraft classes) so it is unit tested.
 *
 * <p>Coordinates are relative to the portal <b>origin</b>: the lower-left inside cell of the portal. The portal stands
 * in the plane x = 0 and is 2 wide (z = 0, 1) and 3 tall (y = 0..2) inside. The bottom frame (y = -1) sits on top of the
 * ground (y = -2): the bot never digs into the ground or into anything the player built.</p>
 *
 * <p>Each frame cell is cast the speedrun way: a cup of throwaway blocks ({@link #CAST}, the same shape as
 * {@code PlaceObsidianBucketTask.CAST_FRAME}) holds the lava, water poured on top turns it to obsidian. The bot stands at
 * {@link #stand} (one block towards -x and one up) while it pours.</p>
 */
public final class PortalPlan {
   private PortalPlan() {
   }

   /** One block, relative to the origin (or absolute, for sites). */
   public record Cell(int x, int y, int z) {
      public Cell plus(Cell o) {
         return new Cell(this.x + o.x, this.y + o.y, this.z + o.z);
      }

      public Cell plus(int dx, int dy, int dz) {
         return new Cell(this.x + dx, this.y + dy, this.z + dz);
      }
   }

   /** What a block is, as far as building a portal is concerned. */
   public enum Kind {
      /** Air, or something replaceable (grass, flowers, snow layer). */
      CLEAR,
      /** A full, non-flammable block we can stand on or cast against. */
      SOLID,
      /** A block lava can set on fire (planks, logs, wool, leaves...): probably someone's build. */
      FLAMMABLE,
      /** Water or lava. */
      LIQUID,
      /** Anything else (a chest, a torch, a fence, unloaded): never touched. */
      OTHER
   }

   /** The world, as the planner sees it. */
   @FunctionalInterface
   public interface Terrain {
      Kind at(int x, int y, int z);
   }

   /** Frame cells in casting order: bottom first, then the sides from the bottom up, then the top. */
   public static final List<Cell> FRAME = List.of(
      new Cell(0, -1, 0), new Cell(0, -1, 1),
      new Cell(0, 0, -1), new Cell(0, 0, 2),
      new Cell(0, 1, -1), new Cell(0, 1, 2),
      new Cell(0, 2, -1), new Cell(0, 2, 2),
      new Cell(0, 3, 0), new Cell(0, 3, 1)
   );

   /** The six cells inside the frame, where the portal forms. */
   public static final List<Cell> INTERIOR = List.of(
      new Cell(0, 0, 0), new Cell(0, 1, 0), new Cell(0, 2, 0),
      new Cell(0, 0, 1), new Cell(0, 1, 1), new Cell(0, 2, 1)
   );

   /** The cup around one cast cell (same as PlaceObsidianBucketTask.CAST_FRAME). */
   public static final List<Cell> CAST = List.of(
      new Cell(0, -1, 0), new Cell(0, -1, -1), new Cell(0, -1, 1), new Cell(-1, -1, 0), new Cell(1, -1, 0),
      new Cell(0, 0, -1), new Cell(0, 0, 1), new Cell(-1, 0, 0), new Cell(1, 0, 0),
      new Cell(1, 1, 0)
   );

   /** The box that has to be empty (air or plants) before we build: the frame, its casts' water and the bot's spots. */
   public static final int CLEAR_MIN_X = -1, CLEAR_MAX_X = 1, CLEAR_MIN_Y = -1, CLEAR_MAX_Y = 5, CLEAR_MIN_Z = -1, CLEAR_MAX_Z = 2;
   /** Lava can light flammable blocks up to 3 away: none of those within this many blocks of the work box. */
   public static final int FLAMMABLE_MARGIN = 3;
   /** Water or lava this close to the work box could flow into it: not allowed. */
   public static final int LIQUID_MARGIN = 2;
   /** Ground heights tried around the player's feet. */
   public static final int GROUND_SEARCH_UP = 2, GROUND_SEARCH_DOWN = 3;

   /** Where the bot stands while casting {@code frame}. */
   public static Cell stand(Cell frame) {
      return frame.plus(-1, 1, 0);
   }

   /** Where the water goes while casting {@code frame}. */
   public static Cell water(Cell frame) {
      return frame.plus(0, 1, 0);
   }

   /** Every cell some cast cup uses, frame cells excluded (relative to the origin). */
   public static Set<Cell> moldCells() {
      Set<Cell> out = new LinkedHashSet<>();
      for (Cell f : FRAME) {
         for (Cell c : CAST) {
            Cell m = f.plus(c);
            if (!FRAME.contains(m)) {
               out.add(m);
            }
         }
      }

      return out;
   }

   /** The obsidian-mode scaffold: the two top corners, so the top cells have something to be placed against. */
   public static List<Cell> obsidianScaffold() {
      return List.of(new Cell(0, 3, -1), new Cell(0, 3, 2));
   }

   /** Ground cells (relative) that must be solid. */
   public static List<Cell> groundCells() {
      List<Cell> out = new ArrayList<>();
      for (int x = CLEAR_MIN_X; x <= CLEAR_MAX_X; x++) {
         for (int z = CLEAR_MIN_Z; z <= CLEAR_MAX_Z; z++) {
            out.add(new Cell(x, CLEAR_MIN_Y - 1, z));
         }
      }

      return out;
   }

   /** True if a portal with its origin at {@code o} (absolute) can be built safely. */
   public static boolean fits(Terrain t, Cell o) {
      return whyNot(t, o) == null;
   }

   /** Null if a portal fits at {@code o}, else a short reason (for the Activity tab and the tests). */
   public static String whyNot(Terrain t, Cell o) {
      for (Cell g : groundCells()) {
         if (t.at(o.x + g.x, o.y + g.y, o.z + g.z) != Kind.SOLID) {
            return "ground not flat";
         }
      }

      for (int x = CLEAR_MIN_X; x <= CLEAR_MAX_X; x++) {
         for (int y = CLEAR_MIN_Y; y <= CLEAR_MAX_Y; y++) {
            for (int z = CLEAR_MIN_Z; z <= CLEAR_MAX_Z; z++) {
               if (t.at(o.x + x, o.y + y, o.z + z) != Kind.CLEAR) {
                  return "not enough room";
               }
            }
         }
      }

      for (Cell m : moldCells()) {
         Kind k = t.at(o.x + m.x, o.y + m.y, o.z + m.z);
         if (k != Kind.CLEAR && k != Kind.SOLID) {
            return "something in the way of the mold";
         }
      }

      int fm = FLAMMABLE_MARGIN;
      int lm = LIQUID_MARGIN;
      for (int x = CLEAR_MIN_X - fm; x <= CLEAR_MAX_X + fm; x++) {
         for (int y = CLEAR_MIN_Y - 1 - fm; y <= CLEAR_MAX_Y + fm; y++) {
            for (int z = CLEAR_MIN_Z - fm; z <= CLEAR_MAX_Z + fm; z++) {
               Kind k = t.at(o.x + x, o.y + y, o.z + z);
               if (k == Kind.FLAMMABLE) {
                  return "flammable blocks nearby";
               }

               boolean nearLiquid = x >= CLEAR_MIN_X - lm && x <= CLEAR_MAX_X + lm && y >= CLEAR_MIN_Y - 1 - lm && y <= CLEAR_MAX_Y + lm
                  && z >= CLEAR_MIN_Z - lm && z <= CLEAR_MAX_Z + lm;
               if (k == Kind.LIQUID && nearLiquid) {
                  return "water or lava nearby";
               }
            }
         }
      }

      return null;
   }

   /**
    * The nearest origin (absolute) within {@code radius} blocks (horizontally) of the player's feet {@code p} where a
    * portal fits, the player's own spot first. Ground is looked for a little above and below the feet.
    */
   public static Optional<Cell> findSite(Terrain t, Cell p, int radius) {
      List<int[]> offsets = new ArrayList<>();
      for (int dx = -radius; dx <= radius; dx++) {
         for (int dz = -radius; dz <= radius; dz++) {
            if (dx * dx + dz * dz <= radius * radius) {
               offsets.add(new int[]{dx, dz});
            }
         }
      }

      offsets.sort(Comparator.<int[]>comparingInt(a -> a[0] * a[0] + a[1] * a[1]).thenComparingInt(a -> a[0]).thenComparingInt(a -> a[1]));
      for (int[] d : offsets) {
         int x = p.x + d[0];
         int z = p.z + d[1];
         for (int dy = GROUND_SEARCH_UP; dy >= -GROUND_SEARCH_DOWN; dy--) {
            int g = p.y - 1 + dy;
            if (t.at(x, g, z) == Kind.SOLID && t.at(x, g + 1, z) == Kind.CLEAR) {
               Cell o = new Cell(x, g + 2, z);
               if (fits(t, o)) {
                  return Optional.of(o);
               }
            }
         }
      }

      return Optional.empty();
   }

   /** Mold blocks to bring for a portal at {@code o}: mold cells that are empty now, plus spares for retries. */
   public static int moldBlocksNeeded(Terrain t, Cell o) {
      int n = 0;
      for (Cell m : moldCells()) {
         if (t.at(o.x + m.x, o.y + m.y, o.z + m.z) == Kind.CLEAR) {
            n++;
         }
      }

      return n + SPARE_MOLD_BLOCKS;
   }

   /** Extra mold blocks: the bottom cast fills the second bottom cell for a moment, and a block can drop out of reach. */
   public static final int SPARE_MOLD_BLOCKS = 4;

   /** {@code @portal [bucket|obsidian] [enter]}, words in any order. */
   public record Options(boolean bucket, boolean enter) {
   }

   /** Parses the words after {@code @portal}; throws IllegalArgumentException naming a word it does not know. */
   public static Options parseOptions(String words) {
      boolean bucket = true;
      boolean enter = false;
      String w = words == null ? "" : words.strip().toLowerCase(java.util.Locale.ROOT);
      if (!w.isEmpty()) {
         for (String word : w.split("\\s+")) {
            switch (word) {
               case "bucket", "buckets", "water", "lava" -> bucket = true;
               case "obsidian", "obby" -> bucket = false;
               case "enter", "in", "go" -> enter = true;
               default -> throw new IllegalArgumentException("Unknown word '" + word + "'. Use: @portal [bucket|obsidian] [enter]");
            }
         }
      }

      return new Options(bucket, enter);
   }
}

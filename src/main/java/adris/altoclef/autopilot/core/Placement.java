package adris.altoclef.autopilot.core;

/**
 * Where a schematic's corner goes so the build stands in front of the player (schematics grow towards +x, +y, +z from
 * their corner), a few blocks away, centred on the player's line of sight.
 */
public final class Placement {
   public enum Facing {
      NORTH,
      SOUTH,
      EAST,
      WEST
   }

   private Placement() {
   }

   /** @return {x, y, z} of the corner. {@code gap}: free blocks between the player and the build. */
   public static int[] originInFront(int px, int py, int pz, Facing facing, int sizeX, int sizeZ, int gap) {
      int sx = Math.max(1, sizeX);
      int sz = Math.max(1, sizeZ);
      int step = gap + 1;
      return switch (facing) {
         case NORTH -> new int[]{px - sx / 2, py, pz - step - sz + 1};
         case SOUTH -> new int[]{px - sx / 2, py, pz + step};
         case EAST -> new int[]{px + step, py, pz - sz / 2};
         case WEST -> new int[]{px - step - sx + 1, py, pz - sz / 2};
      };
   }

   /**
    * One block of movement for the placement box, seen from a player looking {@code facing}: "left", "right", "farther",
    * "closer", "up" or "down". Returns {dx, dy, dz} (all 0 for an unknown word).
    */
   public static int[] nudge(Facing facing, String direction) {
      int fx = facing == Facing.EAST ? 1 : facing == Facing.WEST ? -1 : 0;
      int fz = facing == Facing.SOUTH ? 1 : facing == Facing.NORTH ? -1 : 0;
      // The player's right hand: looking south (+z) it points west (-x); looking east (+x) it points south (+z).
      int rx = -fz;
      int rz = fx;
      return switch (direction == null ? "" : direction) {
         case "farther" -> new int[]{fx, 0, fz};
         case "closer" -> new int[]{-fx, 0, -fz};
         case "right" -> new int[]{rx, 0, rz};
         case "left" -> new int[]{-rx, 0, -rz};
         case "up" -> new int[]{0, 1, 0};
         case "down" -> new int[]{0, -1, 0};
         default -> new int[]{0, 0, 0};
      };
   }

   /** Yaw in degrees (Minecraft: 0 = south, 90 = west, 180 = north, 270 = east) to the facing it is closest to. */
   public static Facing fromYaw(float yaw) {
      int q = Math.floorMod(Math.round(yaw / 90.0F), 4);
      return switch (q) {
         case 0 -> Facing.SOUTH;
         case 1 -> Facing.WEST;
         case 2 -> Facing.NORTH;
         default -> Facing.EAST;
      };
   }
}

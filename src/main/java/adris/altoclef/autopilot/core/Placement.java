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

package adris.altoclef.design;

import java.util.Locale;

/**
 * Where a design's footprint goes in the world. Pure math on horizontal directions named "north", "east", "south" and
 * "west" (north is -z, east is +x).
 *
 * <p>A placement keeps the block the player aimed at (the anchor) and the way they faced. The footprint starts at the
 * anchor and runs away from the player, centred sideways, so turning a design four times or mirroring it never makes it
 * creep away from where it was put.
 */
public final class Footprint {
   public static final String[] HORIZONTAL = new String[]{"north", "east", "south", "west"};

   private Footprint() {
   }

   /** Quarter turns that make a design's front (its north side, z = 0) face a player who looks toward {@code facing}. */
   public static int turnsToFace(String facing) {
      return switch (facing) {
         case "west" -> 1;
         case "north" -> 2;
         case "east" -> 3;
         default -> 0;
      };
   }

   /** {dx, dz} of one step toward a horizontal direction. */
   public static int[] step(String dir) {
      return switch (dir) {
         case "north" -> new int[]{0, -1};
         case "south" -> new int[]{0, 1};
         case "east" -> new int[]{1, 0};
         case "west" -> new int[]{-1, 0};
         default -> throw new IllegalArgumentException("not a horizontal direction: " + dir);
      };
   }

   /** The direction a quarter turn clockwise (seen from above). */
   public static String clockwise(String dir) {
      return switch (dir) {
         case "north" -> "east";
         case "east" -> "south";
         case "south" -> "west";
         default -> "north";
      };
   }

   public static String opposite(String dir) {
      return clockwise(clockwise(dir));
   }

   /**
    * Lowest north-west corner {x, z} of a footprint {@code w} wide (x) and {@code l} long (z) that starts at the anchor
    * and runs away from a player looking toward {@code facing}, centred on the anchor sideways.
    */
   public static int[] inFront(int ax, int az, String facing, int w, int l) {
      return switch (facing) {
         case "north" -> new int[]{ax - w / 2, az - l + 1};
         case "east" -> new int[]{ax, az - l / 2};
         case "west" -> new int[]{ax - w + 1, az - l / 2};
         default -> new int[]{ax - w / 2, az};
      };
   }

   /**
    * The world direction a word means: north/south/east/west (or n/s/e/w), or forward/back/left/right relative to a
    * player looking toward {@code facing}. Up and down are not horizontal: null for those and for unknown words.
    */
   public static String direction(String word, String facing) {
      String w = word.toLowerCase(Locale.ROOT);
      return switch (w) {
         case "north", "n" -> "north";
         case "south", "s" -> "south";
         case "east", "e" -> "east";
         case "west", "w" -> "west";
         case "forward", "forwards", "ahead", "front", "f", "away" -> facing;
         case "back", "backward", "backwards", "b", "closer", "toward", "towards" -> opposite(facing);
         case "right", "r" -> clockwise(facing);
         case "left", "l" -> opposite(clockwise(facing));
         default -> null;
      };
   }

   /** The horizontal direction nearest to a yaw in degrees (Minecraft: 0 = south, 90 = west, 180 = north, 270 = east). */
   public static String fromYaw(double yawDegrees) {
      int i = Math.floorMod((int)Math.floor(yawDegrees / 90.0 + 0.5), 4);
      return switch (i) {
         case 0 -> "south";
         case 1 -> "west";
         case 2 -> "north";
         default -> "east";
      };
   }
}

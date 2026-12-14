package adris.altoclef.design;

/**
 * How a schematic is turned when placed: first mirrored (in its own frame), then turned clockwise (seen from above) by
 * {@code rotation} quarter turns. Mirror x flips east/west ({@code x -> width-1-x}), mirror z flips north/south.
 * Turning clockwise takes north to east, east to south, and so on, like Minecraft's {@code Rotation.CLOCKWISE_90}.
 */
public record Transform(int rotation, boolean mirrorX, boolean mirrorZ) {
   public static final Transform NONE = new Transform(0, false, false);

   public Transform {
      rotation = Math.floorMod(rotation, 4);
      if (mirrorX && mirrorZ) {
         // Mirroring both ways is a half turn.
         rotation = (rotation + 2) % 4;
         mirrorX = false;
         mirrorZ = false;
      }
   }

   /** From degrees (0, 90, 180, 270; anything else rounds to the nearest quarter turn) and "x", "z" or "" mirror. */
   public static Transform of(int degrees, String mirror) {
      int quarter = Math.floorMod(Math.round(degrees / 90.0f), 4);
      String m = mirror == null ? "" : mirror.toLowerCase(java.util.Locale.ROOT);
      return new Transform(quarter, m.equals("x"), m.equals("z"));
   }

   public int degrees() {
      return this.rotation * 90;
   }

   /** "x", "z" or "". */
   public String mirror() {
      return this.mirrorX ? "x" : this.mirrorZ ? "z" : "";
   }

   public boolean isIdentity() {
      return this.rotation == 0 && !this.mirrorX && !this.mirrorZ;
   }

   /** One more clockwise quarter turn (as seen in the world). */
   public Transform turnedClockwise() {
      return new Transform(this.rotation + 1, this.mirrorX, this.mirrorZ);
   }

   /**
    * Mirrored along a world axis ("x" flips east/west as the player sees it, after the turn). With an odd number of
    * quarter turns, the world's x axis is the schematic's z axis.
    */
   public Transform mirroredInWorld(String axis) {
      boolean worldX = axis.equalsIgnoreCase("x");
      boolean sourceX = (this.rotation % 2 == 0) == worldX;
      // Mirror then rotate: M_world * R * M_src = R * M_src', with M_src' = M_src composed with the flip on sourceX.
      boolean mx = this.mirrorX;
      boolean mz = this.mirrorZ;
      if (sourceX) {
         mx = !mx;
      } else {
         mz = !mz;
      }

      return new Transform(this.rotation, mx, mz);
   }

   /** Size after the transform: width and length swap with an odd number of quarter turns. */
   public int[] size(int width, int height, int length) {
      return this.rotation % 2 == 0 ? new int[]{width, height, length} : new int[]{length, height, width};
   }

   /** Where cell (x, z) of a {@code width} x {@code length} grid ends up; returns {x', z'}. */
   public int[] apply(int x, int z, int width, int length) {
      int px = this.mirrorX ? width - 1 - x : x;
      int pz = this.mirrorZ ? length - 1 - z : z;
      int w = width;
      int l = length;
      for (int i = 0; i < this.rotation; i++) {
         int nx = l - 1 - pz;
         int nz = px;
         px = nx;
         pz = nz;
         int t = w;
         w = l;
         l = t;
      }

      return new int[]{px, pz};
   }

   /** A horizontal direction name after the transform; up, down and anything else are unchanged. */
   public String direction(String dir) {
      String d = dir;
      if (this.mirrorX) {
         d = d.equals("east") ? "west" : d.equals("west") ? "east" : d;
      }

      if (this.mirrorZ) {
         d = d.equals("north") ? "south" : d.equals("south") ? "north" : d;
      }

      for (int i = 0; i < this.rotation; i++) {
         d = switch (d) {
            case "north" -> "east";
            case "east" -> "south";
            case "south" -> "west";
            case "west" -> "north";
            default -> d;
         };
      }

      return d;
   }

   /** True if the transform flips handedness (left becomes right). */
   public boolean flipsHandedness() {
      return this.mirrorX ^ this.mirrorZ;
   }

   @Override
   public String toString() {
      return this.degrees() + "°" + (this.mirror().isEmpty() ? "" : " mirror " + this.mirror());
   }
}

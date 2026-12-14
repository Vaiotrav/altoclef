package adris.altoclef.design.gen;

/**
 * A player skin in the 64x64 layout (old 64x32 skins are converted the way the game does it), with the base layer
 * and the outer layer (hat, jacket, sleeves, trousers). Pixels are ARGB. Pure Java, so the statue generator can be
 * tested without the game.
 */
public final class Skin {
   public static final int SIZE = 64;
   /** ARGB, 64x64. */
   private final int[] px;
   public final boolean slim;
   /** True if the file was the old 64x32 layout. */
   public final boolean legacy;

   /** The parts of the player model with their size in skin pixels (arms are 3 wide on slim skins). */
   public enum Part {
      HEAD(0, 0, 32, 0, 8, 8, 8),
      BODY(16, 16, 16, 32, 8, 12, 4),
      RIGHT_ARM(40, 16, 40, 32, 4, 12, 4),
      LEFT_ARM(32, 48, 48, 48, 4, 12, 4),
      RIGHT_LEG(0, 16, 0, 32, 4, 12, 4),
      LEFT_LEG(16, 48, 0, 48, 4, 12, 4);

      final int u;
      final int v;
      final int ou;
      final int ov;
      final int w;
      final int h;
      final int d;

      Part(int u, int v, int ou, int ov, int w, int h, int d) {
         this.u = u;
         this.v = v;
         this.ou = ou;
         this.ov = ov;
         this.w = w;
         this.h = h;
         this.d = d;
      }

      public boolean arm() {
         return this == RIGHT_ARM || this == LEFT_ARM;
      }

      /** Width in skin pixels. */
      public int width(boolean slim) {
         return slim && this.arm() ? 3 : this.w;
      }

      public int height() {
         return this.h;
      }

      public int depth() {
         return this.d;
      }
   }

   /**
    * Faces of a part as the player sees themselves: FRONT is the face side, RIGHT the player's right-hand side, TOP the
    * side toward the sky when standing.
    */
   public enum Face {
      FRONT,
      BACK,
      RIGHT,
      LEFT,
      TOP,
      BOTTOM
   }

   private Skin(int[] px, boolean slim, boolean legacy) {
      this.px = px;
      this.slim = slim;
      this.legacy = legacy;
   }

   /**
    * A skin from its pixels (ARGB, row by row). Accepts 64x64 and old 64x32 skins, and bigger HD skins of the same
    * shape (128x128 ...), which are scaled down. {@code slim}: true or false to choose the arm width, null to detect it.
    *
    * @throws IllegalArgumentException with a plain explanation if the picture isn't a skin
    */
   public static Skin of(int[] argb, int width, int height, Boolean slim) {
      if (argb == null || width <= 0 || height <= 0 || argb.length < width * height) {
         throw new IllegalArgumentException("the picture is empty");
      }

      if (width % 64 != 0 || height != width && height * 2 != width) {
         throw new IllegalArgumentException("a skin is 64x64 (or the old 64x32) pixels, but this picture is " + width + "x" + height);
      }

      int unit = width / 64;
      boolean legacy = height * 2 == width;
      int[] px = new int[SIZE * SIZE];
      int rows = legacy ? 32 : 64;
      for (int y = 0; y < rows; y++) {
         for (int x = 0; x < SIZE; x++) {
            px[y * SIZE + x] = argb[(y * unit) * width + x * unit];
         }
      }

      if (legacy) {
         convertLegacy(px);
      }

      boolean isSlim = slim != null ? slim : !legacy && detectSlim(px);
      // The game draws the base layer fully opaque.
      opaque(px, 0, 0, 32, 16);
      opaque(px, 0, 16, 64, 32);
      opaque(px, 16, 48, 48, 64);
      return new Skin(px, isSlim, legacy);
   }

   /** Slim skins leave the last two columns of the right arm's back empty. */
   static boolean detectSlim(int[] px) {
      for (int y = 20; y < 32; y++) {
         for (int x = 54; x < 56; x++) {
            if (px[y * SIZE + x] >>> 24 >= 128) {
               return false;
            }
         }
      }

      return true;
   }

   private static void opaque(int[] px, int x0, int y0, int x1, int y1) {
      for (int y = y0; y < y1; y++) {
         for (int x = x0; x < x1; x++) {
            px[y * SIZE + x] |= 0xFF000000;
         }
      }
   }

   /** Old skins: the left arm and leg are the right ones mirrored; a hat layer with no see-through pixel is ignored. */
   private static void convertLegacy(int[] px) {
      copy(px, 4, 16, 16, 32, 4, 4);
      copy(px, 8, 16, 16, 32, 4, 4);
      copy(px, 0, 20, 24, 32, 4, 12);
      copy(px, 4, 20, 16, 32, 4, 12);
      copy(px, 8, 20, 8, 32, 4, 12);
      copy(px, 12, 20, 16, 32, 4, 12);
      copy(px, 44, 16, -8, 32, 4, 4);
      copy(px, 48, 16, -8, 32, 4, 4);
      copy(px, 40, 20, 0, 32, 4, 12);
      copy(px, 44, 20, -8, 32, 4, 12);
      copy(px, 48, 20, -16, 32, 4, 12);
      copy(px, 52, 20, -8, 32, 4, 12);
      boolean seeThrough = false;
      for (int y = 0; y < 32 && !seeThrough; y++) {
         for (int x = 32; x < 64; x++) {
            if (px[y * SIZE + x] >>> 24 < 128) {
               seeThrough = true;
               break;
            }
         }
      }

      if (!seeThrough) {
         for (int y = 0; y < 32; y++) {
            for (int x = 32; x < 64; x++) {
               px[y * SIZE + x] &= 0x00FFFFFF;
            }
         }
      }
   }

   /** Copy a w x h rectangle at (x, y) to (x + dx, y + dy), mirrored left-right. */
   private static void copy(int[] px, int x, int y, int dx, int dy, int w, int h) {
      for (int j = 0; j < h; j++) {
         for (int i = 0; i < w; i++) {
            px[(y + dy + j) * SIZE + x + dx + i] = px[(y + j) * SIZE + x + w - 1 - i];
         }
      }
   }

   /** Width and height of a face in skin pixels. */
   public int[] faceSize(Part part, Face face) {
      int w = part.width(this.slim);
      return switch (face) {
         case FRONT, BACK -> new int[]{w, part.h};
         case RIGHT, LEFT -> new int[]{part.d, part.h};
         case TOP, BOTTOM -> new int[]{w, part.d};
      };
   }

   /** Top-left of a face in the skin, for a layer starting at (u, v). */
   private int[] faceOrigin(Part part, Face face, int u, int v) {
      int w = part.width(this.slim);
      int d = part.d;
      return switch (face) {
         case TOP -> new int[]{u + d, v};
         case BOTTOM -> new int[]{u + d + w, v};
         case RIGHT -> new int[]{u, v + d};
         case FRONT -> new int[]{u + d, v + d};
         case LEFT -> new int[]{u + d + w, v + d};
         case BACK -> new int[]{u + d + w + d, v + d};
      };
   }

   /**
    * The colour seen at (i, j) of a face (i from the left and j from the top, as the face appears in the skin file):
    * the outer layer where it is solid, else the base layer. ARGB, always opaque.
    */
   public int color(Part part, Face face, int i, int j) {
      int[] o = this.faceOrigin(part, face, part.ou, part.ov);
      int outer = this.px[(o[1] + j) * SIZE + o[0] + i];
      if (outer >>> 24 >= 128) {
         return outer | 0xFF000000;
      }

      int[] b = this.faceOrigin(part, face, part.u, part.v);
      return this.px[(b[1] + j) * SIZE + b[0] + i] | 0xFF000000;
   }

   /** A raw pixel of the 64x64 skin (ARGB). */
   public int pixel(int x, int y) {
      return this.px[y * SIZE + x];
   }
}

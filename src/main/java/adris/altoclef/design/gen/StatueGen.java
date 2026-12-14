package adris.altoclef.design.gen;

import adris.altoclef.design.BlockGrid;
import java.util.Locale;

/**
 * A statue of a player skin on a stepped stone pedestal. At scale 1 every skin pixel is one block: the head is 8x8x8,
 * the body 8x12x4, arms and legs 4x12x4 (3 wide on slim skins), 32 blocks tall. Each surface block is the palette block
 * whose texture colour is closest to the skin there; the inside is cobblestone. It faces the player (north side).
 */
public final class StatueGen {
   public static final String[] POSES = {"stand", "wave"};
   public static final double MIN_SCALE = 0.5;
   public static final double MAX_SCALE = 3.0;
   public static final double[] SCALES = {0.5, 1, 1.5, 2, 3};
   static final String FILLER = "minecraft:cobblestone";
   private final Skin skin;
   private final double scale;
   private final boolean wave;
   private final ColorMatch colors;
   private final int width;
   private final int depth;
   private final int height;
   private final int margin;
   private final int pedestal;
   private final BlockGrid g;
   private final int ox;
   private final int oy;
   private final int oz;

   private StatueGen(Skin skin, double scale, boolean wave, ColorMatch colors) {
      this.skin = skin;
      this.scale = scale;
      this.wave = wave;
      this.colors = colors;
      this.width = this.b(16);
      this.depth = this.b(8);
      this.height = this.b(32);
      this.margin = scale >= 1.5 ? 2 : 1;
      this.pedestal = scale > 1 ? 4 : 3;
      int ring = this.margin + 1;
      this.g = new BlockGrid(this.width + 2 * ring, 1 + this.pedestal + this.height, this.depth + 2 * ring);
      this.ox = ring;
      this.oy = 1 + this.pedestal;
      this.oz = ring;
   }

   /** The pose for a word (null if unknown). */
   public static String resolvePose(String word) {
      if (word == null) {
         return null;
      }

      return switch (word.toLowerCase(Locale.ROOT)) {
         case "stand", "standing", "still", "normal" -> "stand";
         case "wave", "waving", "hello", "hi", "raise", "raised", "salute" -> "wave";
         default -> null;
      };
   }

   /** A scale from 0.5 to 3, rounded to a quarter. */
   public static double clampScale(double scale) {
      double s = Math.max(MIN_SCALE, Math.min(MAX_SCALE, scale));
      return Math.round(s * 4) / 4.0;
   }

   /** Size of the figure without the pedestal: {width, height, depth} in blocks. */
   public static int[] figureSize(double scale) {
      return new int[]{(int)Math.floor(16 * scale + 0.5), (int)Math.floor(32 * scale + 0.5), (int)Math.floor(8 * scale + 0.5)};
   }

   public static String scaleText(double scale) {
      return scale == Math.floor(scale) ? String.valueOf((int)scale) : String.valueOf(scale);
   }

   /**
    * Make the statue.
    *
    * @param name the skin's name, for the design's name
    * @param palette natural, terracotta, wool, concrete or all
    * @param colors texture colours of blocks
    */
   public static GenResult generate(Skin skin, String name, double scale, String palette, String pose, boolean dither, ColorSource colors) {
      double s = clampScale(scale);
      String pal = StatuePalettes.resolve(palette) == null ? "natural" : StatuePalettes.resolve(palette);
      ColorMatch match = new ColorMatch(StatuePalettes.blocks(pal), colors, dither);
      if (match.size() == 0) {
         throw new IllegalStateException("couldn't read the colours of any block in the " + pal + " palette");
      }

      boolean wave = "wave".equals(resolvePose(pose));
      StatueGen gen = new StatueGen(skin, s, wave, match);
      gen.pedestal();
      gen.figure();
      Finish.apply(gen.g, 1, FILLER);
      String safe = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]+", "_");
      return new GenResult(gen.g, 1, "statue-" + safe, "statue of " + name + ", scale " + scaleText(s) + " (" + gen.height + " tall), " + pal + " palette, "
         + (wave ? "waving" : "standing") + (dither ? ", dithered" : "") + (skin.slim ? ", slim arms" : ""));
   }

   private int b(double px) {
      return (int)Math.floor(px * this.scale + 0.5);
   }

   // ---------------------------------------------------------------- pedestal

   private void pedestal() {
      int ring = this.margin + 1;
      int x0 = this.ox - ring;
      int x1 = this.ox + this.width + ring - 1;
      int z0 = this.oz - ring;
      int z1 = this.oz + this.depth + ring - 1;
      for (int x = x0; x <= x1; x++) {
         for (int z = z0; z <= z1; z++) {
            this.g.set(x, 0, z, FILLER);
            String inward = this.inward(x, z, x0, x1, z0, z1);
            // Base: a step all round.
            this.g.set(x, 1, z, inward == null ? "minecraft:stone_bricks" : Mat.STONE_BRICKS.stairs(inward, false));
            // Cap: an overhanging moulding.
            this.g.set(x, this.pedestal, z, inward == null ? "minecraft:smooth_stone" : Mat.STONE_BRICKS.stairs(inward, true));
            // Die: one block in from the edge.
            boolean die = x > x0 && x < x1 && z > z0 && z < z1;
            for (int y = 2; y < this.pedestal; y++) {
               if (die) {
                  boolean corner = (x == x0 + 1 || x == x1 - 1) && (z == z0 + 1 || z == z1 - 1);
                  this.g.set(x, y, z, corner ? "minecraft:stone_bricks" : "minecraft:polished_andesite");
               }
            }
         }
      }
   }

   /** For a cell on the outer ring, the way into the middle (stairs face it); null inside. */
   private String inward(int x, int z, int x0, int x1, int z0, int z1) {
      if (z == z0) {
         return "south";
      } else if (z == z1) {
         return "north";
      } else if (x == x0) {
         return "east";
      } else {
         return x == x1 ? "west" : null;
      }
   }

   // ---------------------------------------------------------------- figure

   private void figure() {
      boolean slim = this.skin.slim;
      // Pixel boxes, the player's right toward +x (on your left as you face the statue).
      this.part(Skin.Part.HEAD, this.b(4), this.b(12), this.b(24), this.b(32), 0, this.b(8), false);
      this.part(Skin.Part.BODY, this.b(4), this.b(12), this.b(12), this.b(24), this.b(2), this.b(6), false);
      int legX0 = this.b(8);
      int legX1 = this.b(12);
      this.part(Skin.Part.RIGHT_LEG, legX0, legX1, 0, this.b(12), this.b(2), this.b(6), false);
      this.part(Skin.Part.LEFT_LEG, this.width - legX1, this.width - legX0, 0, this.b(12), this.b(2), this.b(6), false);
      int armX0 = this.b(12);
      int armX1 = Math.max(armX0 + 1, this.b(slim ? 15 : 16));
      if (this.wave) {
         this.part(Skin.Part.RIGHT_ARM, armX0, armX1, this.b(20), this.b(32), this.b(2), this.b(6), true);
      } else {
         this.part(Skin.Part.RIGHT_ARM, armX0, armX1, this.b(12), this.b(24), this.b(2), this.b(6), false);
      }

      this.part(Skin.Part.LEFT_ARM, this.width - armX1, this.width - armX0, this.b(12), this.b(24), this.b(2), this.b(6), false);
   }

   /** Fill a part's box (block coordinates relative to the figure); {@code raised}: turned upside down (arm up). */
   private void part(Skin.Part part, int x0, int x1, int y0, int y1, int z0, int z1, boolean raised) {
      int bw = x1 - x0;
      int bh = y1 - y0;
      int bd = z1 - z0;
      if (bw <= 0 || bh <= 0 || bd <= 0) {
         return;
      }

      for (int x = x0; x < x1; x++) {
         for (int y = y0; y < y1; y++) {
            for (int z = z0; z < z1; z++) {
               int lx = x - x0;
               int ly = y - y0;
               int lz = z - z0;
               if (raised) {
                  lx = bw - 1 - lx;
                  ly = bh - 1 - ly;
               }

               String state = this.surface(part, lx, ly, lz, bw, bh, bd, x, y, z);
               this.g.set(this.ox + x, this.oy + y, this.oz + z, state == null ? FILLER : state);
            }
         }
      }
   }

   /** The block for a cell of a part, or null inside it. */
   private String surface(Skin.Part part, int lx, int ly, int lz, int bw, int bh, int bd, int x, int y, int z) {
      Skin.Face face;
      int bi;
      int bj;
      int cols;
      int rows;
      int u;
      int v;
      if (lz == 0) {
         face = Skin.Face.FRONT;
         bi = bw - 1 - lx;
         bj = bh - 1 - ly;
         cols = bw;
         rows = bh;
         u = x;
         v = y;
      } else if (lx == bw - 1) {
         face = Skin.Face.RIGHT;
         bi = bd - 1 - lz;
         bj = bh - 1 - ly;
         cols = bd;
         rows = bh;
         u = z;
         v = y;
      } else if (lx == 0) {
         face = Skin.Face.LEFT;
         bi = lz;
         bj = bh - 1 - ly;
         cols = bd;
         rows = bh;
         u = z;
         v = y;
      } else if (ly == bh - 1) {
         face = Skin.Face.TOP;
         bi = bw - 1 - lx;
         bj = bd - 1 - lz;
         cols = bw;
         rows = bd;
         u = x;
         v = z;
      } else if (lz == bd - 1) {
         face = Skin.Face.BACK;
         bi = lx;
         bj = bh - 1 - ly;
         cols = bw;
         rows = bh;
         u = x;
         v = y;
      } else if (ly == 0) {
         face = Skin.Face.BOTTOM;
         bi = bw - 1 - lx;
         bj = bd - 1 - lz;
         cols = bw;
         rows = bd;
         u = x;
         v = z;
      } else {
         return null;
      }

      int rgb = this.sample(part, face, bi, bj, cols, rows);
      return this.colors.pick(rgb, u, v);
   }

   /** The skin colour over block (bi, bj) of a face that is cols x rows blocks: one pixel, or the average of several. */
   private int sample(Skin.Part part, Skin.Face face, int bi, int bj, int cols, int rows) {
      int[] size = this.skin.faceSize(part, face);
      int fw = size[0];
      int fh = size[1];
      int i0 = (int)Math.floor(bi * (double)fw / cols + 1.0E-9);
      int i1 = Math.max(i0 + 1, (int)Math.ceil((bi + 1) * (double)fw / cols - 1.0E-9));
      int j0 = (int)Math.floor(bj * (double)fh / rows + 1.0E-9);
      int j1 = Math.max(j0 + 1, (int)Math.ceil((bj + 1) * (double)fh / rows - 1.0E-9));
      if (i1 - i0 <= 1 && j1 - j0 <= 1) {
         int i = Math.min(fw - 1, (int)((bi + 0.5) * fw / cols));
         int j = Math.min(fh - 1, (int)((bj + 0.5) * fh / rows));
         return this.skin.color(part, face, i, j) & 0xFFFFFF;
      }

      i1 = Math.min(fw, i1);
      j1 = Math.min(fh, j1);
      int[] px = new int[Math.max(1, (i1 - i0) * (j1 - j0))];
      int n = 0;
      for (int j = j0; j < j1; j++) {
         for (int i = i0; i < i1; i++) {
            px[n++] = this.skin.color(part, face, i, j);
         }
      }

      int avg = Textures.average(px);
      return avg < 0 ? 0x808080 : avg;
   }
}

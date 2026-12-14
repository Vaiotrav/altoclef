package adris.altoclef.design.gen;

import java.util.Locale;

/**
 * Masonry styles shared by walls, towers and castles: weighted, patchy palettes for the faces (a heavier, mossier base
 * fading into cleaner upper courses), recessed panels, trims, paving, roofs and the cheap filler hidden inside.
 */
public final class Style {
   public static final String[] NAMES = {"stone", "sand", "deepslate", "overgrown"};
   public final String name;
   /** Outer faces, bottom to top. */
   public final Palette.Banded face;
   /** Recessed panels: rougher stone. */
   public final Palette infill;
   /** Piers, corbels and corners: dressed stone. */
   public final Palette dressed;
   /** Stairs and slabs of caps, corbels and mouldings. */
   public final Palette trim;
   /** The flush band of the string course. */
   public final Mat band;
   /** Pilaster capitals and other accents. */
   public final Mat capital;
   /** Walkway and floor paving. */
   public final Palette floor;
   /** Tower roofs. */
   public final Mat roof;
   /** The layer below ground. */
   public final String foundation;
   /** Blocks nobody can see. */
   public final String filler = "minecraft:cobblestone";
   public final boolean overgrown;

   private Style(String name, Palette.Banded face, Palette infill, Palette dressed, Palette trim, Mat band, Mat capital, Palette floor, Mat roof,
      String foundation, boolean overgrown) {
      this.name = name;
      this.face = face;
      this.infill = infill;
      this.dressed = dressed;
      this.trim = trim;
      this.band = band;
      this.capital = capital;
      this.floor = floor;
      this.roof = roof;
      this.foundation = foundation;
      this.overgrown = overgrown;
   }

   /** The style for a name (null if unknown). */
   public static String resolve(String word) {
      if (word == null) {
         return null;
      }

      return switch (word.toLowerCase(Locale.ROOT)) {
         case "stone", "stonebrick", "stone_bricks", "brick", "bricks", "grey", "gray" -> "stone";
         case "sand", "sandstone", "desert" -> "sand";
         case "deepslate", "dark", "slate" -> "deepslate";
         case "overgrown", "mossy", "moss", "ruin", "ruined", "old" -> "overgrown";
         default -> null;
      };
   }

   public static Style of(String name, long seed) {
      long s = Rng.mix(seed ^ 0x51A7E5L);
      double patch = 4.5;
      double clump = 1.7;
      return switch (name) {
         case "sand" -> new Style(
            "sand",
            new Palette.Banded(
               s,
               new Palette(s + 1, patch, clump, Mat.SANDSTONE, 50, Mat.SMOOTH_SANDSTONE, 25, Mat.CUT_SANDSTONE, 25),
               new Palette(s + 2, patch, clump, Mat.CUT_SANDSTONE, 50, Mat.SANDSTONE, 28, Mat.SMOOTH_SANDSTONE, 22),
               new Palette(s + 3, patch, clump, Mat.CUT_SANDSTONE, 45, Mat.SMOOTH_SANDSTONE, 35, Mat.SANDSTONE, 20)
            ),
            new Palette(s + 4, 3, 1.2, Mat.SANDSTONE, 70, Mat.SMOOTH_SANDSTONE, 30),
            new Palette(s + 7, patch, 1.2, Mat.CUT_SANDSTONE, 65, Mat.SMOOTH_SANDSTONE, 35),
            new Palette(s + 5, patch, 1.0, Mat.SMOOTH_SANDSTONE, 65, Mat.SANDSTONE, 35),
            Mat.SMOOTH_SANDSTONE,
            Mat.CHISELED_SANDSTONE,
            new Palette(s + 6, 3, 1.0, Mat.SMOOTH_SANDSTONE, 60, Mat.CUT_SANDSTONE, 40),
            Mat.POLISHED_GRANITE,
            "minecraft:sandstone",
            false
         );
         case "deepslate" -> new Style(
            "deepslate",
            new Palette.Banded(
               s,
               new Palette(s + 1, patch, clump, Mat.COBBLED_DEEPSLATE, 42, Mat.DEEPSLATE_BRICKS, 28, Mat.CRACKED_DEEPSLATE_BRICKS, 15, Mat.DEEPSLATE_TILES, 15),
               new Palette(s + 2, patch, clump, Mat.DEEPSLATE_BRICKS, 55, Mat.CRACKED_DEEPSLATE_BRICKS, 20, Mat.DEEPSLATE_TILES, 15, Mat.COBBLED_DEEPSLATE, 10),
               new Palette(s + 3, patch, clump, Mat.DEEPSLATE_BRICKS, 50, Mat.DEEPSLATE_TILES, 25, Mat.CRACKED_DEEPSLATE_BRICKS, 15, Mat.CRACKED_DEEPSLATE_TILES, 10)
            ),
            new Palette(s + 4, 3, 1.2, Mat.COBBLED_DEEPSLATE, 55, Mat.DEEPSLATE_TILES, 25, Mat.CRACKED_DEEPSLATE_TILES, 20),
            new Palette(s + 7, patch, 1.2, Mat.DEEPSLATE_BRICKS, 60, Mat.POLISHED_DEEPSLATE, 25, Mat.CRACKED_DEEPSLATE_BRICKS, 15),
            new Palette(s + 5, patch, 1.0, Mat.POLISHED_DEEPSLATE, 55, Mat.DEEPSLATE_BRICKS, 45),
            Mat.POLISHED_DEEPSLATE,
            Mat.CHISELED_DEEPSLATE,
            new Palette(s + 6, 3, 1.0, Mat.POLISHED_DEEPSLATE, 55, Mat.DEEPSLATE_TILES, 45),
            Mat.DEEPSLATE_TILES,
            "minecraft:cobbled_deepslate",
            false
         );
         case "overgrown" -> new Style(
            "overgrown",
            new Palette.Banded(
               s,
               new Palette(s + 1, patch, 2.0, Mat.MOSSY_COBBLESTONE, 30, Mat.MOSSY_STONE_BRICKS, 28, Mat.COBBLESTONE, 12, Mat.CRACKED_STONE_BRICKS, 12, Mat.STONE_BRICKS, 10,
                  Mat.ANDESITE, 8),
               new Palette(s + 2, patch, 2.0, Mat.MOSSY_STONE_BRICKS, 32, Mat.STONE_BRICKS, 25, Mat.CRACKED_STONE_BRICKS, 22, Mat.MOSSY_COBBLESTONE, 10, Mat.ANDESITE, 6,
                  Mat.COBBLESTONE, 5),
               new Palette(s + 3, patch, 2.0, Mat.STONE_BRICKS, 30, Mat.CRACKED_STONE_BRICKS, 28, Mat.MOSSY_STONE_BRICKS, 25, Mat.MOSSY_COBBLESTONE, 10, Mat.ANDESITE, 7)
            ),
            new Palette(s + 4, 3, 1.4, Mat.MOSSY_COBBLESTONE, 40, Mat.COBBLESTONE, 25, Mat.MOSSY_STONE_BRICKS, 20, Mat.ANDESITE, 15),
            new Palette(s + 7, patch, 1.6, Mat.MOSSY_STONE_BRICKS, 45, Mat.CRACKED_STONE_BRICKS, 30, Mat.STONE_BRICKS, 25),
            new Palette(s + 5, patch, 1.4, Mat.MOSSY_STONE_BRICKS, 50, Mat.STONE_BRICKS, 50),
            Mat.ANDESITE,
            Mat.CHISELED_STONE_BRICKS,
            new Palette(s + 6, 3, 1.4, Mat.MOSSY_COBBLESTONE, 40, Mat.MOSSY_STONE_BRICKS, 30, Mat.COBBLESTONE, 30),
            Mat.planks("dark_oak"),
            "minecraft:mossy_cobblestone",
            true
         );
         default -> new Style(
            "stone",
            new Palette.Banded(
               s,
               new Palette(s + 1, patch, clump, Mat.COBBLESTONE, 24, Mat.STONE_BRICKS, 20, Mat.ANDESITE, 16, Mat.MOSSY_COBBLESTONE, 15, Mat.MOSSY_STONE_BRICKS, 10,
                  Mat.STONE, 8, Mat.CRACKED_STONE_BRICKS, 7),
               new Palette(s + 2, patch, clump, Mat.STONE_BRICKS, 46, Mat.CRACKED_STONE_BRICKS, 16, Mat.ANDESITE, 10, Mat.COBBLESTONE, 10, Mat.MOSSY_STONE_BRICKS, 10,
                  Mat.STONE, 8),
               new Palette(s + 3, patch, clump, Mat.STONE_BRICKS, 56, Mat.CRACKED_STONE_BRICKS, 18, Mat.STONE, 10, Mat.ANDESITE, 8, Mat.MOSSY_STONE_BRICKS, 8)
            ),
            new Palette(s + 4, 3, 1.2, Mat.COBBLESTONE, 30, Mat.ANDESITE, 26, Mat.STONE, 16, Mat.MOSSY_COBBLESTONE, 16, Mat.STONE_BRICKS, 12),
            new Palette(s + 7, patch, 1.2, Mat.STONE_BRICKS, 72, Mat.CRACKED_STONE_BRICKS, 18, Mat.MOSSY_STONE_BRICKS, 10),
            new Palette(s + 5, patch, 1.0, Mat.STONE_BRICKS, 80, Mat.MOSSY_STONE_BRICKS, 20),
            Mat.POLISHED_ANDESITE,
            Mat.CHISELED_STONE_BRICKS,
            new Palette(s + 6, 3, 1.0, Mat.POLISHED_ANDESITE, 45, Mat.STONE_BRICKS, 40, Mat.STONE, 15),
            Mat.planks("spruce"),
            "minecraft:cobblestone",
            false
         );
      };
   }
}

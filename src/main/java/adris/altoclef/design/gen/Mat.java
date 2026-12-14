package adris.altoclef.design.gen;

/**
 * A building material and its shaped pieces: the full block, stairs, slab and wall (or fence). A material without its
 * own piece borrows the nearest one (cracked stone bricks use stone brick stairs). Every material here is one AltoClef
 * can gather or craft by itself.
 */
public record Mat(String full, String stairs, String slab, String wall) {
   public static final Mat STONE_BRICKS = new Mat("stone_bricks", "stone_brick_stairs", "stone_brick_slab", "stone_brick_wall");
   public static final Mat MOSSY_STONE_BRICKS = new Mat("mossy_stone_bricks", "mossy_stone_brick_stairs", "mossy_stone_brick_slab", "mossy_stone_brick_wall");
   public static final Mat CRACKED_STONE_BRICKS = new Mat("cracked_stone_bricks", "stone_brick_stairs", "stone_brick_slab", "stone_brick_wall");
   public static final Mat CHISELED_STONE_BRICKS = new Mat("chiseled_stone_bricks", "stone_brick_stairs", "stone_brick_slab", "stone_brick_wall");
   public static final Mat COBBLESTONE = new Mat("cobblestone", "cobblestone_stairs", "cobblestone_slab", "cobblestone_wall");
   public static final Mat MOSSY_COBBLESTONE = new Mat("mossy_cobblestone", "mossy_cobblestone_stairs", "mossy_cobblestone_slab", "mossy_cobblestone_wall");
   public static final Mat ANDESITE = new Mat("andesite", "andesite_stairs", "andesite_slab", "andesite_wall");
   public static final Mat POLISHED_ANDESITE = new Mat("polished_andesite", "polished_andesite_stairs", "polished_andesite_slab", "andesite_wall");
   public static final Mat STONE = new Mat("stone", "stone_stairs", "stone_slab", "stone_brick_wall");
   public static final Mat SMOOTH_STONE = new Mat("smooth_stone", "stone_stairs", "smooth_stone_slab", "stone_brick_wall");
   public static final Mat SANDSTONE = new Mat("sandstone", "sandstone_stairs", "sandstone_slab", "sandstone_wall");
   public static final Mat SMOOTH_SANDSTONE = new Mat("smooth_sandstone", "smooth_sandstone_stairs", "smooth_sandstone_slab", "sandstone_wall");
   public static final Mat CUT_SANDSTONE = new Mat("cut_sandstone", "sandstone_stairs", "cut_sandstone_slab", "sandstone_wall");
   public static final Mat CHISELED_SANDSTONE = new Mat("chiseled_sandstone", "sandstone_stairs", "sandstone_slab", "sandstone_wall");
   public static final Mat COBBLED_DEEPSLATE = new Mat("cobbled_deepslate", "cobbled_deepslate_stairs", "cobbled_deepslate_slab", "cobbled_deepslate_wall");
   public static final Mat POLISHED_DEEPSLATE = new Mat("polished_deepslate", "polished_deepslate_stairs", "polished_deepslate_slab", "polished_deepslate_wall");
   public static final Mat DEEPSLATE_BRICKS = new Mat("deepslate_bricks", "deepslate_brick_stairs", "deepslate_brick_slab", "deepslate_brick_wall");
   public static final Mat CRACKED_DEEPSLATE_BRICKS = new Mat("cracked_deepslate_bricks", "deepslate_brick_stairs", "deepslate_brick_slab", "deepslate_brick_wall");
   public static final Mat DEEPSLATE_TILES = new Mat("deepslate_tiles", "deepslate_tile_stairs", "deepslate_tile_slab", "deepslate_tile_wall");
   public static final Mat CRACKED_DEEPSLATE_TILES = new Mat("cracked_deepslate_tiles", "deepslate_tile_stairs", "deepslate_tile_slab", "deepslate_tile_wall");
   public static final Mat CHISELED_DEEPSLATE = new Mat("chiseled_deepslate", "polished_deepslate_stairs", "polished_deepslate_slab", "polished_deepslate_wall");
   public static final Mat BRICKS = new Mat("bricks", "brick_stairs", "brick_slab", "brick_wall");
   public static final Mat GRANITE = new Mat("granite", "granite_stairs", "granite_slab", "granite_wall");
   public static final Mat POLISHED_GRANITE = new Mat("polished_granite", "polished_granite_stairs", "polished_granite_slab", "granite_wall");

   /** Planks of a wood ("oak", "spruce", ...), with that wood's stairs, slab and fence. */
   public static Mat planks(String wood) {
      return new Mat(wood + "_planks", wood + "_stairs", wood + "_slab", wood + "_fence");
   }

   private static String ns(String id) {
      return "minecraft:" + id;
   }

   /** The full block. */
   public String block() {
      return ns(this.full);
   }

   /**
    * Stairs whose tall back faces {@code facing} (the way you walk up them). {@code top}: upside down (flat on top,
    * notched underneath), for eaves, corbels and mouldings.
    */
   public String stairs(String facing, boolean top) {
      return ns(this.stairs) + "[facing=" + facing + ",half=" + (top ? "top" : "bottom") + "]";
   }

   /** A slab in the lower ({@code top} false) or upper half. */
   public String slab(boolean top) {
      return ns(this.slab) + "[type=" + (top ? "top" : "bottom") + "]";
   }

   /** The wall (or fence) post; connections are made by the game. */
   public String wall() {
      return ns(this.wall);
   }
}

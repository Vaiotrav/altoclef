package adris.altoclef.design;

import java.util.Map;

/** Block ids renamed in later Minecraft versions, so designs saved by older versions read as today's blocks. */
public final class BlockRenames {
   /** Old id -> current id. Only ids the game no longer has, so renaming them is always right. */
   public static final Map<String, String> RENAMED = Map.of(
      "minecraft:grass", "minecraft:short_grass",
      "minecraft:chain", "minecraft:iron_chain",
      "minecraft:grass_path", "minecraft:dirt_path",
      "minecraft:sign", "minecraft:oak_sign",
      "minecraft:wall_sign", "minecraft:oak_wall_sign"
   );
   /** In 1.13 data (what old numeric-id files convert to), "stone_slab" was the smooth stone slab. */
   public static final Map<String, String> FROM_1_13 = Map.of("minecraft:stone_slab", "minecraft:smooth_stone_slab");

   private BlockRenames() {
   }

   public static String modern(String blockId) {
      return RENAMED.getOrDefault(blockId, blockId);
   }

   public static BlockStateString modern(BlockStateString s) {
      String to = RENAMED.get(s.block());
      return to == null ? s : s.withBlock(to);
   }

   /** A state converted from a pre-1.13 numeric id, with the renames since 1.13 applied. */
   public static BlockStateString from113(BlockStateString s) {
      String to = FROM_1_13.get(s.block());
      return modern(to == null ? s : s.withBlock(to));
   }
}

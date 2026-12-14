package adris.altoclef.design;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What placing one block state costs in items: doors and beds count once (the other half comes with them), double
 * slabs count two slabs, candles/pickles/eggs/snow layers/petals count their number, waterlogged blocks need a water
 * placement, wall torches/signs/banners/heads are the normal item, crops are their seeds, potted plants are a flower
 * pot plus the plant. Blocks no survival player can get (bedrock, spawners, command blocks, barriers, light, ...) are
 * reported as unobtainable. Pure Java: whether an item exists is asked through a predicate.
 */
public final class BlockItems {
   /** Never obtainable in survival (or not as an item). */
   public static final Set<String> UNOBTAINABLE = Set.of(
      "bedrock", "barrier", "light", "spawner", "trial_spawner", "vault", "command_block", "chain_command_block", "repeating_command_block",
      "structure_block", "jigsaw", "end_portal", "end_portal_frame", "end_gateway", "nether_portal", "reinforced_deepslate", "budding_amethyst",
      "petrified_oak_slab", "frosted_ice", "fire", "soul_fire", "player_head", "player_wall_head", "chorus_plant", "frogspawn", "test_block",
      "test_instance_block"
   );
   /** Not placed on their own: part of another block, or a technical block. */
   private static final Set<String> NOTHING = Set.of("air", "cave_air", "void_air", "structure_void", "moving_piston", "piston_head");
   private static final Map<String, String> ITEM_FOR_BLOCK = Map.ofEntries(
      Map.entry("wall_torch", "torch"),
      Map.entry("soul_wall_torch", "soul_torch"),
      Map.entry("redstone_wall_torch", "redstone_torch"),
      Map.entry("copper_wall_torch", "copper_torch"),
      Map.entry("redstone_wire", "redstone"),
      Map.entry("tripwire", "string"),
      Map.entry("carrots", "carrot"),
      Map.entry("potatoes", "potato"),
      Map.entry("beetroots", "beetroot_seeds"),
      Map.entry("wheat", "wheat_seeds"),
      Map.entry("melon_stem", "melon_seeds"),
      Map.entry("attached_melon_stem", "melon_seeds"),
      Map.entry("pumpkin_stem", "pumpkin_seeds"),
      Map.entry("attached_pumpkin_stem", "pumpkin_seeds"),
      Map.entry("torchflower_crop", "torchflower_seeds"),
      Map.entry("pitcher_crop", "pitcher_pod"),
      Map.entry("sweet_berry_bush", "sweet_berries"),
      Map.entry("cocoa", "cocoa_beans"),
      Map.entry("cave_vines", "glow_berries"),
      Map.entry("cave_vines_plant", "glow_berries"),
      Map.entry("kelp_plant", "kelp"),
      Map.entry("tall_seagrass", "seagrass"),
      Map.entry("twisting_vines_plant", "twisting_vines"),
      Map.entry("weeping_vines_plant", "weeping_vines"),
      Map.entry("big_dripleaf_stem", "big_dripleaf"),
      Map.entry("bamboo_sapling", "bamboo"),
      Map.entry("powder_snow", "powder_snow_bucket"),
      Map.entry("water_cauldron", "cauldron"),
      Map.entry("lava_cauldron", "cauldron"),
      Map.entry("powder_snow_cauldron", "cauldron"),
      Map.entry("farmland", "dirt"),
      Map.entry("dirt_path", "dirt")
   );
   private static final Pattern WALL_VARIANT = Pattern.compile("(.*)_wall_(sign|hanging_sign|banner|head|skull|fan)");

   private BlockItems() {
   }

   /** One cell's cost. {@code unobtainable} is the block id when nothing can be placed; {@code skip} for cells that cost nothing. */
   public record Cost(Map<String, Integer> items, int water, int lava, String unobtainable, boolean skip) {
      public static final Cost NOTHING = new Cost(Map.of(), 0, 0, null, true);

      static Cost unobtainable(String block) {
         return new Cost(Map.of(), 0, 0, block, false);
      }
   }

   /** Remove the namespace: {@code minecraft:stone} -> {@code stone}. */
   public static String path(String id) {
      int i = id.indexOf(':');
      return i >= 0 ? id.substring(i + 1) : id;
   }

   /** True for blocks no survival player can obtain ({@code infested_*} included). */
   public static boolean isUnobtainable(String blockId) {
      String p = path(blockId);
      return blockId.startsWith("minecraft:") && (UNOBTAINABLE.contains(p) || p.startsWith("infested_"));
   }

   /**
    * The cell's cost.
    *
    * @param itemExists whether a namespaced item id exists (e.g. {@code minecraft:oak_door})
    */
   public static Cost cost(BlockStateString s, Predicate<String> itemExists) {
      String block = s.block();
      String p = s.path();
      boolean vanilla = block.startsWith("minecraft:");
      if (vanilla && NOTHING.contains(p)) {
         return Cost.NOTHING;
      }

      if (vanilla && (p.equals("water") || p.equals("bubble_column"))) {
         return isSource(s) ? new Cost(Map.of(), 1, 0, null, false) : Cost.NOTHING;
      }

      if (vanilla && p.equals("lava")) {
         return isSource(s) ? new Cost(Map.of(), 0, 1, null, false) : Cost.NOTHING;
      }

      if (isSecondHalf(s)) {
         return Cost.NOTHING;
      }

      if (isUnobtainable(block)) {
         return Cost.unobtainable(block);
      }

      Map<String, Integer> items = new LinkedHashMap<>();
      if (vanilla && p.startsWith("potted_")) {
         if (!itemExists.test("minecraft:flower_pot")) {
            return Cost.unobtainable(block);
         }

         items.put("minecraft:flower_pot", 1);
         String plant = p.substring("potted_".length());
         plant = switch (plant) {
            case "azalea_bush" -> "azalea";
            case "flowering_azalea_bush" -> "flowering_azalea";
            default -> plant;
         };
         if (itemExists.test("minecraft:" + plant)) {
            items.put("minecraft:" + plant, 1);
         }
      } else if (vanilla && p.endsWith("candle_cake")) {
         items.put("minecraft:cake", 1);
         String candle = p.equals("candle_cake") ? "candle" : p.substring(0, p.length() - "_cake".length());
         if (itemExists.test("minecraft:" + candle)) {
            items.put("minecraft:" + candle, 1);
         }
      } else {
         String item = vanilla ? "minecraft:" + itemPathFor(p) : block;
         if (!itemExists.test(item)) {
            return Cost.unobtainable(block);
         }

         items.put(item, countOf(s));
      }

      int water = "true".equals(s.get("waterlogged")) ? 1 : 0;
      return new Cost(items, water, 0, null, false);
   }

   /** The item that places a vanilla block (by path). */
   static String itemPathFor(String p) {
      String mapped = ITEM_FOR_BLOCK.get(p);
      if (mapped != null) {
         return mapped;
      }

      Matcher m = WALL_VARIANT.matcher(p);
      if (m.matches()) {
         return m.group(1) + "_" + m.group(2);
      }

      return p;
   }

   /** Items one placement-cell uses: 2 for a double slab, the count for candles, pickles, eggs, snow layers, petals. */
   static int countOf(BlockStateString s) {
      if ("double".equals(s.get("type")) && s.path().endsWith("_slab")) {
         return 2;
      }

      for (String prop : new String[]{"candles", "pickles", "eggs", "layers", "flower_amount", "segment_amount"}) {
         String v = s.get(prop);
         if (v != null) {
            try {
               return Math.max(1, Integer.parseInt(v));
            } catch (NumberFormatException ignored) {
               return 1;
            }
         }
      }

      return 1;
   }

   /** The half of a two-block thing that appears by itself: a door's or tall plant's upper half, a bed's head. */
   public static boolean isSecondHalf(BlockStateString s) {
      return "upper".equals(s.get("half")) || "head".equals(s.get("part")) && s.path().endsWith("_bed");
   }

   /** A fluid source (level 0), as opposed to flowing fluid. */
   public static boolean isSource(BlockStateString s) {
      String level = s.get("level");
      return level == null || level.equals("0");
   }
}

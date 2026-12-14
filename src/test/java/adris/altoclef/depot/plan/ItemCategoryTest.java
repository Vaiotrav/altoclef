package adris.altoclef.depot.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ItemCategoryTest {
   private static ItemCategory block(String id) {
      return ItemCategory.of(id, true, false, false);
   }

   private static ItemCategory item(String id) {
      return ItemCategory.of(id, false, false, false);
   }

   @Test
   void oresAndIngots() {
      assertEquals(ItemCategory.ORES, block("iron_ore"));
      assertEquals(ItemCategory.ORES, block("deepslate_diamond_ore"));
      assertEquals(ItemCategory.ORES, item("raw_iron"));
      assertEquals(ItemCategory.ORES, block("raw_gold_block"));
      assertEquals(ItemCategory.ORES, item("copper_ingot"));
      assertEquals(ItemCategory.ORES, item("gold_nugget"));
      assertEquals(ItemCategory.ORES, item("diamond"));
      assertEquals(ItemCategory.ORES, item("minecraft:coal"));
      assertEquals(ItemCategory.ORES, block("redstone_ore"));
   }

   @Test
   void buildingAndWood() {
      assertEquals(ItemCategory.BUILDING, block("cobblestone"));
      assertEquals(ItemCategory.BUILDING, block("stone_brick_stairs"));
      assertEquals(ItemCategory.BUILDING, block("white_wool"));
      assertEquals(ItemCategory.BUILDING, item("brick"));
      assertEquals(ItemCategory.WOOD, block("oak_log"));
      assertEquals(ItemCategory.WOOD, block("stripped_spruce_log"));
      assertEquals(ItemCategory.WOOD, block("dark_oak_planks"));
      assertEquals(ItemCategory.WOOD, block("pale_oak_trapdoor"));
      assertEquals(ItemCategory.WOOD, block("dark_oak_stairs"));
      assertEquals(ItemCategory.WOOD, item("stick"));
      assertEquals(ItemCategory.WOOD, item("cherry_boat"));
      assertEquals(ItemCategory.WOOD, block("birch_leaves"));
   }

   @Test
   void foodGearDropsRedstoneMisc() {
      assertEquals(ItemCategory.FOOD, ItemCategory.of("cooked_beef", false, true, false));
      assertEquals(ItemCategory.FOOD, item("wheat"));
      assertEquals(ItemCategory.FOOD, block("pumpkin"));
      assertEquals(ItemCategory.MOB_DROPS, ItemCategory.of("rotten_flesh", false, true, false));
      assertEquals(ItemCategory.MOB_DROPS, item("gunpowder"));
      assertEquals(ItemCategory.MOB_DROPS, block("creeper_head"));
      assertEquals(ItemCategory.GEAR, ItemCategory.of("diamond_pickaxe", false, false, true));
      assertEquals(ItemCategory.GEAR, item("iron_chestplate"));
      assertEquals(ItemCategory.GEAR, item("water_bucket"));
      assertEquals(ItemCategory.GEAR, item("iron_horse_armor"));
      assertEquals(ItemCategory.REDSTONE, block("hopper"));
      assertEquals(ItemCategory.REDSTONE, block("oak_button"));
      assertEquals(ItemCategory.REDSTONE, block("heavy_weighted_pressure_plate"));
      assertEquals(ItemCategory.REDSTONE, item("redstone"));
      assertEquals(ItemCategory.MISC, block("torch"));
      assertEquals(ItemCategory.MISC, block("chest"));
      assertEquals(ItemCategory.MISC, block("red_bed"));
      assertEquals(ItemCategory.MISC, item("paper"));
      assertEquals(ItemCategory.MISC, item("potion"));
   }

   @Test
   void parseNames() {
      assertEquals(ItemCategory.ORES, ItemCategory.parse("ores"));
      assertEquals(ItemCategory.MOB_DROPS, ItemCategory.parse("mob drops"));
      assertEquals(ItemCategory.GEAR, ItemCategory.parse("tools"));
      assertEquals(ItemCategory.BUILDING, ItemCategory.parse("building"));
      assertEquals(null, ItemCategory.parse("nonsense"));
   }
}

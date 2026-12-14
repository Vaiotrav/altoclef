package adris.altoclef.autopilot.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

class TiersAndNamesTest {
   @Test
   void toolKindsAndTiers() {
      assertEquals("pickaxe", Tiers.toolKind("iron_pickaxe"));
      assertEquals("axe", Tiers.toolKind("minecraft:diamond_axe"));
      assertEquals(Tiers.IRON, Tiers.toolTier("iron_pickaxe"));
      assertEquals(Tiers.WOOD, Tiers.toolTier("golden_pickaxe"));
      assertEquals(Tiers.NETHERITE, Tiers.toolTier("netherite_sword"));
      assertNull(Tiers.toolKind("iron_ingot"));
   }

   @Test
   void armor() {
      assertEquals("chest", Tiers.armorSlot("diamond_chestplate"));
      assertEquals(Tiers.IRON, Tiers.armorTier("iron_boots"));
      assertEquals(Tiers.IRON, Tiers.armorTier("turtle_helmet"));
      Map<String, String> worn = Map.of("head", "iron_helmet", "chest", "diamond_chestplate", "legs", "iron_leggings", "feet", "iron_boots");
      assertEquals(Tiers.IRON, Tiers.wornArmorTier(worn));
      assertEquals(1, Tiers.piecesAtLeast(worn, Tiers.DIAMOND));
      assertEquals(Tiers.NONE, Tiers.wornArmorTier(Map.of("head", "diamond_helmet")));
   }

   @Test
   void betterToolsCount() {
      assertTrue(Tiers.toolSatisfied(Map.of("diamond_pickaxe", 1), "iron_pickaxe"));
      assertFalse(Tiers.toolSatisfied(Map.of("stone_pickaxe", 1), "iron_pickaxe"));
      assertFalse(Tiers.toolSatisfied(Map.of("diamond_axe", 1), "iron_pickaxe"));
   }

   @Test
   void namesAndGroups() {
      assertEquals("iron_ingot", ItemNames.bare("minecraft:iron_ingot"));
      assertEquals("minecraft:iron_ingot", ItemNames.full("iron_ingot"));
      assertTrue(ItemNames.matches("bed", "red_bed"));
      assertTrue(ItemNames.matches("planks", "oak_planks"));
      assertTrue(ItemNames.matches("log", "crimson_stem"));
      assertFalse(ItemNames.matches("planks", "oak_log"));
      assertEquals(5, ItemNames.count(Map.of("oak_planks", 3, "birch_planks", 2, "oak_log", 9), "planks"));
      assertEquals("iron pickaxe", ItemNames.pretty("minecraft:iron_pickaxe"));
      assertEquals("Iron Pickaxe", ItemNames.title("iron_pickaxe"));
      assertEquals("an iron pickaxe", ItemNames.withArticle("iron_pickaxe"));
      assertEquals("a stone pickaxe", ItemNames.withArticle("stone_pickaxe"));
   }

   @Test
   void stackSizes() {
      assertEquals(64, ItemNames.stackSize("cobblestone"));
      assertEquals(1, ItemNames.stackSize("iron_pickaxe"));
      assertEquals(16, ItemNames.stackSize("ender_pearl"));
      assertEquals(16, ItemNames.stackSize("oak_sign"));
      assertEquals(3, ItemNames.stacks("cobblestone", 130));
      assertEquals(0, ItemNames.stacks("cobblestone", 0));
   }
}

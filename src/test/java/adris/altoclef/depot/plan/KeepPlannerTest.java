package adris.altoclef.depot.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class KeepPlannerTest {
   private static KeepPlanner.Stack tool(int slot, String id, KeepPlanner.ToolKind kind, int tier, int durability) {
      return new KeepPlanner.Stack(slot, id, 1, kind, tier, durability, 0, false, false);
   }

   private static KeepPlanner.Stack food(int slot, String id, int count, int nutrition, boolean junk) {
      return new KeepPlanner.Stack(slot, id, count, null, 0, 0, nutrition, junk, false);
   }

   private static KeepPlanner.Stack scaffold(int slot, String id, int count) {
      return new KeepPlanner.Stack(slot, id, count, null, 0, 0, 0, false, true);
   }

   @Test
   void defaultKeepList() {
      List<KeepPlanner.Stack> inv = List.of(
         tool(0, "diamond_pickaxe", KeepPlanner.ToolKind.PICKAXE, 5, 1200),
         tool(1, "stone_pickaxe", KeepPlanner.ToolKind.PICKAXE, 2, 100),
         tool(2, "iron_sword", KeepPlanner.ToolKind.SWORD, 3, 200),
         tool(3, "wooden_sword", KeepPlanner.ToolKind.SWORD, 1, 50),
         food(4, "cooked_beef", 10, 8, false),
         food(5, "bread", 12, 5, false),
         food(6, "rotten_flesh", 30, 4, true),
         scaffold(7, "dirt", 20),
         scaffold(8, "cobblestone", 64),
         scaffold(9, "cobblestone", 50),
         KeepPlanner.Stack.item(10, "torch", 40),
         KeepPlanner.Stack.item(11, "iron_ingot", 64)
      );
      Set<Integer> keep = KeepPlanner.keepSlots(inv, KeepPlanner.parse(KeepPlanner.DEFAULT));
      assertTrue(keep.contains(0), "best pickaxe");
      assertFalse(keep.contains(1), "worse pickaxe");
      assertTrue(keep.contains(2), "best sword");
      assertFalse(keep.contains(3));
      assertTrue(keep.contains(4) && keep.contains(5), "16 food = beef + bread");
      assertFalse(keep.contains(6), "junk food");
      assertTrue(keep.contains(8), "most plentiful scaffold kind, biggest stack");
      assertFalse(keep.contains(9), "64 already kept");
      assertFalse(keep.contains(7));
      assertTrue(keep.contains(10), "torches");
      assertFalse(keep.contains(11), "loot goes to the depot");
   }

   @Test
   void parsing() {
      List<KeepPlanner.Rule> rules = KeepPlanner.parse(List.of("food 8", "minecraft:water_bucket 1", "torch", " "));
      assertEquals(3, rules.size());
      assertEquals(new KeepPlanner.Rule("food", 8), rules.get(0));
      assertEquals(new KeepPlanner.Rule("water_bucket", 1), rules.get(1));
      assertEquals(Integer.MAX_VALUE, rules.get(2).count());
   }
}

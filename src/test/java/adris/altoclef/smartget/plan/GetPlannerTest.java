package adris.altoclef.smartget.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class GetPlannerTest {
   static Map<String, Integer> m(Object... kv) {
      Map<String, Integer> map = new LinkedHashMap<>();
      for (int i = 0; i < kv.length; i += 2) {
         map.put((String)kv[i], (Integer)kv[i + 1]);
      }

      return map;
   }

   /** The basics plus the groups the game fills in from the catalogue. */
   static RecipeBook book() {
      return RecipeBook.basics()
         .group("planks", "oak_planks", "spruce_planks", "birch_planks")
         .group("log", "oak_log", "spruce_log", "birch_log")
         .craft("torch", 4, RecipeBook.Station.HAND, "coal", 1, "stick", 1);
   }

   static GetPlanner.Options opts() {
      return new GetPlanner.Options();
   }

   static GetPlanner.Plan plan(Map<String, Integer> goal, Map<String, Integer> inv, Map<String, Integer> depot, GetPlanner.Options o) {
      return GetPlanner.plan(goal, inv, depot, book(), o);
   }

   // ------------------------------------------------------------------ source order

   @Test
   void inventoryFirstNothingElse() {
      GetPlanner.Plan p = plan(m("iron_pickaxe", 1), m("iron_pickaxe", 1), m("iron_pickaxe", 5), opts());
      assertEquals(m("iron_pickaxe", 1), p.fromInventory());
      assertTrue(p.take().isEmpty());
      assertTrue(p.gather().isEmpty());
      assertTrue(p.make().isEmpty());
      assertEquals("already have it", p.describe());
   }

   @Test
   void depotBeforeCrafting() {
      GetPlanner.Plan p = plan(m("iron_pickaxe", 1), m(), m("iron_pickaxe", 1, "iron_ingot", 64, "stick", 64), opts().pickaxe(1));
      assertEquals(m("iron_pickaxe", 1), p.take());
      assertTrue(p.make().isEmpty(), "takes the stored pickaxe instead of crafting one");
      assertTrue(p.gather().isEmpty());
   }

   @Test
   void craftsFromDepotMaterialsBeforeGathering() {
      GetPlanner.Plan p = plan(m("iron_pickaxe", 1), m(), m("iron_ingot", 10, "stick", 10), opts());
      assertEquals(m("iron_ingot", 3, "stick", 2), p.take());
      assertTrue(p.gather().isEmpty(), "nothing to gather: " + p.gather());
      assertEquals(List.of(new GetPlanner.Step(GetPlanner.StepKind.CRAFT, "iron_pickaxe", 1)), p.make());
      assertEquals(0, p.smelts());
   }

   @Test
   void gathersOnlyTheMissingRemainder() {
      // 1 ingot carried, 1 in the depot, 1 raw iron in the depot: smelt that one and mine one more.
      GetPlanner.Plan p = plan(m("iron_ingot", 4), m("iron_ingot", 1), m("iron_ingot", 1, "raw_iron", 1, "coal", 5), opts().pickaxe(2));
      assertEquals(m("iron_ingot", 1), p.fromInventory());
      assertEquals(1, p.take().get("iron_ingot"));
      assertEquals(1, p.take().get("raw_iron"));
      assertEquals(1, p.take().get("coal"));
      assertEquals(m("raw_iron", 1), p.gather());
      assertEquals(2, p.smelts());
   }

   @Test
   void groupsCountEveryMember() {
      // Any mix of planks counts for "planks".
      GetPlanner.Plan p = plan(m("stick", 4), m("oak_planks", 1, "spruce_planks", 1), m(), opts());
      assertEquals(m("planks", 2), p.fromInventory());
      assertTrue(p.gather().isEmpty());
      assertEquals(List.of(new GetPlanner.Step(GetPlanner.StepKind.CRAFT, "stick", 4)), p.make());
   }

   @Test
   void noDepotMeansNoTaking() {
      GetPlanner.Plan p = plan(m("stick", 2), m(), m("stick", 64), opts().depot(false));
      assertTrue(p.take().isEmpty());
      assertEquals(m("log", 1), p.gather());
   }

   // ------------------------------------------------------------------ exact amounts

   @Test
   void sticksFromOneLog() {
      // 2 sticks: one craft of 2 planks (4 sticks); 2 planks: one log (4 planks).
      GetPlanner.Plan p = plan(m("stick", 2), m(), m(), opts());
      assertEquals(m("log", 1), p.gather());
      assertEquals(List.of(new GetPlanner.Step(GetPlanner.StepKind.CRAFT, "planks", 4), new GetPlanner.Step(GetPlanner.StepKind.CRAFT, "stick", 4)),
         p.make());
   }

   @Test
   void leftoversFromOneCraftServeTheNext() {
      // Wooden pickaxe: 3 planks + 2 sticks. Sticks take 2 planks: 5 planks, so 2 logs, not 3.
      GetPlanner.Plan p = plan(m("wooden_pickaxe", 1), m(), m(), opts());
      assertEquals(m("log", 2), p.gather());
   }

   @Test
   void manyIngotsExactRawOreAndCoal() {
      GetPlanner.Plan p = plan(m("iron_ingot", 17), m(), m(), opts().pickaxe(2));
      assertEquals(17, p.gather().get("raw_iron"));
      assertEquals(3, p.gather().get("coal"), "17 smelts: 3 coal (8 each)");
      assertEquals(17, p.smelts());
   }

   @Test
   void bufferIsAddedToGatheringOnly() {
      GetPlanner.Plan p = plan(m("iron_ingot", 3), m(), m("coal", 1), opts().pickaxe(2).buffer(2));
      assertEquals(m("coal", 1), p.take(), "the buffer never changes what is taken");
      assertEquals(m("raw_iron", 5), p.gather(), "3 exact + 2 buffer");
      assertEquals(m("raw_iron", 3), p.exactGather());
   }

   @Test
   void fuelIsSharedAcrossSmelts() {
      // Ingots for a pickaxe and torches' coal: the coal for torches is an ingredient, the smelt's coal is fuel.
      GetPlanner.Plan p = plan(m("iron_ingot", 3, "torch", 4), m(), m(), opts().pickaxe(2));
      assertEquals(2, p.gather().get("coal"), "1 coal for the torch, 1 for 3 smelts");
   }

   @Test
   void fuelInTheInventoryIsUsedFirst() {
      GetPlanner.Plan p = plan(m("iron_ingot", 9), m("raw_iron", 9, "coal", 1, "charcoal", 1), m("coal", 64), opts());
      assertEquals(1, p.fromInventory().get("coal"));
      assertEquals(1, p.fromInventory().get("charcoal"));
      assertFalse(p.take().containsKey("coal"), "2 carried cover 16 smelts: " + p.take());
      assertTrue(p.gather().isEmpty());
   }

   // ------------------------------------------------------------------ tools and stations

   @Test
   void stonePickaxeBeforeMiningIron() {
      GetPlanner.Plan p = plan(m("raw_iron", 3), m(), m(), opts());
      List<String> tools = p.toolsToMake().stream().map(GetPlanner.Tool::item).toList();
      assertEquals(List.of("wooden_pickaxe", "stone_pickaxe"), tools);
      assertEquals(List.of("log", "cobblestone", "raw_iron"), p.gatherOrder(), "cheapest tool first");
      assertEquals(3, p.gather().get("cobblestone"));
      assertEquals(3, p.gather().get("raw_iron"));
   }

   @Test
   void storedPickaxeIsTakenInsteadOfMade() {
      GetPlanner.Plan p = plan(m("raw_iron", 3), m(), m("stone_pickaxe", 1, "iron_pickaxe", 1), opts());
      assertEquals(m("stone_pickaxe", 1), p.take(), "the cheapest stored pickaxe that is good enough");
      assertTrue(p.toolsToMake().isEmpty());
      assertEquals(m("raw_iron", 3), p.gather());
   }

   @Test
   void carriedPickaxeIsEnough() {
      GetPlanner.Plan p = plan(m("raw_iron", 3), m(), m("stone_pickaxe", 1), opts().pickaxe(2));
      assertTrue(p.take().isEmpty());
      assertTrue(p.tools().isEmpty());
   }

   @Test
   void stoneFromDepotCobblestoneNeedsNoWoodenPickaxe() {
      GetPlanner.Plan p = plan(m("raw_iron", 1), m(), m("cobblestone", 3), opts());
      assertEquals(List.of("stone_pickaxe"), p.toolsToMake().stream().map(GetPlanner.Tool::item).toList());
      assertEquals(3, p.take().get("cobblestone"));
      assertFalse(p.gather().containsKey("cobblestone"));
   }

   @Test
   void craftingTableAndFurnaceWhenNoneNearby() {
      GetPlanner.Plan p = plan(m("iron_ingot", 1), m("raw_iron", 1, "coal", 1), m(), opts().pickaxe(1).stations(false, false));
      // Furnace: 8 cobblestone at a table; table: 4 planks = 1 log.
      assertEquals(8, p.gather().get("cobblestone"));
      assertEquals(1, p.gather().get("log"));
      assertTrue(p.make().contains(new GetPlanner.Step(GetPlanner.StepKind.CRAFT, "furnace", 1)));
      assertTrue(p.make().contains(new GetPlanner.Step(GetPlanner.StepKind.CRAFT, "crafting_table", 1)));
   }

   @Test
   void storedFurnaceIsTaken() {
      GetPlanner.Plan p = plan(m("iron_ingot", 1), m("raw_iron", 1, "coal", 1), m("furnace", 2), opts().stations(true, false));
      assertEquals(m("furnace", 1), p.take());
      assertTrue(p.gather().isEmpty());
   }

   @Test
   void coalForAPlannedIronPickaxeGetsItsOwnPickaxe() {
      // Diamonds need an iron pickaxe; its ingots come from stored raw iron but the coal must be mined first.
      GetPlanner.Plan p = plan(m("diamond", 1), m(), m("raw_iron", 3, "stick", 2), opts());
      List<String> made = p.toolsToMake().stream().map(GetPlanner.Tool::item).toList();
      assertTrue(made.contains("iron_pickaxe"));
      assertTrue(made.contains("wooden_pickaxe"), "coal needs a pickaxe before the iron one exists: " + made);
      assertEquals(1, p.gather().get("coal"));
   }

   @Test
   void involvedListsEverythingTheJobUses() {
      GetPlanner.Plan p = plan(m("iron_pickaxe", 1), m(), m("raw_iron", 3, "coal", 72), opts());
      for (String name : List.of("iron_pickaxe", "iron_ingot", "raw_iron", "coal", "stick", "planks", "log")) {
         assertTrue(p.involved().contains(name), name + " in " + p.involved());
      }
   }

   @Test
   void describeReadsLikeAPlan() {
      GetPlanner.Plan p = plan(m("iron_pickaxe", 1), m(), m("raw_iron", 3, "coal", 72), opts());
      assertEquals("take 3 raw iron, 1 coal from the depot; gather 1 log; smelt 3 iron ingot; craft 4 planks, 4 stick, 1 iron pickaxe",
         p.describe());
   }
}

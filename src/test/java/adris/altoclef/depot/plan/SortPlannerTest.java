package adris.altoclef.depot.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SortPlannerTest {
   private static List<SortPlanner.Box> wall(int n, int slots) {
      List<SortPlanner.Box> boxes = new ArrayList<>();
      for (int i = 0; i < n; i++) {
         boxes.add(new SortPlanner.Box(i, i, slots, null));
      }

      return boxes;
   }

   private static List<SortPlanner.Box> relabel(List<SortPlanner.Box> boxes, Map<Integer, ItemCategory> labels) {
      List<SortPlanner.Box> out = new ArrayList<>();
      for (SortPlanner.Box b : boxes) {
         out.add(new SortPlanner.Box(b.id(), b.order(), b.slots(), labels.get(b.id())));
      }

      return out;
   }

   @Test
   void firstSortLaysCategoriesOutInOrder() {
      Map<ItemCategory, Integer> need = new EnumMap<>(ItemCategory.class);
      need.put(ItemCategory.ORES, 60);
      need.put(ItemCategory.BUILDING, 100);
      need.put(ItemCategory.FOOD, 10);
      SortPlanner.Result r = SortPlanner.assign(wall(8, 54), need);
      assertEquals(0, r.shortSlots());
      assertEquals(ItemCategory.ORES, r.labels().get(0));
      assertEquals(ItemCategory.ORES, r.labels().get(1));
      assertEquals(ItemCategory.BUILDING, r.labels().get(2));
      assertEquals(ItemCategory.BUILDING, r.labels().get(3));
      assertEquals(ItemCategory.FOOD, r.labels().get(4));
      assertNull(r.labels().get(5));
      assertNull(r.labels().get(7));
   }

   @Test
   void sortingTwiceChangesNothing() {
      Map<ItemCategory, Integer> need = new EnumMap<>(ItemCategory.class);
      need.put(ItemCategory.WOOD, 30);
      need.put(ItemCategory.MISC, 80);
      List<SortPlanner.Box> boxes = wall(6, 27);
      SortPlanner.Result first = SortPlanner.assign(boxes, need);
      SortPlanner.Result second = SortPlanner.assign(relabel(boxes, first.labels()), need);
      assertEquals(first.labels(), second.labels());
   }

   @Test
   void growingCategoryTakesNeighbourNotFarContainer() {
      List<SortPlanner.Box> boxes = new ArrayList<>(wall(6, 27));
      boxes.set(0, new SortPlanner.Box(0, 0, 27, ItemCategory.FOOD));
      boxes.set(5, new SortPlanner.Box(5, 5, 27, ItemCategory.ORES));
      Map<ItemCategory, Integer> need = new EnumMap<>(ItemCategory.class);
      need.put(ItemCategory.ORES, 40);
      need.put(ItemCategory.FOOD, 5);
      SortPlanner.Result r = SortPlanner.assign(boxes, need);
      assertEquals(ItemCategory.ORES, r.labels().get(4));
      assertEquals(ItemCategory.FOOD, r.labels().get(0));
      assertNull(r.labels().get(1));
   }

   @Test
   void stealsSpareContainerAndReportsShortage() {
      List<SortPlanner.Box> boxes = new ArrayList<>();
      boxes.add(new SortPlanner.Box(0, 0, 27, ItemCategory.MISC));
      boxes.add(new SortPlanner.Box(1, 1, 27, ItemCategory.MISC));
      Map<ItemCategory, Integer> need = new EnumMap<>(ItemCategory.class);
      need.put(ItemCategory.MISC, 3);
      need.put(ItemCategory.ORES, 20);
      SortPlanner.Result r = SortPlanner.assign(boxes, need);
      assertEquals(0, r.shortSlots());
      assertTrue(r.labels().containsValue(ItemCategory.ORES));
      assertTrue(r.labels().containsValue(ItemCategory.MISC));

      need.put(ItemCategory.ORES, 80);
      SortPlanner.Result tight = SortPlanner.assign(boxes, need);
      assertEquals(80 - 27, tight.shortSlots());
   }

   @Test
   void slotCounting() {
      assertEquals(3, SortPlanner.slotsFor(Map.of("cobblestone", 129), id -> 64));
      assertEquals(2, SortPlanner.slotsFor(Map.of("ender_pearl", 17), id -> 16));
      Map<ItemCategory, Integer> needs = SortPlanner.needs(Map.of("iron_ingot", 70, "oak_log", 10, "stone", 64),
         id -> ItemCategory.of(id, !id.endsWith("ingot"), false, false), id -> 64);
      assertEquals(2, needs.get(ItemCategory.ORES));
      assertEquals(1, needs.get(ItemCategory.WOOD));
      assertEquals(1, needs.get(ItemCategory.BUILDING));
   }
}

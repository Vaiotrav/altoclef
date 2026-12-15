package adris.altoclef.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ProjectMergeTest {
   private static ProjectMerge.Entry p(int id) {
      return new ProjectMerge.Entry(id, id + ".schem", false);
   }

   @Test
   void freeIdsAreKeptTakenOnesRenumbered() {
      ProjectMerge.Plan plan = ProjectMerge.plan(List.of(p(1), p(2)), 3, List.of(p(1), p(5), p(2)), Set.of("1.schem", "2.schem"));
      List<ProjectMerge.Move> m = plan.moves();
      assertEquals(3, m.get(0).newId());
      assertEquals("3.schem", m.get(0).newFile());
      assertEquals(5, m.get(1).newId());
      assertEquals("5.schem", m.get(1).newFile());
      assertEquals(6, m.get(2).newId());
      assertEquals(7, plan.nextId());
      assertEquals(2, plan.renumbered());
      assertEquals(3, plan.kept());
   }

   @Test
   void fileNamesNeverClash() {
      ProjectMerge.Plan plan = ProjectMerge.plan(List.of(), 1, List.of(p(4)), Set.of("4.schem", "4-2.schem"));
      assertEquals(4, plan.moves().get(0).newId());
      assertEquals("4-3.schem", plan.moves().get(0).newFile());
   }

   @Test
   void everyNewFileIsUnique() {
      List<ProjectMerge.Entry> in = List.of(p(1), p(1), p(1), p(2));
      ProjectMerge.Plan plan = ProjectMerge.plan(List.of(p(1)), 2, in, Set.of("1.schem"));
      Set<String> files = new HashSet<>();
      Set<Integer> ids = new HashSet<>(List.of(1));
      for (ProjectMerge.Move m : plan.moves()) {
         assertTrue(files.add(m.newFile()), m.newFile());
         assertTrue(ids.add(m.newId()), "id " + m.newId());
      }
   }

   @Test
   void secondFarmDropped() {
      ProjectMerge.Entry farm = new ProjectMerge.Entry(1, "", true);
      ProjectMerge.Plan plan = ProjectMerge.plan(List.of(farm), 2, List.of(new ProjectMerge.Entry(1, "", true), p(2)), Set.of());
      assertTrue(plan.moves().get(0).dropped());
      assertFalse(plan.moves().get(1).dropped());
      assertEquals(1, plan.kept());
   }

   @Test
   void projectWithoutFileKeepsNoFile() {
      ProjectMerge.Plan plan = ProjectMerge.plan(List.of(), 1, List.of(new ProjectMerge.Entry(3, "", false)), Set.of());
      assertEquals("", plan.moves().get(0).newFile());
   }
}

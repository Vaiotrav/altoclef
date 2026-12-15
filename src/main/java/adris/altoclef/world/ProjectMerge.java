package adris.altoclef.world;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Plans how one world's build projects join another's: ids that are taken get new numbers, every design file gets a
 * name that is free in the target folder, and a second creeper farm entry is dropped (the farm site itself is merged by
 * the farm store, and the farm's project entry is rebuilt from it). Pure, unit-tested.
 */
public final class ProjectMerge {
   private ProjectMerge() {
   }

   /** What the planner needs to know of a project. */
   public record Entry(int id, String gridFile, boolean farm) {
   }

   /** One incoming project: its new id and design file name, or dropped. */
   public record Move(int oldId, int newId, String oldFile, String newFile, boolean dropped) {
   }

   public record Plan(List<Move> moves, int nextId) {
      public int kept() {
         return (int)this.moves.stream().filter(m -> !m.dropped).count();
      }

      public int renumbered() {
         return (int)this.moves.stream().filter(m -> !m.dropped && m.oldId != m.newId).count();
      }
   }

   /**
    * @param target         projects already in the target world
    * @param targetNextId   the target world's next free id
    * @param incoming       projects of the world being merged in
    * @param filesInTarget  file names already in the target world's design folder
    */
   public static Plan plan(List<Entry> target, int targetNextId, List<Entry> incoming, Set<String> filesInTarget) {
      Set<Integer> used = new HashSet<>();
      Set<String> files = new HashSet<>(filesInTarget);
      boolean farm = false;
      int next = Math.max(1, targetNextId);
      for (Entry e : target) {
         used.add(e.id);
         next = Math.max(next, e.id + 1);
         farm |= e.farm;
         if (e.gridFile != null && !e.gridFile.isEmpty()) {
            files.add(e.gridFile);
         }
      }

      List<Move> moves = new ArrayList<>();
      for (Entry e : incoming) {
         if (e.farm && farm) {
            moves.add(new Move(e.id, -1, e.gridFile, "", true));
            continue;
         }

         farm |= e.farm;
         int id = e.id > 0 && !used.contains(e.id) ? e.id : next;
         used.add(id);
         next = Math.max(next, id + 1);
         String file = "";
         if (e.gridFile != null && !e.gridFile.isEmpty()) {
            file = id + ".schem";
            for (int n = 2; files.contains(file); n++) {
               file = id + "-" + n + ".schem";
            }

            files.add(file);
         }

         moves.add(new Move(e.id, id, e.gridFile == null ? "" : e.gridFile, file, false));
      }

      return new Plan(moves, next);
   }
}

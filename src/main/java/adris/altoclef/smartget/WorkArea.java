package adris.altoclef.smartget;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import net.minecraft.world.phys.Vec3;

/**
 * Where the player's current task started and how it may get things. Set each time a user task starts
 * ({@code UserTaskChain.runTask}), read deep inside the task tree: gathering prefers sources within
 * {@code gatherRadius} of {@link #anchor()}, fuel and food come from the depot only when {@link #depotAllowed()}.
 */
public final class WorkArea {
   private static Vec3 anchor;
   private static boolean depotAllowed = true;
   private static final Set<String> told = new HashSet<>();

   private WorkArea() {
   }

   /** A user task starts here. */
   public static synchronized void start(Vec3 where) {
      anchor = where;
      depotAllowed = true;
      told.clear();
   }

   /** No user task: background work uses the player's position. */
   public static synchronized void clear() {
      anchor = null;
      depotAllowed = true;
      told.clear();
   }

   public static synchronized Optional<Vec3> anchor() {
      return Optional.ofNullable(anchor);
   }

   public static synchronized boolean depotAllowed() {
      return depotAllowed;
   }

   /** {@code @get ... nodepot}: this task must not touch the depot. */
   public static synchronized void setDepotAllowed(boolean allowed) {
      depotAllowed = allowed;
   }

   /** True the first time for this key during the current task: for "why it went further" lines, said once. */
   public static synchronized boolean firstTime(String key) {
      return told.add(key);
   }
}

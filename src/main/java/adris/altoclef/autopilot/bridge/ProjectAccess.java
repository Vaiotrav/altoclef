package adris.altoclef.autopilot.bridge;

import adris.altoclef.autopilot.core.state.ProjectRecord;
import adris.altoclef.tasksystem.Task;
import java.util.Collection;
import java.util.Optional;
import net.minecraft.core.BlockPos;

/**
 * The list of things to build. Autopilot's own list ({@link LocalProjects}) stands in until the shared project list
 * ({@code @projects}) is part of AltoClef; then an adapter for that takes over without other changes.
 */
public interface ProjectAccess {
   String name();

   Collection<ProjectRecord> all();

   Optional<ProjectRecord> get(String id);

   /** Add (or replace by id) a project; returns the stored record. */
   ProjectRecord put(ProjectRecord project);

   boolean remove(String id);

   /** Save changes made to a record (placed, built, origin, ...). */
   void changed(ProjectRecord project);

   /** A task that builds the project at {@code origin}, fetching materials from the depot. */
   Task buildTask(ProjectRecord project, BlockPos origin, DepotAccess depot);
}

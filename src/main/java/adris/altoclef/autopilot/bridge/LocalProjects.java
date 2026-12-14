package adris.altoclef.autopilot.bridge;

import adris.altoclef.autopilot.core.state.ProjectRecord;
import adris.altoclef.autopilot.core.state.WorldState;
import adris.altoclef.autopilot.tasks.BuildSchematicTask;
import adris.altoclef.tasksystem.Task;
import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;

/** Stand-in project list: kept per world in altoclef/autopilot.json, built with Baritone's builder. */
public final class LocalProjects implements ProjectAccess {
   private final Supplier<WorldState> world;
   private final Runnable onChange;

   public LocalProjects(Supplier<WorldState> world, Runnable onChange) {
      this.world = world;
      this.onChange = onChange;
   }

   @Override
   public String name() {
      return "Autopilot projects";
   }

   @Override
   public Collection<ProjectRecord> all() {
      return new ArrayList<>(this.world.get().projects.values());
   }

   @Override
   public Optional<ProjectRecord> get(String id) {
      return Optional.ofNullable(id == null ? null : this.world.get().projects.get(id));
   }

   @Override
   public ProjectRecord put(ProjectRecord project) {
      if (project.createdAt == 0) {
         project.createdAt = System.currentTimeMillis();
      }

      this.world.get().projects.put(project.id, project);
      this.onChange.run();
      return project;
   }

   @Override
   public boolean remove(String id) {
      boolean removed = this.world.get().projects.remove(id) != null;
      if (removed) {
         this.onChange.run();
      }

      return removed;
   }

   @Override
   public void changed(ProjectRecord project) {
      this.onChange.run();
   }

   @Override
   public Task buildTask(ProjectRecord project, BlockPos origin, DepotAccess depot) {
      File f = new File(project.file);
      return new BuildSchematicTask(project.id, f, origin, depot);
   }
}

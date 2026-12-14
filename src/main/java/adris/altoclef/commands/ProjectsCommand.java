package adris.altoclef.commands;

import adris.altoclef.AltoClef;
import adris.altoclef.commandsystem.RawLineCommand;
import adris.altoclef.project.Projects;
import java.util.List;

/** {@code @projects}: the build projects in this world, with progress. */
public class ProjectsCommand extends RawLineCommand {
   public ProjectsCommand() {
      super("projects", "List the build projects in this world (progress, size, where)", "");
   }

   @Override
   protected void callWords(AltoClef mod, List<String> words) {
      list(mod);
      this.done();
   }

   public static void list(AltoClef mod) {
      String p = mod.getModSettings().getCommandPrefix();
      List<Projects.Project> projects = Projects.get().list();
      Projects.Placement pending = Projects.get().pending();
      if (projects.isEmpty() && pending == null) {
         mod.log("No projects in this world yet. Place a design where you look: " + p + "schem place <name> (files in .minecraft/schematics, "
            + p + "schem list shows them) or " + p + "gen wall 24 12; then " + p + "schem confirm.");
         return;
      }

      Projects.Project current = Projects.get().current();
      mod.log(projects.size() + " project" + (projects.size() == 1 ? "" : "s") + " in this world:");
      for (Projects.Project project : projects) {
         mod.log((current != null && current.id == project.id ? "> " : "  ") + ProjectCommand.describe(project));
      }

      if (pending != null) {
         mod.log("  Being placed: " + pending.name + " (" + pending.sizeText() + ") at " + pending.x + " " + pending.y + " " + pending.z + ". " + p
            + "schem confirm makes it a project, " + p + "schem cancel drops it.");
      }

      if (!projects.isEmpty()) {
         mod.log("Use " + p + "project <id> build | gather | materials | preview | pause | remove, or the H screen, Projects tab.");
      }
   }
}

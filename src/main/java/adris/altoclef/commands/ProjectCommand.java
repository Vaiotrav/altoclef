package adris.altoclef.commands;

import adris.altoclef.AltoClef;
import adris.altoclef.commandsystem.RawLineCommand;
import adris.altoclef.design.Bom;
import adris.altoclef.farm.MeteorFlight;
import adris.altoclef.journal.JobJournal;
import adris.altoclef.project.ProjectBuildTask;
import adris.altoclef.project.ProjectGatherTask;
import adris.altoclef.project.ProjectMaterials;
import adris.altoclef.project.ProjectPreview;
import adris.altoclef.project.Projects;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.helpers.WorldHelper;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * {@code @project <id> build | gather | materials | preview | pause | remove | select | options ...}: one build project.
 * Without an id it works on the current project (the one placed or picked last).
 */
public class ProjectCommand extends RawLineCommand {
   public ProjectCommand() {
      super("project", "A build project: @project <id> build | gather | materials | preview | pause | remove | select | options flight on|off | options terrain keep|clear; "
         + "@project remove all-duplicates",
         "<id> build | gather | materials | preview | pause | remove | select | options ...");
   }

   private static String prefix(AltoClef mod) {
      return mod.getModSettings().getCommandPrefix();
   }

   /** A project id from "3" or "#3", or -1. */
   public static int parseId(String word) {
      String w = word.startsWith("#") ? word.substring(1) : word;
      try {
         return Integer.parseInt(w);
      } catch (NumberFormatException e) {
         return -1;
      }
   }

   @Override
   protected void callWords(AltoClef mod, List<String> words) {
      String p = prefix(mod);
      if (isRemoveDuplicates(words)) {
         removeDuplicates(mod);
         this.done();
         return;
      }

      int index = 0;
      Projects.Project project;
      if (!words.isEmpty() && parseId(words.get(0)) >= 0) {
         int id = parseId(words.get(0));
         project = Projects.get().project(id);
         if (project == null) {
            mod.log("There is no project #" + id + " in this world. " + p + "projects lists them.");
            this.done();
            return;
         }

         index = 1;
      } else {
         project = Projects.get().current();
         if (project == null) {
            ProjectsCommand.list(mod);
            if (!Projects.get().list().isEmpty()) {
               mod.log("Say which one: " + p + "project <id> build (or pick it in the H screen, Projects tab).");
            }

            this.done();
            return;
         }
      }

      String action = words.size() > index ? words.get(index).toLowerCase(Locale.ROOT) : "info";
      switch (action) {
         case "build" -> this.build(mod, project);
         case "gather", "collect" -> this.gather(mod, project);
         case "materials", "mats", "bom" -> {
            if (project.isFarm()) {
               this.delegate(mod, "farm materials");
               return;
            }

            materials(mod, project);
            this.done();
         }
         case "preview", "show" -> {
            preview(mod, project);
            this.done();
         }
         case "pause", "stop" -> {
            pause(mod, project);
            this.done();
         }
         case "remove", "delete", "forget" -> {
            remove(mod, project);
            this.done();
         }
         case "select", "pick", "use" -> {
            Projects.get().select(project.id);
            mod.log("Current project: " + project.label() + ". " + p + "schem build, " + p + "schem gather and " + p + "schem materials now mean this one.");
            this.done();
         }
         case "options", "option", "set" -> {
            options(mod, project, words.subList(Math.min(words.size(), index + 1), words.size()));
            this.done();
         }
         default -> {
            info(mod, project);
            this.done();
         }
      }
   }

   /** Run another command and finish when it does (so a queued "@project 2 build" waits for the farm build). */
   private void delegate(AltoClef mod, String line) {
      AltoClef.getCommandExecutor().execute(prefix(mod) + line, this::done, e -> {
         mod.log(e.getMessage());
         this.done();
      });
   }

   private void build(AltoClef mod, Projects.Project project) {
      String p = prefix(mod);
      if (project.isFarm()) {
         this.delegate(mod, "farm build");
         return;
      }

      if (!this.inRightPlace(mod, project)) {
         this.done();
         return;
      }

      if (project.status.equals("done") || project.layer >= project.h) {
         project.layer = 0;
         project.status = "planned";
         Projects.get().update(project);
         mod.log("Checking every layer of " + project.label() + " again and fixing what is missing or wrong.");
      } else {
         mod.log("Building " + project.label() + " from layer " + (project.layer + 1) + " of " + project.h
            + ". It refills from the depot and resumes where it stopped. " + p + "stop (or Pause in the H screen) stops it.");
      }

      Projects.get().select(project.id);
      mod.runUserTask(new ProjectBuildTask(project.id), this::done);
   }

   private void gather(AltoClef mod, Projects.Project project) {
      if (project.isFarm()) {
         this.delegate(mod, "farm gather");
         return;
      }

      if (Projects.get().grid(project) == null) {
         mod.log(missingDesign(mod, project));
         this.done();
         return;
      }

      Projects.get().select(project.id);
      mod.log("Gathering what " + project.label() + " still needs (minus what you carry and what the depot holds); each batch goes into "
         + "storage. " + prefix(mod) + "stop stops it.");
      mod.runUserTask(new ProjectGatherTask(project.id), this::done);
   }

   private boolean inRightPlace(AltoClef mod, Projects.Project project) {
      if (Projects.get().grid(project) == null) {
         mod.log(missingDesign(mod, project));
         return false;
      }

      if (project.dimension() != WorldHelper.getCurrentDimension()) {
         mod.log(project.label() + " is in the " + project.dimension().name().toLowerCase(Locale.ROOT) + "; go there first, then build again.");
         return false;
      }

      return true;
   }

   public static String missingDesign(AltoClef mod, Projects.Project project) {
      String p = prefix(mod);
      return "The design of " + project.label() + " is missing (its file in altoclef/projects/ was deleted?). Remove it ("
         + p + "project " + project.id + " remove) and place it again (" + p + "schem place <name>).";
   }

   /** Chat: what the project still needs, what you have and what is missing. */
   public static void materials(AltoClef mod, Projects.Project project) {
      String p = prefix(mod);
      Map<String, Integer> needs = ProjectMaterials.remaining(project);
      if (needs == null) {
         mod.log(missingDesign(mod, project));
         return;
      }

      String part = project.layer > 0 ? "layers " + (project.layer + 1) + "-" + project.h + " still to build" : "all " + project.h + " layers";
      if (needs.isEmpty()) {
         mod.log(project.label() + " needs nothing more (" + part + ").");
         return;
      }

      mod.log("Materials for " + project.label() + " (" + part + "; missing = not on you and not in the depot or bank):");
      List<ProjectMaterials.Line> lines = ProjectMaterials.lines(mod, needs);
      ProjectMaterials.print(mod, lines, true);
      Bom bom = ProjectMaterials.bomOf(project);
      if (bom != null && !bom.unobtainable().isEmpty()) {
         mod.log("  Left out (can't be gathered): " + ProjectMaterials.join(bom.unobtainable(), 8) + ". Swap one: " + p + "schem substitute "
            + bom.unobtainable().keySet().iterator().next().replace("minecraft:", "") + " stone");
      }

      if (bom != null && bom.water() + bom.lava() > 0) {
         mod.log("  Fluids: " + bom.water() + " water and " + bom.lava() + " lava placements (buckets are refilled).");
      }

      int missing = ProjectMaterials.totalMissing(lines);
      if (missing == 0) {
         mod.log("Everything is there. Next: " + p + "project " + project.id + " build.");
      } else {
         mod.log(missing + " items missing. Next: " + p + "project " + project.id + " gather (collects them and stores them), or put them in the depot.");
      }
   }

   public static void preview(AltoClef mod, Projects.Project project) {
      if (project.isFarm()) {
         mod.log("The creeper farm has no outline preview; " + prefix(mod) + "farm status shows where it is.");
         return;
      }

      boolean on = ProjectPreview.toggle(project.id);
      mod.log(on ? "Showing the outline of " + project.label() + " for 2 minutes (run it again to hide it)." : "Outline of " + project.label() + " hidden.");
   }

   /** True if the bot is running a build or gather of this project now. */
   public static boolean isRunning(AltoClef mod, Projects.Project project) {
      if (mod.getUserTaskChain() == null) {
         return false;
      }

      Task task = mod.getUserTaskChain().getCurrentTask();
      return task instanceof ProjectBuildTask b && b.projectId() == project.id || task instanceof ProjectGatherTask g && g.projectId() == project.id
         || project.isFarm() && task instanceof adris.altoclef.farm.FarmBuildTask;
   }

   public static void pause(AltoClef mod, Projects.Project project) {
      if (isRunning(mod, project)) {
         mod.stopTasks();
         JobJournal.get().clear("paused");
      }

      if (!project.isFarm() && !project.status.equals("done")) {
         project.status = "paused";
         Projects.get().update(project);
      }

      mod.log(project.label() + " paused. Build (" + prefix(mod) + "project " + project.id + " build) carries on from layer " + (project.layer + 1) + ".");
   }

   /** "remove all-duplicates" (also "remove duplicates", "remove copies"). */
   static boolean isRemoveDuplicates(List<String> words) {
      if (words.size() < 2) {
         return false;
      }

      String a = words.get(0).toLowerCase(Locale.ROOT);
      String b = words.get(1).toLowerCase(Locale.ROOT);
      return (a.equals("remove") || a.equals("delete")) && (b.equals("all-duplicates") || b.equals("duplicates") || b.equals("all-copies")
         || b.equals("copies") || b.equals("dupes"));
   }

   /** Remove every copy of a project (same design, place and turn), keeping the one built furthest, else the oldest. */
   public static void removeDuplicates(AltoClef mod) {
      List<Projects.Project> dups = Projects.get().duplicates();
      if (dups.isEmpty()) {
         mod.log("No duplicate projects in this world.");
         return;
      }

      for (Projects.Project d : dups) {
         if (isRunning(mod, d)) {
            mod.stopTasks();
            JobJournal.get().clear("project removed");
         }
      }

      List<Projects.Project> removed = Projects.get().removeDuplicates();
      StringBuilder ids = new StringBuilder();
      for (Projects.Project d : removed) {
         ids.append(ids.length() == 0 ? "" : ", ").append("#").append(d.id);
      }

      mod.log("Removed " + removed.size() + (removed.size() == 1 ? " copy" : " copies") + " (" + ids + "); kept the one built furthest of each.");
   }

   public static void remove(AltoClef mod, Projects.Project project) {
      if (isRunning(mod, project)) {
         mod.stopTasks();
         JobJournal.get().clear("project removed");
      }

      Projects.get().remove(project);
      mod.log("Removed " + project.label() + (project.isFarm() ? " (the farm site is forgotten; the blocks stay)." : " (the blocks already built stay)."));
   }

   public static void options(AltoClef mod, Projects.Project project, List<String> words) {
      String p = prefix(mod);
      String what = words.isEmpty() ? "" : words.get(0).toLowerCase(Locale.ROOT);
      String value = words.size() > 1 ? words.get(1).toLowerCase(Locale.ROOT) : "";
      if (project.isFarm()) {
         mod.log("Farm options are set with " + p + "farm options (floors, flight).");
         return;
      }

      switch (what) {
         case "flight", "fly" -> {
            if (!value.isEmpty()) {
               project.flight = value.equals("on") || value.equals("true") || value.equals("yes");
               Projects.get().update(project);
            }

            mod.log("Flight assist for " + project.label() + ": " + (project.flight ? "on" : "off")
               + " (Meteor's flight module, only to get up to high layers)" + (MeteorFlight.available() ? "." : "; Meteor Client not found, so it pillars up."));
         }
         case "terrain", "air" -> {
            if (!value.isEmpty()) {
               project.keepTerrain = value.equals("keep") || value.equals("on") || value.equals("true");
               Projects.get().update(project);
            }

            mod.log("Where the design has air, " + project.label() + (project.keepTerrain ? " leaves existing blocks (terrain keep)." : " clears existing blocks (terrain clear)."));
         }
         default -> mod.log("Options for " + project.label() + ": flight " + (project.flight ? "on" : "off") + ", terrain " + (project.keepTerrain ? "keep" : "clear")
            + ". Change: " + p + "project " + project.id + " options flight on, or options terrain keep.");
      }
   }

   public static String describe(Projects.Project project) {
      String state = switch (project.status) {
         case "building" -> "building, layer " + Math.min(project.layer + 1, project.h) + "/" + project.h;
         case "gathering" -> "gathering materials";
         case "paused" -> "paused at layer " + Math.min(project.layer + 1, project.h) + "/" + project.h;
         case "done" -> "finished" + (project.stuck > 0 ? " (" + project.stuck + " blocks couldn't be placed)" : "");
         default -> project.layer > 0 ? "stopped at layer " + (project.layer + 1) + "/" + project.h : "planned";
      };
      if (project.isFarm()) {
         return project.label() + ": " + (project.status.equals("done") ? "finished" : "stage " + project.layer + "/" + project.total) + " (" + project.x + " "
            + project.y + " " + project.z + ")";
      }

      return project.label() + ": " + state + ", " + project.percent() + "% (" + project.placed + "/" + project.total + " blocks), " + project.sizeText() + " at "
         + project.x + " " + project.y + " " + project.z + (project.dimension() != WorldHelper.getCurrentDimension() ? " (" + project.dimension().name().toLowerCase(Locale.ROOT) + ")" : "");
   }

   public static void info(AltoClef mod, Projects.Project project) {
      String p = prefix(mod);
      mod.log(describe(project));
      if (!project.isFarm()) {
         mod.log("  From " + (project.kind.equals("gen") ? "the generator " : "") + project.source + ", turned " + project.transform().degrees() + "°"
            + (project.mirror.isEmpty() ? "" : ", mirrored") + (project.subs.isEmpty() ? "" : ", swaps: " + project.subs) + ". Options: flight "
            + (project.flight ? "on" : "off") + ", terrain " + (project.keepTerrain ? "keep" : "clear") + ".");
      }

      mod.log("  " + p + "project " + project.id + " build | gather | materials | preview | pause | remove");
   }

   @Override
   public String journalLine(String line) {
      String[] w = line.strip().split("\\s+");
      Projects.Project project;
      int action;
      if (w.length > 1 && parseId(w[1]) >= 0) {
         project = Projects.get().project(parseId(w[1]));
         action = 2;
      } else {
         project = Projects.get().current();
         action = 1;
      }

      if (project == null || w.length <= action) {
         return null;
      }

      String a = w[action].toLowerCase(Locale.ROOT);
      if (a.equals("build")) {
         return project.isFarm() ? "farm build" : "project " + project.id + " build";
      }

      if (a.equals("gather") || a.equals("collect")) {
         return project.isFarm() ? null : "project " + project.id + " gather";
      }

      return null;
   }
}

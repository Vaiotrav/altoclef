package adris.altoclef.autopilot;

import adris.altoclef.AltoClef;
import adris.altoclef.autopilot.core.goals.GoalDefinition;
import adris.altoclef.autopilot.core.goals.Goals;
import adris.altoclef.autopilot.core.state.FarmRecord;
import adris.altoclef.autopilot.core.state.History;
import adris.altoclef.autopilot.core.state.HistoryEntry;
import adris.altoclef.autopilot.core.state.ProjectRecord;
import adris.altoclef.commandsystem.ArgParser;
import adris.altoclef.commandsystem.Command;
import adris.altoclef.commandsystem.args.StringArgRest;
import adris.altoclef.commandsystem.exception.CommandException;
import adris.altoclef.journal.JobJournal;
import adris.altoclef.ui.CommandDispatch;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * {@code @autopilot} (or {@code @ap}): start a goal, pause, resume, stop, and look at or change the plan. The Autopilot
 * screen (U) runs these same commands, so the job journal sees every start and stop.
 */
public final class AutopilotCommand extends Command {
   private static final String USAGE = "start <goal> | pause | resume | stop | status | plan | skip [step] | unskip <step> | up <step> | done [step] "
      + "| history [n] | goals | farms | farm add <name> [radius] | farm remove <id> | collect [farm|all] | projects | home | settings | "
      + adris.altoclef.catalog.CatalogCommands.USAGE;

   public AutopilotCommand() {
      super(List.of("autopilot", "ap"), "Autopilot: picks and does the next useful thing for a goal (progress, base, farms, build, busy). "
         + "@autopilot start progress | pause | resume | stop | status | plan", new StringArgRest(USAGE));
   }

   @Override
   public void run(AltoClef mod, String line, Runnable onFinish) throws CommandException {
      // The base class keeps only the latest finish callback; a goal's callback must stay with its own run.
      Runnable finish = onFinish == null ? () -> {} : onFinish;
      String rest = line == null ? "" : line.strip();
      int space = rest.indexOf(' ');
      rest = space == -1 ? "" : rest.substring(space + 1).strip();
      List<String> words = rest.isEmpty() ? List.of() : Arrays.asList(rest.split("\\s+"));
      super.run(mod, line, onFinish);
      try {
         this.handle(mod, words, finish);
      } catch (RuntimeException e) {
         mod.log("Autopilot: that did not work (" + e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage()) + ").");
         finish.run();
      }
   }

   @Override
   protected void call(AltoClef mod, ArgParser parser) {
      // Words are handled in run(), with this run's own finish callback.
   }

   private void handle(AltoClef mod, List<String> words, Runnable finish) {
      Autopilot ap = Autopilot.get();
      String sub = words.isEmpty() ? "status" : words.get(0).toLowerCase(Locale.ROOT);
      String arg1 = words.size() > 1 ? words.get(1) : null;
      switch (sub) {
         case "start", "goal" -> {
            if (arg1 == null) {
               this.listGoals(mod);
               finish.run();
               return;
            }

            Map<String, String> args = new LinkedHashMap<>();
            for (int i = 2; i < words.size(); i++) {
               String w = words.get(i);
               int eq = w.indexOf('=');
               if (eq > 0) {
                  args.put(w.substring(0, eq).toLowerCase(Locale.ROOT), w.substring(eq + 1));
               } else {
                  args.putIfAbsent("project", w);
               }
            }

            mod.log(ap.start(arg1.toLowerCase(Locale.ROOT), args, finish));
         }
         case "resume", "continue" -> {
            String msg = ap.resume(finish);
            mod.log(msg == null ? "Autopilot continues: " + ap.statusLine() : msg);
         }
         case "pause" -> {
            mod.log(ap.pause("Paused by you."));
            finish.run();
         }
         case "stop", "end" -> {
            mod.log(ap.stop());
            finish.run();
         }
         case "plan", "steps" -> {
            mod.log(ap.statusLine());
            ap.planLines().forEach(mod::log);
            finish.run();
         }
         case "skip" -> {
            mod.log(ap.skip(arg1));
            finish.run();
         }
         case "unskip" -> {
            mod.log(arg1 == null ? "Which step? See " + CommandDispatch.prefix() + "autopilot plan" : ap.unskip(arg1));
            finish.run();
         }
         case "up" -> {
            mod.log(arg1 == null ? "Which step? See " + CommandDispatch.prefix() + "autopilot plan" : ap.moveUp(arg1));
            finish.run();
         }
         case "done" -> {
            mod.log(ap.done(arg1));
            finish.run();
         }
         case "history", "log" -> {
            int n = 10;
            try {
               n = arg1 == null ? 10 : Math.max(1, Math.min(50, Integer.parseInt(arg1)));
            } catch (NumberFormatException ignored) {
            }

            long now = System.currentTimeMillis();
            List<HistoryEntry> lines = History.newest(ap.world().history, n);
            if (lines.isEmpty()) {
               mod.log("Nothing happened yet.");
            }

            for (HistoryEntry e : lines) {
               mod.log(History.ago(e.time, now) + ": " + e.text);
            }

            finish.run();
         }
         case "goals" -> {
            this.listGoals(mod);
            finish.run();
         }
         case "catalog", "cat" -> {
            adris.altoclef.catalog.CatalogCommands.handle(mod, words.subList(1, words.size()));
            finish.run();
         }
         case "farms" -> {
            this.listFarms(mod, ap);
            finish.run();
         }
         case "farm" -> {
            this.farm(mod, ap, words);
            finish.run();
         }
         case "collect" -> {
            mod.log(ap.collectNow(arg1));
            finish.run();
         }
         case "projects" -> {
            List<ProjectRecord> all = ap.projects().all();
            if (all.isEmpty()) {
               mod.log("No projects yet. Use the Catalog (Get it), or " + CommandDispatch.prefix() + "schem place <file>.");
            }

            for (ProjectRecord p : all) {
               mod.log("#" + p.id + " " + p.name + " (" + p.category + ", " + p.size[0] + "x" + p.size[1] + "x" + p.size[2] + ", " + p.status
                  + (p.built ? "" : ", " + p.percent + "%") + ") at " + p.origin + ". " + CommandDispatch.prefix() + "autopilot start build " + p.id);
            }

            finish.run();
         }
         case "home" -> {
            mod.log(ap.setHomeHere());
            finish.run();
         }
         case "settings" -> {
            ap.reloadSettings();
            mod.log("Autopilot settings reloaded from altoclef/autopilot_settings.json.");
            finish.run();
         }
         case "status" -> {
            mod.log(ap.statusLine());
            finish.run();
         }
         default -> {
            mod.log("Usage: " + CommandDispatch.prefix() + "autopilot " + USAGE);
            finish.run();
         }
      }
   }

   private void listGoals(AltoClef mod) {
      for (GoalDefinition g : Goals.all()) {
         mod.log(CommandDispatch.prefix() + "autopilot start " + g.id() + "  - " + g.title() + ": " + g.tagline());
      }
   }

   private void listFarms(AltoClef mod, Autopilot ap) {
      if (ap.world().farms.isEmpty()) {
         mod.log("No farms yet. Build one with the Farms goal, or stand at a farm and run " + CommandDispatch.prefix() + "autopilot farm add <name>.");
         return;
      }

      long now = System.currentTimeMillis();
      for (FarmRecord f : ap.world().farms.values()) {
         mod.log(f.id + ": " + f.name + " - " + f.containers.size() + " chests, "
            + (f.lastCollectedMs <= 0 ? "never collected" : "collected " + History.ago(f.lastCollectedMs, now))
            + (f.registered ? "" : " (not in use yet)"));
      }
   }

   private void farm(AltoClef mod, Autopilot ap, List<String> words) {
      String what = words.size() > 1 ? words.get(1).toLowerCase(Locale.ROOT) : "";
      if (what.equals("add") && words.size() > 2) {
         int radius = 8;
         String name = words.get(2);
         if (words.size() > 3) {
            try {
               radius = Math.max(2, Math.min(32, Integer.parseInt(words.get(3))));
            } catch (NumberFormatException ignored) {
               name = String.join(" ", words.subList(2, words.size()));
            }
         }

         mod.log(ap.addFarmHere(name, radius));
      } else if (what.equals("remove") && words.size() > 2) {
         mod.log(ap.removeFarm(words.get(2)) ? "Farm removed (its blocks stay)." : "No farm '" + words.get(2) + "'.");
      } else {
         mod.log("Use: " + CommandDispatch.prefix() + "autopilot farm add <name> [radius] | farm remove <id>");
      }
   }

   /** Start and resume are a resumable job ("autopilot resume" continues the saved plan). */
   @Override
   public String journalLine(String line) {
      String sub = subCommand(line);
      if (sub.equals("start") || sub.equals("goal")) {
         String[] parts = line.strip().split("\\s+");
         return parts.length > 2 && Goals.byId(parts[2].toLowerCase(Locale.ROOT)).isPresent() ? Autopilot.JOURNAL_LINE : null;
      }

      return (sub.equals("resume") || sub.equals("continue")) && Autopilot.get().canResume() ? Autopilot.JOURNAL_LINE : null;
   }

   /** Pause and stop end the journaled job: after a disconnect it should stay paused. */
   @Override
   public boolean endsJob(String line) {
      String sub = subCommand(line);
      if (!sub.equals("pause") && !sub.equals("stop") && !sub.equals("end")) {
         return false;
      }

      // Only Autopilot's own job: pausing a paused Autopilot must not end another command's job.
      return Autopilot.get().isRunning() || Autopilot.JOURNAL_LINE.equals(JobJournal.get().currentCommand());
   }
}

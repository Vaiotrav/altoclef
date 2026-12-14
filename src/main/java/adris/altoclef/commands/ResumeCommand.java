package adris.altoclef.commands;

import adris.altoclef.AltoClef;
import adris.altoclef.commandsystem.RawLineCommand;
import adris.altoclef.journal.JobJournal;
import java.util.List;

/**
 * {@code @resume}: continue the unfinished job saved in altoclef/jobs.json (after a disconnect or a restart).
 * <ul>
 *   <li>{@code @resume} - re-queue the saved job and the commands that were waiting behind it. If the bot is only
 *   paused ({@code @pause}), this unpauses it, as before.</li>
 *   <li>{@code @resume anyway} - start it here even though it was running in another dimension.</li>
 *   <li>{@code @resume dismiss} - forget the saved job.</li>
 *   <li>{@code @resume status} - show what is saved.</li>
 * </ul>
 */
public class ResumeCommand extends RawLineCommand {
   public ResumeCommand() {
      super("resume", "Continue the unfinished job after a disconnect: @resume, @resume anyway, @resume dismiss, @resume status", "[anyway|dismiss|status]");
   }

   @Override
   protected void callWords(AltoClef mod, List<String> words) {
      String sub = words.isEmpty() ? "" : words.get(0).toLowerCase();
      JobJournal journal = JobJournal.get();
      switch (sub) {
         case "dismiss", "forget", "clear" -> mod.log(journal.dismiss());
         case "status", "show" -> {
            JobJournal.Job job = journal.job();
            mod.log(job == null || job.lines.isEmpty() ? "No unfinished job saved for this world." : "Unfinished job: " + job.label());
         }
         case "anyway", "here" -> {
            if (journal.job() == null || journal.job().lines.isEmpty()) {
               mod.log("Nothing to resume: no unfinished job saved for this world.");
            } else if (adris.altoclef.ui.CommandDispatch.isBotBusy()) {
               mod.log("The bot is busy. Press Stop (or " + mod.getModSettings().getCommandPrefix() + "stop) first, then " + mod.getModSettings().getCommandPrefix() + "resume anyway.");
            } else {
               mod.log(journal.resume(true));
            }
         }
         case "" -> {
            if (mod.isPaused()) {
               UnPauseCommand.unpause(mod);
            } else if (journal.job() == null || journal.job().lines.isEmpty()) {
               mod.log("Nothing to resume: no unfinished job saved for this world.");
            } else if (!journal.canResume() && journal.job().dimensionEnum() == adris.altoclef.util.helpers.WorldHelper.getCurrentDimension()) {
               mod.log("The bot is busy. Press Stop (or " + mod.getModSettings().getCommandPrefix() + "stop) first, then " + mod.getModSettings().getCommandPrefix() + "resume.");
            } else {
               mod.log(journal.resume());
            }
         }
         default -> mod.log("Unknown option '" + sub + "'. Use " + mod.getModSettings().getCommandPrefix() + "resume, "
            + mod.getModSettings().getCommandPrefix() + "resume anyway, " + mod.getModSettings().getCommandPrefix() + "resume dismiss or "
            + mod.getModSettings().getCommandPrefix() + "resume status.");
      }

      this.done();
   }
}

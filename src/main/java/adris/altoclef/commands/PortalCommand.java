package adris.altoclef.commands;

import adris.altoclef.AltoClef;
import adris.altoclef.commandsystem.ArgParser;
import adris.altoclef.commandsystem.Command;
import adris.altoclef.commandsystem.args.StringArgRest;
import adris.altoclef.commandsystem.exception.CommandException;
import adris.altoclef.commandsystem.exception.RuntimeCommandException;
import adris.altoclef.portal.BuildNetherPortalTask;
import adris.altoclef.portal.PortalPlan;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.ui.CommandDispatch;
import adris.altoclef.ui.notify.Level;
import adris.altoclef.ui.notify.Notifier;

/**
 * {@code @portal [bucket|obsidian] [enter]}: build a nether portal here and light it (the K key runs plain
 * {@code @portal}). Bucket (default): cast with a water bucket and a lava bucket, the speedrun way. Obsidian: place 10
 * obsidian. {@code enter}: walk in once it is lit.
 */
public class PortalCommand extends Command {
   public PortalCommand() {
      super(
         "portal",
         "Build and light a nether portal right here: @portal [bucket|obsidian] [enter]. Bucket (default) needs a water bucket,"
            + " lava within 48 blocks and flint and steel; obsidian needs 10 obsidian. 'enter' walks in.",
         new StringArgRest("bucket|obsidian enter")
      );
   }

   /** True while a portal job is the running user task (the K key then does nothing). */
   public static boolean isRunning(AltoClef mod) {
      if (mod == null || mod.getUserTaskChain() == null || !mod.getUserTaskChain().isActive()) {
         return false;
      }

      for (Task t : mod.getUserTaskChain().getTasks()) {
         if (t instanceof BuildNetherPortalTask) {
            return true;
         }
      }

      return false;
   }

   @Override
   protected void call(AltoClef mod, ArgParser parser) throws CommandException {
      PortalPlan.Options options;
      try {
         options = PortalPlan.parseOptions(parser.get(String.class));
      } catch (IllegalArgumentException e) {
         throw new RuntimeCommandException(e.getMessage());
      }

      BuildNetherPortalTask task = new BuildNetherPortalTask(options.bucket(), options.enter());
      mod.runUserTask(task, () -> {
         // Only when it ended by itself; a stop (key, @stop, another command) stays quiet here.
         if (task.failTitle() != null) {
            String detail = task.failDetail();
            Notifier.notice(Level.ATTENTION, task.failTitle() + (detail == null || detail.isEmpty() ? "" : "\n" + detail));
         } else if (task.resultMessage() != null) {
            CommandDispatch.confirm(task.resultMessage());
         }

         this.finish();
      });
   }
}

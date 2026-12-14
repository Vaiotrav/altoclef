package adris.altoclef.commands;

import adris.altoclef.AltoClef;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.commandsystem.ArgParser;
import adris.altoclef.commandsystem.Command;
import adris.altoclef.commandsystem.args.ItemTargetArg;
import adris.altoclef.commandsystem.args.ListArg;
import adris.altoclef.commandsystem.exception.CommandException;
import adris.altoclef.smartget.SmartGetTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.ItemTarget;
import java.util.List;

public class GetCommand extends Command {
   /** Set for one run by the word "nodepot" (used by gather queues that store everything afterwards). */
   private boolean noDepot;

   public GetCommand() throws CommandException {
      super("get", "Get an item/resource (uses what you carry, then the depot, then crafts; gathers only what is missing; add nodepot to never use the depot)", new ListArg<>(new ItemTargetArg("stack"), "items"));
   }

   @Override
   public void run(AltoClef mod, String line, Runnable onFinish) throws CommandException {
      String l = line == null ? "" : line;
      this.noDepot = l.matches("(?i).*\\bnodepot\\b.*");
      if (this.noDepot) {
         l = l.replaceAll("(?i)\\s*\\bnodepot\\b", "");
      }

      super.run(mod, l, onFinish);
   }

   private void getItems(AltoClef mod, List<ItemTarget> items) {
      if (items != null && !items.isEmpty()) {
         Task targetTask;
         if (items.size() == 1) {
            targetTask = TaskCatalogue.getItemTask(items.getFirst());
         } else {
            targetTask = TaskCatalogue.getSquashedItemTask(items.toArray(new ItemTarget[0]));
         }

         if (targetTask != null) {
            // Planned: inventory, then the depot, then craft; gather only what is missing (exact amounts), tools first.
            targetTask = new SmartGetTask(items.toArray(new ItemTarget[0]), targetTask, !this.noDepot);
         }

         if (targetTask != null) {
            mod.runUserTask(targetTask, () -> this.finish());
         } else {
            this.finish();
         }
      } else {
         mod.log("You must specify at least one item!");
         this.finish();
      }
   }

   @Override
   protected void call(AltoClef mod, ArgParser parser) throws CommandException {
      List<ItemTarget> items = parser.get(List.class);
      this.getItems(mod, items);
   }

   @Override
   public String journalLine(String line) {
      return line;
   }
}

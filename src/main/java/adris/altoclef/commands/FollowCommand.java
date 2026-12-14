package adris.altoclef.commands;

import adris.altoclef.AltoClef;
import adris.altoclef.commandsystem.ArgParser;
import adris.altoclef.commandsystem.Command;
import adris.altoclef.commandsystem.args.StringArg;
import adris.altoclef.commandsystem.exception.CommandException;
import adris.altoclef.tasks.movement.FollowPlayerTask;

public class FollowCommand extends Command {
   public FollowCommand() {
      super("follow", "Follows you or someone else", new StringArg("username", null));
   }

   @Override
   protected void call(AltoClef mod, ArgParser parser) throws CommandException {
      String username = parser.get(String.class);
      if (username == null) {
         if (!mod.getButler().hasCurrentUser()) {
            mod.logWarning("No butler user currently present. Running this command with no user argument can ONLY be done via butler.");
            this.finish();
            return;
         }

         username = mod.getButler().getCurrentUser();
      }

      mod.runUserTask(new FollowPlayerTask(username), () -> this.finish());
   }

   @Override
   public boolean endsJob(String line) {
      return true;
   }
}

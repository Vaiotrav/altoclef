package adris.altoclef.commands;

import adris.altoclef.AltoClef;
import adris.altoclef.commandsystem.ArgParser;
import adris.altoclef.commandsystem.Command;
import adris.altoclef.commandsystem.args.EntityTypeArg;
import adris.altoclef.commandsystem.args.IntArg;
import adris.altoclef.commandsystem.exception.CommandException;
import adris.altoclef.commandsystem.exception.RuntimeCommandException;
import adris.altoclef.tasks.entity.HuntEntitiesTask;
import adris.altoclef.util.helpers.HuntTargets;
import net.minecraft.world.entity.EntityType;

public class HuntCommand extends Command {
   public HuntCommand() {
      super(
         "hunt",
         "Kill N mobs of a type nearby, e.g. @hunt zombie 5. Never players, villagers, golems or pets.",
         new EntityTypeArg("mob_type"),
         new IntArg("count", 1)
      );
   }

   @Override
   protected void call(AltoClef mod, ArgParser parser) throws CommandException {
      String typeName = parser.get(String.class);
      int count = parser.get(Integer.class);
      if (count < 1) {
         throw new RuntimeCommandException("Count must be at least 1");
      }

      EntityType<?> type = HuntTargets.parseHuntableType(typeName)
         .orElseThrow(() -> new RuntimeCommandException("Cannot hunt '" + typeName + "'"));
      mod.runUserTask(new HuntEntitiesTask(type, count), this::finish);
   }
}

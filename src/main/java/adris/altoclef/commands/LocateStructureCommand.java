package adris.altoclef.commands;

import adris.altoclef.AltoClef;
import adris.altoclef.commandsystem.ArgParser;
import adris.altoclef.commandsystem.Command;
import adris.altoclef.commandsystem.args.EnumArg;
import adris.altoclef.commandsystem.exception.CommandException;
import adris.altoclef.tasks.movement.GoToStrongholdPortalTask;
import adris.altoclef.tasks.movement.LocateDesertTempleTask;

public class LocateStructureCommand extends Command {
   public LocateStructureCommand() {
      super("locate_structure", "Locate a world generated structure.", new EnumArg<>("structure", LocateStructureCommand.Structure.class));
   }

   @Override
   protected void call(AltoClef mod, ArgParser parser) throws CommandException {
      LocateStructureCommand.Structure structure = parser.get(LocateStructureCommand.Structure.class);
      switch (structure) {
         case DESERT_TEMPLE:
            mod.runUserTask(new LocateDesertTempleTask(), () -> this.finish());
            break;
         case STRONGHOLD:
            mod.runUserTask(new GoToStrongholdPortalTask(1), () -> this.finish());
      }
   }

   public enum Structure {
      DESERT_TEMPLE,
      STRONGHOLD;
   }

   @Override
   public boolean endsJob(String line) {
      return true;
   }
}

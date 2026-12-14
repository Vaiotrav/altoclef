package adris.altoclef.commands;

import adris.altoclef.AltoClef;
import adris.altoclef.commandsystem.RawLineCommand;
import java.util.List;

public class FarmCommand extends RawLineCommand {
   public FarmCommand() {
      super("farm", "stub", "stub");
   }

   @Override
   protected void callWords(AltoClef mod, List<String> words) {
      this.done();
   }
}

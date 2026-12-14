package adris.altoclef.commands;

import adris.altoclef.AltoClef;
import adris.altoclef.bank.BuildFurnaceBankTask;
import adris.altoclef.bank.FurnaceBank;
import adris.altoclef.commandsystem.RawLineCommand;
import java.util.List;
import net.minecraft.core.BlockPos;

/** {@code @furnaces} status | {@code @furnaces build [n]} | {@code @furnaces forget}. */
public class FurnacesCommand extends RawLineCommand {
   public FurnacesCommand() {
      super("furnaces", "Furnace bank: @furnaces (status) | @furnaces build [n=16] | @furnaces forget", "status | build [n] | forget");
   }

   @Override
   protected void callWords(AltoClef mod, List<String> words) {
      String sub = words.isEmpty() ? "status" : words.get(0);
      switch (sub) {
         case "build" -> {
            int n = parseInt(words, 1, 16);
            if (n < 1 || n > 64) {
               mod.log("Use 1-64 furnaces.");
               this.done();
               return;
            }

            mod.log("Building a furnace bank of " + n + " furnaces + 1 chest, starting 2 blocks in front of you.");
            mod.runUserTask(new BuildFurnaceBankTask(n), this::done);
         }
         case "forget" -> {
            mod.log(FurnaceBank.get().forget() ? "Furnace bank forgotten (blocks are left in place)." : "No furnace bank saved for this world.");
            this.done();
         }
         default -> {
            status(mod);
            this.done();
         }
      }
   }

   public static void status(AltoClef mod) {
      FurnaceBank bank = FurnaceBank.get();
      if (!bank.exists()) {
         mod.log("No furnace bank in this world. Stand on flat ground, face along the row and run " + mod.getModSettings().getCommandPrefix() + "furnaces build 16.");
         return;
      }

      List<BlockPos> furnaces = bank.furnaces();
      BlockPos c = bank.center().orElse(BlockPos.ZERO);
      String dist = bank.inBankDimension() && mod.getPlayer() != null
         ? (int)Math.sqrt(c.distToCenterSqr(mod.getPlayer().position())) + " blocks away"
         : "other dimension";
      mod.log("Furnace bank: " + furnaces.size() + " furnaces, " + bank.chests().size() + " chest(s) around " + c.toShortString()
         + " (" + bank.dimension().map(Enum::name).orElse("?").toLowerCase() + ", " + dist + ")"
         + (bank.usableFromHere(mod) ? "; used for smelting from here." : "; not used from here (over " + (int)FurnaceBank.AUTO_USE_RANGE + " blocks or other dimension)."));
      int busy = 0;
      int out = 0;
      for (BlockPos p : furnaces) {
         FurnaceBank.FurnaceState st = bank.state(p);
         if (st != null) {
            busy += st.input.isEmpty() ? 0 : 1;
            out += st.output.getCount();
         }
      }

      mod.log("  Last seen: " + busy + " cooking, " + out + " items waiting in outputs.");
      FurnaceBank.SmeltJob job = bank.job();
      if (job != null) {
         mod.log("  Smelt job: " + job.name + " " + job.collected + "/" + job.target);
      }
   }

   @Override
   public String journalLine(String line) {
      return subCommand(line).equals("build") ? line : null;
   }
}

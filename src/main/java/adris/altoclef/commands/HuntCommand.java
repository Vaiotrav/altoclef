package adris.altoclef.commands;

import adris.altoclef.AltoClef;
import adris.altoclef.commandsystem.ArgParser;
import adris.altoclef.commandsystem.Command;
import adris.altoclef.commandsystem.args.ChoiceArg;
import adris.altoclef.commandsystem.args.CountOrAllArg;
import adris.altoclef.commandsystem.args.EntityTypeArg;
import adris.altoclef.commandsystem.args.IntArg;
import adris.altoclef.commandsystem.exception.CommandException;
import adris.altoclef.commandsystem.exception.RuntimeCommandException;
import adris.altoclef.tasks.entity.HuntEntitiesTask;
import adris.altoclef.ui.CommandDispatch;
import adris.altoclef.util.helpers.HuntTargets;
import net.minecraft.world.entity.EntityType;

/**
 * {@code @hunt <mob|hostile> [count|all] [radius] [drops|nodrops]}
 * <ul>
 *   <li>count: exact number of kills; leave it off or say "all" to kill every one within the radius, then stop.</li>
 *   <li>radius: blocks around where the hunt starts, default 48.</li>
 *   <li>"hostile": any hostile mob (never endermen, zombified piglins, piglins, the warden or bosses).</li>
 * </ul>
 * Ends with a toast and a chat line saying what happened. Never players, villagers, traders, golems, pets or named mobs.
 */
public class HuntCommand extends Command {
   public HuntCommand() {
      super(
         "hunt",
         "Kill mobs nearby: @hunt <mob|hostile> [count|all] [radius] [drops|nodrops], e.g. @hunt zombie 5, @hunt hostile all 32."
            + " Never players, villagers, golems, pets or named mobs.",
         new EntityTypeArg("mob_type"),
         new CountOrAllArg("count", CountOrAllArg.ALL),
         new IntArg("radius", (int)HuntEntitiesTask.DEFAULT_RADIUS),
         new ChoiceArg("drops", "drops", "drops", "nodrops")
      );
   }

   /** Build the hunt from command words; shared with the UI so both agree on names and defaults. */
   public static HuntEntitiesTask.Options options(String mob, int count, int radius, boolean collectDrops) throws CommandException {
      HuntEntitiesTask.Options options;
      if (HuntTargets.isHostileKeyword(mob)) {
         options = HuntEntitiesTask.Options.hostile();
      } else {
         EntityType<?> type = HuntTargets.parseHuntableType(mob).orElseThrow(() -> new RuntimeCommandException("Cannot hunt '" + mob + "'"));
         options = HuntEntitiesTask.Options.ofType(type);
      }

      if (radius < 4 || radius > 256) {
         throw new RuntimeCommandException("Radius must be between 4 and 256 blocks");
      }

      return options.count(count).radius(radius).collectDrops(collectDrops);
   }

   @Override
   protected void call(AltoClef mod, ArgParser parser) throws CommandException {
      String mob = parser.get(String.class);
      int count = parser.get(Integer.class);
      int radius = parser.get(Integer.class);
      boolean drops = !"nodrops".equals(parser.get(String.class));
      HuntEntitiesTask task = new HuntEntitiesTask(options(mob, count, radius, drops));
      mod.runUserTask(task, () -> {
         // Only when the hunt ended by itself; a stop (key, @stop, another command) stays quiet here.
         if (task.isFinished() && task.getResultMessage() != null) {
            CommandDispatch.confirm(task.getResultMessage());
         }

         this.finish();
      });
   }

   @Override
   public String journalLine(String line) {
      return line;
   }
}

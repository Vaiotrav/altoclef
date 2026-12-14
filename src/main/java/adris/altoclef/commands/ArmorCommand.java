package adris.altoclef.commands;

import adris.altoclef.AltoClef;
import adris.altoclef.commandsystem.ArgParser;
import adris.altoclef.commandsystem.Command;
import adris.altoclef.commandsystem.args.EnumArg;
import adris.altoclef.commandsystem.exception.CommandException;
import adris.altoclef.tasks.misc.EquipArmorTask;
import adris.altoclef.util.helpers.ItemHelper;
import net.minecraft.world.item.Item;

/** {@code @armor diamond}: obtain (if needed) and wear a full set of one material. */
public class ArmorCommand extends Command {
   public ArmorCommand() {
      super("armor", "Get and wear a full armor set: @armor <leather|iron|gold|diamond|netherite>", new EnumArg<>("material", ArmorMaterial.class));
   }

   public static Item[] setFor(ArmorMaterial material) {
      return switch (material) {
         case leather -> ItemHelper.LEATHER_ARMORS;
         case iron -> ItemHelper.IRON_ARMORS;
         case gold -> ItemHelper.GOLDEN_ARMORS;
         case diamond -> ItemHelper.DIAMOND_ARMORS;
         case netherite -> ItemHelper.NETHERITE_ARMORS;
      };
   }

   @Override
   protected void call(AltoClef mod, ArgParser parser) throws CommandException {
      ArmorMaterial material = parser.get(ArmorMaterial.class);
      mod.log("Getting and equipping full " + material + " armor.");
      mod.runUserTask(new EquipArmorTask(setFor(material)), this::finish);
   }

   public enum ArmorMaterial {
      leather,
      iron,
      gold,
      diamond,
      netherite
   }

   @Override
   public String journalLine(String line) {
      return line;
   }
}

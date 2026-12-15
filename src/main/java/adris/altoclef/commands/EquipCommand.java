package adris.altoclef.commands;

import adris.altoclef.AltoClef;
import adris.altoclef.commandsystem.ArgParser;
import adris.altoclef.commandsystem.Command;
import adris.altoclef.commandsystem.StringReader;
import adris.altoclef.commandsystem.args.Arg;
import adris.altoclef.commandsystem.args.CataloguedItemArg;
import adris.altoclef.commandsystem.args.ListArg;
import adris.altoclef.commandsystem.exception.BadCommandSyntaxException;
import adris.altoclef.commandsystem.exception.CommandException;
import adris.altoclef.commandsystem.exception.RuntimeCommandException;
import adris.altoclef.tasks.misc.EquipArmorTask;
import adris.altoclef.util.ItemTarget;
import adris.altoclef.util.helpers.ItemHelper;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;

public class EquipCommand extends Command {
   public EquipCommand() {
      super(
         "equip",
         "Equips items",
         new ListArg<>(new EquipCommand.EquipmentItemArg("equipment"), "[equippable_items]")
            .addAlias("leather", names(ItemHelper.LEATHER_ARMORS))
            .addAlias("iron", names(ItemHelper.IRON_ARMORS))
            .addAlias("gold", names(ItemHelper.GOLDEN_ARMORS))
            .addAlias("diamond", names(ItemHelper.DIAMOND_ARMORS))
            .addAlias("netherite", names(ItemHelper.NETHERITE_ARMORS))
      );
   }

   @Override
   protected void call(AltoClef mod, ArgParser parser) throws CommandException {
      // The list holds catalogue names (Strings), not ItemTargets: casting them threw ClassCastException.
      List<?> raw = parser.get(List.class);
      List<ItemTarget> items = new ArrayList<>();
      for (Object o : raw) {
         ItemTarget t = toTarget(o);
         if (t == null) {
            throw new RuntimeCommandException("Unknown item '" + o + "'");
         }

         items.add(t);
      }

      if (items.isEmpty()) {
         throw new RuntimeCommandException("Name something to equip, e.g. @equip diamond");
      }

      for (ItemTarget target : items) {
         for (Item item : target.getMatches()) {
            if (!(adris.altoclef.multiversion.item.ItemHelper.equipmentOf(item).isPresent())) {
               throw new RuntimeCommandException("'" + item.toString().toUpperCase() + "' cannot be equipped!");
            }
         }
      }

      EquipArmorTask var10001 = new EquipArmorTask(items.toArray(new ItemTarget[0]));
      EquipCommand var10 = this;
      mod.runUserTask(var10001, () -> var10.finish());
   }

   private static List<String> names(Item[] items) {
      return Arrays.stream(items).map(i -> BuiltInRegistries.ITEM.getKey(i).getPath()).toList();
   }

   /** A list entry as an ItemTarget: an ItemTarget as is, a catalogue name, or an item id. */
   static ItemTarget toTarget(Object o) {
      if (o instanceof ItemTarget t) {
         return t;
      }

      if (o instanceof Item item) {
         return new ItemTarget(item, 1);
      }

      if (o == null) {
         return null;
      }

      String s = o.toString().trim();
      ItemTarget t = new ItemTarget(s, 1);
      if (!t.isEmpty()) {
         return t;
      }

      Identifier id = Identifier.tryParse(s.contains(":") ? s : "minecraft:" + s);
      if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
         return new ItemTarget(BuiltInRegistries.ITEM.getValue(id), 1);
      }

      return null;
   }

   private static class EquipmentItemArg extends CataloguedItemArg {
      public EquipmentItemArg(String name) {
         super(name);
      }

      @Override
      protected Arg.StringParser<String> getParser() {
         return this::parseLocal;
      }

      private String parseLocal(StringReader reader) throws CommandException {
         Arg.StringParser<String> parentParser = super.getParser();
         Arg.ParseResult result = getSupplied(reader.copy(), parentParser);
         if (result == Arg.ParseResult.NOT_FINISHED) {
            String first = reader.peek();
            if (this.getSuggestions(null).noneMatch(s -> s.startsWith(first))) {
               throw new BadCommandSyntaxException("Not equipment named '" + first + "' exists");
            }
         }

         String parsed = parentParser.parse(reader);
         if (!isEquipment(parsed)) {
            throw new BadCommandSyntaxException("Item '" + parsed + "' is not an equipment");
         } else {
            return parsed;
         }
      }

      @Override
      public Stream<String> getSuggestions(StringReader reader) {
         return super.getSuggestions(reader).filter(EquipCommand.EquipmentItemArg::isEquipment);
      }

      private static boolean isEquipment(String cataloguedItem) {
         return Arrays.stream(new ItemTarget(cataloguedItem).getMatches()).anyMatch(i -> adris.altoclef.multiversion.item.ItemHelper.equipmentOf(i).isPresent());
      }
   }
}

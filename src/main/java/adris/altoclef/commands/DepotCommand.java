package adris.altoclef.commands;

import adris.altoclef.AltoClef;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.commandsystem.RawLineCommand;
import adris.altoclef.depot.Depot;
import adris.altoclef.depot.DepotExpandTask;
import adris.altoclef.depot.DepotFetchTask;
import adris.altoclef.depot.DepotScanTask;
import adris.altoclef.depot.DepotSortTask;
import adris.altoclef.depot.DepotStoreTask;
import adris.altoclef.depot.plan.ItemCategory;
import adris.altoclef.smartget.plan.FetchAmounts;
import adris.altoclef.util.ItemTarget;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * {@code @depot}: the depot, the chests and barrels around one spot that the bot stores into and takes from.
 *
 * <pre>
 * @depot                     status: where, how full, what it holds most of
 * @depot set [radius]        use every chest and barrel within radius (default 8) of you
 * @depot scan                open every container once to read what it holds
 * @depot deposit [all|item]  store your inventory (all but the keep-list) or every stack of some items
 * @depot fetch item [count]  take items out; never gathers (count defaults to 1 for tools, armor and weapons,
 *                            otherwise to what the depot holds, up to one stack)
 * @depot expand [n]          craft and place n more double chests in a wall next to the depot
 * @depot sort                give each container a section, move items there and put signs on top
 * @depot forget              forget the depot here (the chests stay)
 * </pre>
 */
public class DepotCommand extends RawLineCommand {
   public DepotCommand() {
      super("depot", "Storage depot: @depot | set [radius] | scan | deposit [all|item...] | fetch item [count] | expand [n] | sort | forget",
         "set [radius] | scan | deposit [all|item...] | fetch item [count] | expand [n] | sort | forget");
   }

   @Override
   protected void callWords(AltoClef mod, List<String> words) {
      String sub = words.isEmpty() ? "status" : words.get(0).toLowerCase(Locale.ROOT);
      String p = mod.getModSettings().getCommandPrefix();
      switch (sub) {
         case "set" -> {
            int radius = parseInt(words, 1, Depot.DEFAULT_RADIUS);
            if (radius < 1 || radius > 32) {
               mod.log("The depot radius is 1 to 32 blocks (default " + Depot.DEFAULT_RADIUS + ").");
               this.done();
               return;
            }

            BlockPos here = mod.getPlayer().blockPosition();
            List<Depot.Box> found = Depot.detect(mod, here, radius);
            if (found.isEmpty()) {
               mod.log("No chests or barrels within " + radius + " blocks of you. Stand among your storage chests (or place a few) and try "
                  + p + "depot set again, or a larger radius: " + p + "depot set 16.");
               this.done();
               return;
            }

            Depot.DepotData d = Depot.get().set(mod, here, radius);
            int slots = d.containers.stream().mapToInt(b -> b.slots).sum();
            mod.log("Depot set at " + here.toShortString() + ": " + d.containers.size() + " containers (" + slots + " slots) within " + radius
               + " blocks. Reading the ones not seen yet...");
            mod.runUserTask(new DepotScanTask(true), () -> {
               mod.log("Depot ready: " + Depot.get().boxes().size() + " containers, " + Depot.get().freeSlots() + " free slots. "
                  + p + "depot sort sorts it, " + p + "depot deposit stores your inventory.");
               this.done();
            });
         }
         case "scan", "read", "refresh" -> {
            if (this.needsDepot(mod)) {
               return;
            }

            mod.runUserTask(new DepotScanTask(false), () -> {
               mod.log("Depot scanned: " + Depot.get().boxes().size() + " containers, " + Depot.get().freeSlots() + " free slots, "
                  + Depot.get().totals().size() + " kinds of items.");
               this.done();
            });
         }
         case "deposit", "store", "put" -> {
            if (this.needsDepot(mod)) {
               return;
            }

            List<String> rest = words.subList(1, words.size());
            if (rest.isEmpty() || rest.size() == 1 && rest.get(0).equalsIgnoreCase("all")) {
               mod.runUserTask(DepotStoreTask.all(), this::done);
               return;
            }

            Set<Item> items = new LinkedHashSet<>();
            for (String w : rest) {
               Item[] matches = itemsFor(w);
               if (matches.length == 0) {
                  mod.log("Unknown item \"" + w + "\". Use item names like cobblestone, iron_ingot or log (or " + p + "depot deposit all).");
                  this.done();
                  return;
               }

               items.addAll(Arrays.asList(matches));
            }

            mod.runUserTask(DepotStoreTask.items(items.toArray(Item[]::new)), this::done);
         }
         case "fetch", "take", "get" -> {
            if (this.needsDepot(mod)) {
               return;
            }

            if (words.size() < 2) {
               mod.log("Say what to fetch: " + p + "depot fetch iron_ingot 32 (or pick it in the H screen, Depot tab).");
               this.done();
               return;
            }

            Item[] matches = itemsFor(words.get(1));
            if (matches.length == 0) {
               mod.log("Unknown item \"" + words.get(1) + "\". Use item names like iron_ingot, oak_log or log.");
               this.done();
               return;
            }

            int inDepot = Depot.get().count(matches);
            int unknown = Depot.get().unknownCount();
            // No count: 1 for tools, armor and weapons, otherwise what the depot has, up to a stack.
            int count = parseInt(words, 2, FetchAmounts.defaultAmount(matches[0].getDefaultMaxStackSize(), inDepot, unknown));
            if (count < 1) {
               mod.log("The count must be at least 1.");
               this.done();
               return;
            }

            if (inDepot <= 0 && unknown == 0) {
               mod.log("The depot has no " + words.get(1) + " (as far as it knows; " + p + "depot scan reads every container again).");
               this.done();
               return;
            }

            // A fetch takes what the depot has and stops: it never gathers the rest.
            FetchAmounts.Decision decision = FetchAmounts.decide(count, inDepot, unknown);
            if (decision.shortfall()) {
               mod.log(decision.shortfallText(words.get(1).replace('_', ' ')));
            }

            int have = mod.getItemStorage().getItemCountInventoryOnly(matches);
            int want = have + decision.take();
            ItemTarget target = TaskCatalogue.taskExists(words.get(1)) ? new ItemTarget(words.get(1), want) : new ItemTarget(matches, want);
            mod.runUserTask(new DepotFetchTask(target), this::done);
         }
         case "expand", "grow" -> {
            if (this.needsDepot(mod)) {
               return;
            }

            int n = parseInt(words, 1, 1);
            if (n < 1 || n > 16) {
               mod.log("Expand by 1 to 16 double chests at a time.");
               this.done();
               return;
            }

            mod.runUserTask(new DepotExpandTask(n).journal("depot expand " + n), this::done);
         }
         case "sort" -> {
            if (this.needsDepot(mod)) {
               return;
            }

            mod.runUserTask(new DepotSortTask(), this::done);
         }
         case "forget" -> {
            if (!Depot.get().exists()) {
               mod.log("There is no depot in this dimension.");
            } else {
               Depot.get().forget();
               mod.log("Depot forgotten (the chests and their contents stay). " + p + "depot set makes a new one.");
            }

            this.done();
         }
         case "status", "info" -> {
            status(mod);
            this.done();
         }
         default -> {
            mod.log("Unknown: " + p + "depot " + sub + ". Use " + p + "depot, set [radius], scan, deposit [all|item], fetch item [count], expand [n], sort or forget.");
            this.done();
         }
      }
   }

   private boolean needsDepot(AltoClef mod) {
      if (!Depot.get().exists()) {
         mod.log(Depot.missingMessage());
         this.done();
         return true;
      }

      return false;
   }

   /** Items for a name: a catalogue name (log, planks, iron_ingot ...) or any item id. */
   public static Item[] itemsFor(String name) {
      String n = name.toLowerCase(Locale.ROOT).replace("minecraft:", "");
      if (TaskCatalogue.taskExists(n)) {
         Item[] m = TaskCatalogue.getItemMatches(n);
         if (m != null && m.length > 0) {
            return m;
         }
      }

      Item item = Depot.item(n);
      return item == Items.AIR ? new Item[0] : new Item[]{item};
   }

   public static void status(AltoClef mod) {
      String p = mod.getModSettings().getCommandPrefix();
      Depot depot = Depot.get();
      if (!depot.exists()) {
         mod.log(Depot.missingMessage());
         return;
      }

      Depot.DepotData d = depot.data().get();
      double dist = depot.distance();
      int range = mod.getModSettings().getDepotRange();
      mod.log("Depot at " + d.centerPos().toShortString() + " (" + (int)dist + " blocks away): " + d.containers.size() + " containers, "
         + depot.freeSlots() + " of " + depot.capacity() + " slots free" + (depot.unknownCount() > 0 ? ", " + depot.unknownCount() + " never opened" : "")
         + (depot.usable() ? "." : range <= 0 ? "; not used automatically (depotRange 0)." : "; too far to be used automatically (depotRange " + range + ")."));
      Map<String, Integer> totals = depot.totals();
      if (totals.isEmpty()) {
         mod.log("  Empty (as far as it knows). " + p + "depot deposit stores your inventory.");
      } else {
         List<Map.Entry<String, Integer>> top = new ArrayList<>(totals.entrySet());
         top.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
         StringBuilder sb = new StringBuilder("  Most: ");
         for (int i = 0; i < Math.min(8, top.size()); i++) {
            if (i > 0) {
               sb.append(", ");
            }

            sb.append(top.get(i).getValue()).append(' ').append(top.get(i).getKey());
         }

         mod.log(sb.append(top.size() > 8 ? " (+" + (top.size() - 8) + " more kinds)" : "").toString());
      }

      Map<ItemCategory, int[]> sections = new EnumMap<>(ItemCategory.class);
      for (Depot.Box b : d.containers) {
         if (b.label() != null) {
            int[] s = sections.computeIfAbsent(b.label(), k -> new int[2]);
            s[0]++;
            s[1] += b.freeOrGuess();
         }
      }

      if (!sections.isEmpty()) {
         StringBuilder sb = new StringBuilder("  Sections: ");
         sections.forEach((c, s) -> sb.append(c.label).append(' ').append(s[0]).append(" (").append(s[1]).append(" free), "));
         mod.log(sb.substring(0, sb.length() - 2));
      }
   }

   /** Name for chat: "64 iron ingot". */
   public static String describe(String id, int count) {
      Item item = Depot.item(id);
      return count + " " + (item == Items.AIR ? id : new ItemStack(item).getHoverName().getString());
   }

   @Override
   public String journalLine(String line) {
      return switch (subCommand(line)) {
         // Fetching is quick and counts on what you carry at the start, so it is not resumed.
         case "scan", "read", "refresh", "deposit", "store", "put", "expand", "grow", "sort" -> line;
         default -> null;
      };
   }
}

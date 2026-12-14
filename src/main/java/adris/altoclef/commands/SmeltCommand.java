package adris.altoclef.commands;

import adris.altoclef.AltoClef;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.bank.BankSmeltTask;
import adris.altoclef.bank.FurnaceBank;
import adris.altoclef.commandsystem.RawLineCommand;
import adris.altoclef.depot.Depot;
import adris.altoclef.depot.StoreAfterTask;
import adris.altoclef.tasksystem.Task;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import net.minecraft.world.item.Item;

/**
 * {@code @smelt <item> <count>}: smelt at the furnace bank (split over all furnaces), {@code @smelt resume},
 * {@code @smelt status}. Without a bank in this dimension it falls back to AltoClef's single-furnace smelting.
 */
public class SmeltCommand extends RawLineCommand {
   public SmeltCommand() {
      super("smelt", "Smelt at the furnace bank: @smelt <item> <count> (e.g. @smelt iron_ingot 192) | @smelt resume | @smelt status", "item count | resume | status");
   }

   /** Resolve "iron" -> iron_ingot, "glass" -> glass, etc. */
   public static Optional<TaskCatalogue.SmeltRecipe> resolve(String name) {
      Optional<TaskCatalogue.SmeltRecipe> r = TaskCatalogue.getSmeltRecipe(name);
      if (r.isEmpty()) {
         r = TaskCatalogue.getSmeltRecipe(name + "_ingot");
      }

      if (r.isEmpty()) {
         r = TaskCatalogue.getSmeltRecipe("cooked_" + name);
      }

      return r;
   }

   public static Item[] materialItems(TaskCatalogue.SmeltRecipe recipe) {
      List<Item> items = new ArrayList<>(Arrays.asList(TaskCatalogue.getItemMatches(recipe.materials())));
      items.addAll(Arrays.asList(recipe.optionalMaterials()));
      return items.toArray(Item[]::new);
   }

   @Override
   protected void callWords(AltoClef mod, List<String> words) {
      String prefix = mod.getModSettings().getCommandPrefix();
      if (words.isEmpty() || words.get(0).equals("status")) {
         FurnaceBank.SmeltJob job = FurnaceBank.get().job();
         mod.log(job == null ? "No smelt job. Usage: " + prefix + "smelt <item> <count>" : "Smelt job: " + job.name + " " + job.collected + "/" + job.target);
         this.done();
         return;
      }

      if (words.get(0).equals("resume")) {
         FurnaceBank.SmeltJob job = FurnaceBank.get().job();
         if (job == null || job.done()) {
            mod.log("No smelt job to resume.");
            this.done();
            return;
         }

         if (!FurnaceBank.get().exists() || !FurnaceBank.get().inBankDimension()) {
            mod.log("The furnace bank is not in this dimension; can't resume.");
            this.done();
            return;
         }

         mod.runUserTask(smeltJob(mod, job), this::done);
         return;
      }

      String name = words.get(0);
      int count = parseInt(words, 1, 1);
      Optional<TaskCatalogue.SmeltRecipe> recipe = resolve(name);
      if (recipe.isEmpty() || count < 1) {
         mod.log("Can't smelt '" + name + "'. Examples: iron_ingot, gold_ingot, copper_ingot, glass, charcoal, stone, smooth_stone, cooked_beef.");
         this.done();
         return;
      }

      TaskCatalogue.SmeltRecipe r = recipe.get();
      if (!FurnaceBank.get().exists() || !FurnaceBank.get().inBankDimension()) {
         int have = mod.getItemStorage().getItemCount(r.outputs());
         mod.log("No furnace bank in this dimension: smelting " + count + " " + r.name() + " with a single furnace (" + prefix + "furnaces build to make one).");
         mod.runUserTask(TaskCatalogue.getItemTask(r.name(), have + count), this::done);
         return;
      }

      FurnaceBank.SmeltJob job = new FurnaceBank.SmeltJob(r.name(), r.outputs(), r.materials(), materialItems(r), count);
      FurnaceBank.get().setJob(job);
      mod.log("Smelting " + count + " " + r.name() + " at the furnace bank (" + FurnaceBank.get().furnaces().size() + " furnaces)"
         + (mod.getModSettings().isDepotStoreSmelted() && Depot.get().usable() ? "; the result goes to the depot." : "."));
      mod.runUserTask(smeltJob(mod, job), this::done);
   }

   /** The bank smelt job; when it finishes, what it made goes to the depot (setting depotStoreSmelted). */
   private static Task smeltJob(AltoClef mod, FurnaceBank.SmeltJob job) {
      Task smelt = new BankSmeltTask(job, true);
      if (!mod.getModSettings().isDepotStoreSmelted()) {
         return smelt;
      }

      return new StoreAfterTask(smelt, job::done, job.name.replace('_', ' '), job.outputs);
   }

   /** {@code @smelt resume} is saved as the remaining amount, so a restart (which loses the in-memory job) still continues. */
   @Override
   public String journalLine(String line) {
      String sub = subCommand(line);
      if (sub.isEmpty() || sub.equals("status")) {
         return null;
      }

      if (sub.equals("resume")) {
         FurnaceBank.SmeltJob job = FurnaceBank.get().job();
         return job == null || job.done() ? null : "smelt " + job.name + " " + Math.max(1, job.target - job.collected);
      }

      return line;
   }
}

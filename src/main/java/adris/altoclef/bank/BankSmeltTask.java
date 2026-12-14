package adris.altoclef.bank;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.commandsystem.CommandQueue;
import adris.altoclef.depot.Depot;
import adris.altoclef.depot.DepotFetchTask;
import adris.altoclef.smartget.WorkArea;
import adris.altoclef.tasks.InteractWithBlockTask;
import adris.altoclef.tasks.movement.GetToBlockTask;
import adris.altoclef.tasks.resources.CollectFuelTask;
import adris.altoclef.tasks.slot.EnsureFreeInventorySlotTask;
import adris.altoclef.tasks.slot.MoveItemToSlotFromInventoryTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.ItemTarget;
import adris.altoclef.util.helpers.ItemHelper;
import adris.altoclef.util.helpers.StorageHelper;
import adris.altoclef.util.slots.FurnaceSlot;
import adris.altoclef.util.slots.Slot;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/**
 * Smelts at the furnace bank: splits the input evenly across every bank furnace, fuels each one, and comes back
 * to collect the output (refilling while more is needed).
 *
 * <p>Two modes:</p>
 * <ul>
 *    <li>job mode ({@code @smelt}): counts items taken out of the furnaces against {@link FurnaceBank.SmeltJob};
 *    while everything cooks and other commands are queued, it re-queues {@code @smelt resume} and finishes so the
 *    queue can run;</li>
 *    <li>inventory mode (AltoClef's own smelting via SmeltInFurnaceTask): done once the inventory holds the target.</li>
 * </ul>
 */
public class BankSmeltTask extends Task {
   private static final Item[] FUELS_PREFERRED = new Item[]{Items.COAL, Items.CHARCOAL, Items.COAL_BLOCK};
   private final Item[] outputs;
   private final String materialsName;
   private final Item[] materialItems;
   private final int inventoryTarget;
   private final FurnaceBank.SmeltJob job;
   private final boolean allowYield;
   private final String label;
   private boolean yielded;
   private BlockPos openTarget;
   private Task moveTask;
   private int ticksSinceClick = 100;
   private int overlayTicks;
   private boolean warnedMissing;
   private DepotFetchTask depotMaterials;
   private boolean depotMaterialsTried;

   /** Job mode. */
   public BankSmeltTask(FurnaceBank.SmeltJob job, boolean allowYield) {
      this.outputs = job.outputs;
      this.materialsName = job.materials;
      this.materialItems = job.materialItems;
      this.inventoryTarget = -1;
      this.job = job;
      this.allowYield = allowYield;
      this.label = displayName(job.name);
   }

   /** Inventory mode: have {@code target} of {@code outputs} in the inventory. */
   public BankSmeltTask(Item[] outputs, String materialsName, Item[] materialItems, int target) {
      this.outputs = outputs;
      this.materialsName = materialsName;
      this.materialItems = materialItems;
      this.inventoryTarget = target;
      this.job = null;
      this.allowYield = false;
      this.label = displayName(outputs.length > 0 ? ItemHelper.stripItemName(outputs[0]) : "item");
   }

   /** "iron_ingot" -> "iron", "cooked_beef" -> "cooked beef". */
   public static String displayName(String name) {
      String s = name;
      if (s.endsWith("_ingot")) {
         s = s.substring(0, s.length() - "_ingot".length());
      }

      return s.replace('_', ' ');
   }

   private AltoClef mod() {
      return AltoClef.getInstance();
   }

   // ------------------------------------------------------------ bookkeeping

   private int stillNeeded() {
      if (this.job != null) {
         return Math.max(0, this.job.target - this.job.collected);
      }

      return Math.max(0, this.inventoryTarget - this.mod().getItemStorage().getItemCount(this.outputs));
   }

   private int progressDone() {
      if (this.job != null) {
         return this.job.collected;
      }

      return Math.min(this.inventoryTarget, this.mod().getItemStorage().getItemCount(this.outputs));
   }

   private int progressTarget() {
      return this.job != null ? this.job.target : this.inventoryTarget;
   }

   private boolean isMaterial(Item item) {
      return Arrays.asList(this.materialItems).contains(item);
   }

   private boolean isOutput(Item item) {
      return Arrays.asList(this.outputs).contains(item);
   }

   private List<BlockPos> furnaces() {
      return FurnaceBank.get().furnaces();
   }

   private int inputsInFurnaces() {
      int total = 0;
      for (BlockPos pos : this.furnaces()) {
         FurnaceBank.FurnaceState st = FurnaceBank.get().state(pos);
         if (st != null && this.isMaterial(st.input.getItem())) {
            total += st.input.getCount();
         }
      }

      return total;
   }

   private int outputsInFurnaces() {
      int total = 0;
      for (BlockPos pos : this.furnaces()) {
         FurnaceBank.FurnaceState st = FurnaceBank.get().state(pos);
         if (st != null && this.isOutput(st.output.getItem())) {
            total += st.output.getCount();
         }
      }

      return total;
   }

   private int remainingToLoad() {
      return Math.max(0, this.stillNeeded() - this.inputsInFurnaces() - this.outputsInFurnaces());
   }

   private int perFurnaceShare() {
      int n = Math.max(1, this.furnaces().size());
      int total = this.remainingToLoad() + this.inputsInFurnaces();
      return Math.min(64, (total + n - 1) / n);
   }

   private int materialsInInventory() {
      return this.mod().getItemStorage().getItemCountInventoryOnly(this.materialItems);
   }

   private static double fuelValue(Item item) {
      return ItemHelper.getFuelAmount(item);
   }

   private static boolean isBankFuel(Item item) {
      return Arrays.asList(FUELS_PREFERRED).contains(item) || Arrays.asList(ItemHelper.PLANKS).contains(item);
   }

   private double inventoryFuel() {
      double total = 0.0;
      for (ItemStack stack : this.mod().getItemStorage().getItemStacksPlayerInventory(false)) {
         if (isBankFuel(stack.getItem())) {
            total += fuelValue(stack.getItem()) * stack.getCount();
         }
      }

      return total;
   }

   private static double coverage(FurnaceBank.FurnaceState st) {
      return st.burnLeft + (st.fuel.isEmpty() ? 0.0 : fuelValue(st.fuel.getItem()) * st.fuel.getCount()) + st.cookProgress;
   }

   private double fuelStillNeededInFurnaces(int extraInput) {
      double need = 0.0;
      for (BlockPos pos : this.furnaces()) {
         FurnaceBank.FurnaceState st = FurnaceBank.get().state(pos);
         if (st != null && st.input.getCount() > 0) {
            need += Math.max(0.0, st.input.getCount() - coverage(st));
         }
      }

      return need + extraInput;
   }

   private boolean isBankFurnaceOpen() {
      if (!(this.mod().getPlayer().containerMenu instanceof FurnaceMenu)) {
         return false;
      }

      Optional<BlockPos> last = this.mod().getItemStorage().getLastBlockPosInteraction();
      return last.isPresent() && this.furnaces().contains(last.get());
   }

   // ------------------------------------------------------------ task

   @Override
   protected void onStart() {
      AltoClef mod = this.mod();
      mod.getBehaviour().push();
      mod.getBehaviour().addProtectedItems(this.materialItems);
      mod.getBehaviour().addProtectedItems(FUELS_PREFERRED);
      mod.getBehaviour().addProtectedItems(ItemHelper.PLANKS);
      mod.getBehaviour().avoidBlockBreaking(pos -> FurnaceBank.get().isProtected(pos));
      this.yielded = false;
      this.moveTask = null;
      this.openTarget = null;
      this.depotMaterials = null;
      this.depotMaterialsTried = false;
   }

   @Override
   protected Task onTick() {
      AltoClef mod = this.mod();
      this.showOverlay();
      this.ticksSinceClick++;
      if (!FurnaceBank.get().exists() || this.furnaces().isEmpty()) {
         this.setDebugState("No furnace bank");
         return null;
      }

      if (this.isBankFurnaceOpen()) {
         return this.handleOpenFurnace();
      }

      this.moveTask = null;
      if (this.stillNeeded() <= 0) {
         this.setDebugState("Done");
         return null;
      }

      if (!FurnaceBank.get().inBankDimension()) {
         this.setDebugState("Furnace bank is in another dimension");
         return null;
      }

      int remaining = this.remainingToLoad();
      int haveMaterials = this.materialsInInventory();
      // Fuel for what we are about to load (plus anything already loaded but not covered).
      int toLoadNow = Math.min(remaining, haveMaterials);
      double fuelNeed = this.fuelStillNeededInFurnaces(toLoadNow);
      if (toLoadNow > 0 && this.inventoryFuel() + 0.01 < fuelNeed) {
         // Exactly the coal that is missing (1 per 8 smelts), from the depot first.
         this.setDebugState("Getting fuel for " + (int)Math.ceil(fuelNeed) + " smelts");
         return new CollectFuelTask(fuelNeed);
      }

      BlockPos next = this.pickFurnaceToVisit(remaining, haveMaterials);
      if (next != null) {
         this.openTarget = next;
         if (!(mod.getWorld().getBlockState(next).getBlock() == Blocks.FURNACE) && mod.getChunkTracker().isChunkLoaded(next)) {
            if (!this.warnedMissing) {
               this.warnedMissing = true;
               Debug.logWarning("Bank furnace at " + next.toShortString() + " is missing; skipping it. Rebuild with @furnaces build.");
            }

            FurnaceBank.FurnaceState empty = new FurnaceBank.FurnaceState();
            empty.input = new ItemStack(Items.BARRIER);
            empty.seenAtMs = Long.MAX_VALUE / 2;
            FurnaceBank.get().putState(next, empty);
            return null;
         }

         this.setDebugState("Opening bank furnace " + next.toShortString());
         return new InteractWithBlockTask(next);
      }

      if (remaining > 0 && haveMaterials == 0) {
         int capacity = 0;
         for (BlockPos pos : this.furnaces()) {
            FurnaceBank.FurnaceState st = FurnaceBank.get().state(pos);
            if (st == null || st.input.isEmpty() || this.isMaterial(st.input.getItem())) {
               capacity += 64 - (st == null ? 0 : st.input.getCount());
            }
         }

         int want = Math.max(1, Math.min(remaining, capacity));
         Task fromDepot = this.materialsFromDepot(want);
         if (fromDepot != null) {
            this.setDebugState("Taking " + want + " " + this.materialsName + " from the depot to smelt");
            return fromDepot;
         }

         this.setDebugState("Getting " + want + " " + this.materialsName + " to smelt");
         return this.materialTask(want);
      }

      // Everything is loaded and cooking.
      if (this.allowYield && this.job != null && !CommandQueue.getInstance().getPending().isEmpty()) {
         this.yielded = true;
         CommandQueue.getInstance().add("smelt resume");
         Debug.logMessage("Furnaces are cooking " + this.label + "; doing the queued work first (" + mod.getModSettings().getCommandPrefix() + "smelt resume is queued).");
         return null;
      }

      long nextDone = Long.MAX_VALUE;
      for (BlockPos pos : this.furnaces()) {
         FurnaceBank.FurnaceState st = FurnaceBank.get().state(pos);
         if (st != null && st.input.getCount() > 0 && st.input.getItem() != Items.BARRIER) {
            nextDone = Math.min(nextDone, st.estimatedDoneAt());
         }
      }

      long seconds = nextDone == Long.MAX_VALUE ? 0 : Math.max(0, (nextDone - System.currentTimeMillis()) / 1000);
      this.setDebugState("Waiting for furnaces (" + seconds + "s)");
      BlockPos center = FurnaceBank.get().center().orElse(null);
      if (center != null && center.distToCenterSqr(mod.getPlayer().position()) > 36.0) {
         return new GetToBlockTask(center.above(), false);
      }

      return null;
   }

   /** What to smelt comes from the depot first (once per run); null when the depot has none of it. */
   private Task materialsFromDepot(int want) {
      if (this.depotMaterials != null) {
         if (!this.depotMaterials.isFinished()) {
            return this.depotMaterials;
         }

         this.depotMaterials = null;
         this.depotMaterialsTried = true;
      }

      if (this.depotMaterialsTried || !WorkArea.depotAllowed() || !Depot.get().usable() || Depot.get().count(this.materialItems) <= 0) {
         return null;
      }

      int held = this.mod().getItemStorage().getItemCountInventoryOnly(this.materialItems);
      this.depotMaterials = new DepotFetchTask(new ItemTarget(this.materialItems, held + want)).quiet();
      return this.depotMaterials;
   }

   private Task materialTask(int count) {
      ItemTarget target = TaskCatalogue.taskExists(this.materialsName)
         ? new ItemTarget(this.materialsName, count)
         : new ItemTarget(this.materialItems, count);
      return TaskCatalogue.getItemTask(target);
   }

   private BlockPos pickFurnaceToVisit(int remaining, int haveMaterials) {
      AltoClef mod = this.mod();
      long now = System.currentTimeMillis();
      int share = this.perFurnaceShare();
      boolean haveFuel = this.inventoryFuel() > 0.0;
      BlockPos best = null;
      double bestDist = Double.MAX_VALUE;
      for (BlockPos pos : this.furnaces()) {
         FurnaceBank.FurnaceState st = FurnaceBank.get().state(pos);
         boolean visit;
         if (st == null) {
            visit = true;
         } else if (st.input.getItem() == Items.BARRIER) {
            visit = false;
         } else {
            boolean collect = !st.output.isEmpty() && now >= st.estimatedDoneAt();
            boolean cookedSome = st.input.isEmpty() && !st.output.isEmpty();
            boolean load = remaining > 0 && haveMaterials > 0 && (st.input.isEmpty() || this.isMaterial(st.input.getItem())) && st.input.getCount() < share;
            boolean fuel = haveFuel && st.input.getCount() > 0 && coverage(st) + 0.01 < st.input.getCount();
            boolean finishedCooking = st.input.getCount() > 0 && now >= st.estimatedDoneAt() + 2000L;
            visit = collect || cookedSome || load || fuel || finishedCooking;
         }

         if (visit) {
            double d = pos.distToCenterSqr(mod.getPlayer().position());
            if (d < bestDist) {
               bestDist = d;
               best = pos;
            }
         }
      }

      return best;
   }

   private Task handleOpenFurnace() {
      AltoClef mod = this.mod();
      BlockPos pos = mod.getItemStorage().getLastBlockPosInteraction().orElse(null);
      if (pos == null) {
         return null;
      }

      ItemStack input = StorageHelper.getItemStackInSlot(FurnaceSlot.INPUT_SLOT_MATERIALS).copy();
      ItemStack fuel = StorageHelper.getItemStackInSlot(FurnaceSlot.INPUT_SLOT_FUEL).copy();
      ItemStack output = StorageHelper.getItemStackInSlot(FurnaceSlot.OUTPUT_SLOT).copy();
      FurnaceBank.FurnaceState st = new FurnaceBank.FurnaceState();
      st.input = input;
      st.fuel = fuel;
      st.output = output;
      st.burnLeft = Math.max(0.0, StorageHelper.getFurnaceFuel());
      st.cookProgress = input.isEmpty() ? 0.0 : Math.max(0.0, StorageHelper.getFurnaceCookPercent());
      st.seenAtMs = System.currentTimeMillis();
      FurnaceBank.get().putState(pos, st);
      if (this.moveTask != null && !this.moveTask.isFinished() && this.moveTask.isActive()) {
         return this.moveTask;
      }

      this.moveTask = null;
      ItemStack cursor = StorageHelper.getItemStackInCursorSlot();
      if (!cursor.isEmpty()) {
         this.setDebugState("Putting away cursor stack");
         Optional<Slot> fit = mod.getItemStorage().getSlotThatCanFitInPlayerInventory(cursor, false);
         if (fit.isPresent()) {
            mod.getSlotHandler().clickSlot(fit.get(), 0, ContainerInput.PICKUP);
            return null;
         }

         return new EnsureFreeInventorySlotTask();
      }

      // Give the server a moment to sync after each of our clicks.
      if (this.ticksSinceClick < 4) {
         return null;
      }

      // 1) Collect output.
      if (!output.isEmpty()) {
         if (mod.getItemStorage().getSlotThatCanFitInPlayerInventory(output, false).isEmpty()) {
            this.setDebugState("Inventory full, making room for output");
            return new EnsureFreeInventorySlotTask();
         }

         if (mod.getSlotHandler().canDoSlotAction()) {
            this.setDebugState("Collecting " + output.getCount() + " " + ItemHelper.stripItemName(output.getItem()));
            mod.getSlotHandler().clickSlot(FurnaceSlot.OUTPUT_SLOT, 0, ContainerInput.QUICK_MOVE);
            this.ticksSinceClick = 0;
            if (this.job != null && this.isOutput(output.getItem())) {
               this.job.collected += output.getCount();
               // Keep the job journal's resume line at what is still left, so a restart continues, not starts over.
               adris.altoclef.journal.JobJournal journal = adris.altoclef.journal.JobJournal.get();
               String saved = journal.currentCommand();
               if (saved != null && saved.startsWith("smelt ") && !this.job.done()) {
                  journal.updateCommand(saved, "smelt " + this.job.name + " " + (this.job.target - this.job.collected));
               }

               journal.progress("smelting", this.job.collected + "/" + this.job.target);
            }
         }

         return null;
      }

      // 2) Load input (even split).
      int remaining = this.remainingToLoad();
      if (remaining > 0 && (input.isEmpty() || this.isMaterial(input.getItem()))) {
         int share = this.perFurnaceShare();
         Item item = input.isEmpty() ? this.mostOfMaterial() : input.getItem();
         if (item != null) {
            int have = mod.getItemStorage().getItemCountInventoryOnly(item);
            int toAdd = Math.min(Math.min(share - input.getCount(), remaining), Math.min(have, 64 - input.getCount()));
            if (toAdd > 0) {
               this.setDebugState("Loading " + toAdd + " " + ItemHelper.stripItemName(item));
               this.moveTask = new MoveItemToSlotFromInventoryTask(new ItemTarget(item, input.getCount() + toAdd), FurnaceSlot.INPUT_SLOT_MATERIALS);
               return this.moveTask;
            }
         }
      }

      // 3) Fuel what is in there.
      double needFuel = input.getCount() - coverage(st);
      if (input.getCount() > 0 && needFuel > 0.01) {
         Item fuelItem = fuel.isEmpty() ? this.bestFuelInInventory() : (mod.getItemStorage().getItemCountInventoryOnly(fuel.getItem()) > 0 ? fuel.getItem() : null);
         if (fuelItem != null && fuelValue(fuelItem) > 0.0) {
            int amount = (int)Math.ceil(needFuel / fuelValue(fuelItem));
            amount = Math.min(amount, Math.min(mod.getItemStorage().getItemCountInventoryOnly(fuelItem), 64 - fuel.getCount()));
            if (amount > 0) {
               this.setDebugState("Fuelling with " + amount + " " + ItemHelper.stripItemName(fuelItem));
               this.moveTask = new MoveItemToSlotFromInventoryTask(new ItemTarget(fuelItem, fuel.getCount() + amount), FurnaceSlot.INPUT_SLOT_FUEL);
               return this.moveTask;
            }
         }
      }

      // 4) Nothing more to do here.
      this.setDebugState("Closing furnace");
      StorageHelper.closeScreen();
      this.openTarget = null;
      return null;
   }

   private Item mostOfMaterial() {
      Item best = null;
      int bestCount = 0;
      for (Item item : this.materialItems) {
         int c = this.mod().getItemStorage().getItemCountInventoryOnly(item);
         if (c > bestCount) {
            bestCount = c;
            best = item;
         }
      }

      return best;
   }

   private Item bestFuelInInventory() {
      AltoClef mod = this.mod();
      for (Item item : FUELS_PREFERRED) {
         if (mod.getItemStorage().getItemCountInventoryOnly(item) > 0) {
            return item;
         }
      }

      List<Item> planks = new ArrayList<>(Arrays.asList(ItemHelper.PLANKS));
      Item best = null;
      int bestCount = 0;
      for (Item p : planks) {
         int c = mod.getItemStorage().getItemCountInventoryOnly(p);
         if (c > bestCount) {
            bestCount = c;
            best = p;
         }
      }

      return best;
   }

   private void showOverlay() {
      if (++this.overlayTicks % 10 != 0) {
         return;
      }

      try {
         this.mod().getPlayer().sendOverlayMessage(Component.literal(
            "Smelting " + this.label + " " + this.progressDone() + "/" + this.progressTarget() + " at bank (" + this.furnaces().size() + " furnaces)"
         ));
      } catch (Exception e) {
         Debug.logInternal("overlay: " + e.getMessage());
      }
   }

   @Override
   protected void onStop(Task interruptTask) {
      this.mod().getBehaviour().pop();
      if (this.mod().getPlayer() != null && this.mod().getPlayer().containerMenu instanceof FurnaceMenu) {
         StorageHelper.closeScreen();
      }

      if (this.job != null && this.job.done() && FurnaceBank.get().job() == this.job) {
         FurnaceBank.get().setJob(null);
      }
   }

   @Override
   public boolean isFinished() {
      if (this.yielded) {
         return true;
      }

      return this.stillNeeded() <= 0 && !this.isBankFurnaceOpen();
   }

   @Override
   protected boolean isEqual(Task other) {
      if (!(other instanceof BankSmeltTask t)) {
         return false;
      }

      return t.job == this.job && t.inventoryTarget == this.inventoryTarget && Arrays.equals(t.outputs, this.outputs) && t.allowYield == this.allowYield;
   }

   @Override
   protected String toDebugString() {
      return "Smelting " + this.label + " " + this.progressDone() + "/" + this.progressTarget() + " at furnace bank";
   }
}

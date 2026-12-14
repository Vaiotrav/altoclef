package adris.altoclef.bank;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.tasks.InteractWithBlockTask;
import adris.altoclef.tasks.construction.DestroyBlockTask;
import adris.altoclef.tasks.construction.PlaceBlockTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.helpers.StorageHelper;
import adris.altoclef.util.helpers.WorldHelper;
import adris.altoclef.util.slots.Slot;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/**
 * Moves items between the inventory and the furnace bank's chests.
 *
 * <ul>
 *    <li>STORE: put these items (all but {@code keep} of each) into bank chests; when every chest is full, craft a
 *    chest and add it to the end of the bank row.</li>
 *    <li>TAKE: fill the inventory up to the wanted count of each item from the bank chests (as far as space allows).</li>
 * </ul>
 */
public class BankStorageTask extends Task {
   public enum Mode {
      STORE,
      TAKE
   }

   private final Mode mode;
   /** STORE: item -> how many to keep in the inventory. TAKE: item -> wanted inventory count. */
   private final Map<Item, Integer> items;
   private final Set<BlockPos> doneChests = new HashSet<>();
   private BlockPos current;
   private int ticksSinceClick = 100;
   private boolean finished;

   public BankStorageTask(Mode mode, Map<Item, Integer> items) {
      this.mode = mode;
      this.items = new LinkedHashMap<>(items);
   }

   private int inv(Item item) {
      return AltoClef.getInstance().getItemStorage().getItemCountInventoryOnly(item);
   }

   private boolean workLeft() {
      for (Map.Entry<Item, Integer> e : this.items.entrySet()) {
         if (this.mode == Mode.STORE ? this.inv(e.getKey()) > e.getValue() : this.inv(e.getKey()) < e.getValue()) {
            return true;
         }
      }

      return false;
   }

   private boolean chestOpenAt(BlockPos pos) {
      AltoClef mod = AltoClef.getInstance();
      Optional<BlockPos> last = mod.getItemStorage().getLastBlockPosInteraction();
      return mod.getPlayer().containerMenu instanceof ChestMenu && last.isPresent() && last.get().equals(pos);
   }

   @Override
   protected void onStart() {
      AltoClef mod = AltoClef.getInstance();
      mod.getBehaviour().push();
      mod.getBehaviour().addProtectedItems(this.items.keySet().toArray(Item[]::new));
      this.doneChests.clear();
      this.current = null;
   }

   @Override
   protected Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      this.ticksSinceClick++;
      if (!FurnaceBank.get().exists()) {
         this.setDebugState("No furnace bank");
         this.finished = true;
         return null;
      }

      if (this.current != null && this.chestOpenAt(this.current)) {
         return this.handleOpenChest();
      }

      if (!this.workLeft()) {
         StorageHelper.closeScreen();
         FurnaceBank.get().refreshChestSnapshot(mod);
         this.finished = true;
         return null;
      }

      List<BlockPos> chests = FurnaceBank.get().chests();
      BlockPos next = null;
      for (BlockPos pos : chests) {
         if (this.doneChests.contains(pos)) {
            continue;
         }

         if (this.mode == Mode.TAKE) {
            // Skip chests we know hold none of what we want.
            var cache = mod.getItemStorage().getContainerAtPosition(pos);
            if (cache.isPresent() && !cache.get().hasItem(this.wantedTakeItems())) {
               continue;
            }
         } else {
            var cache = mod.getItemStorage().getContainerAtPosition(pos);
            if (cache.isPresent() && cache.get().isFull()) {
               continue;
            }
         }

         next = pos;
         break;
      }

      if (next == null) {
         if (this.mode == Mode.TAKE) {
            Debug.logMessage("Bank chests have nothing more of what is needed.");
            FurnaceBank.get().refreshChestSnapshot(mod);
            this.finished = true;
            return null;
         }

         return this.addChest();
      }

      this.current = next;
      if (mod.getChunkTracker().isChunkLoaded(next) && mod.getWorld().getBlockState(next).getBlock() != Blocks.CHEST) {
         Debug.logWarning("Bank chest at " + next.toShortString() + " is missing; skipping it.");
         this.doneChests.add(next);
         return null;
      }

      this.setDebugState((this.mode == Mode.STORE ? "Storing in" : "Taking from") + " bank chest " + next.toShortString());
      return new InteractWithBlockTask(next);
   }

   private Item[] wantedTakeItems() {
      return this.items.entrySet().stream().filter(e -> this.inv(e.getKey()) < e.getValue()).map(Map.Entry::getKey).toArray(Item[]::new);
   }

   private Task addChest() {
      AltoClef mod = AltoClef.getInstance();
      FurnaceBank.BankData d = FurnaceBank.get().data().orElse(null);
      List<BlockPos> chests = FurnaceBank.get().chests();
      if (d == null || chests.isEmpty()) {
         this.finished = true;
         return null;
      }

      BlockPos last = chests.get(chests.size() - 1);
      BlockPos pos = last.offset(d.stepX, 0, d.stepZ);
      if (mod.getWorld().getBlockState(pos).getBlock() == Blocks.CHEST) {
         FurnaceBank.get().addChest(pos);
         Debug.logMessage("Added chest " + pos.toShortString() + " to the furnace bank.");
         return null;
      }

      if (!mod.getItemStorage().hasItem(Items.CHEST)) {
         this.setDebugState("Bank chests full: getting another chest");
         return TaskCatalogue.getItemTask("chest", 1);
      }

      if (!WorldHelper.isSolidBlock(pos.below())) {
         return new PlaceBlockTask(pos.below(), new net.minecraft.world.level.block.Block[]{Blocks.COBBLESTONE, Blocks.DIRT}, true, true);
      }

      if (!mod.getWorld().getBlockState(pos).canBeReplaced()) {
         return new DestroyBlockTask(pos);
      }

      if (WorldHelper.isSolidBlock(pos.above())) {
         return new DestroyBlockTask(pos.above());
      }

      this.setDebugState("Placing extra bank chest at " + pos.toShortString());
      return new PlaceBlockTask(pos, Blocks.CHEST);
   }

   private Task handleOpenChest() {
      AltoClef mod = AltoClef.getInstance();
      if (this.ticksSinceClick < 3 || !mod.getSlotHandler().canDoSlotAction()) {
         return null;
      }

      ItemStack cursor = StorageHelper.getItemStackInCursorSlot();
      if (!cursor.isEmpty()) {
         Optional<Slot> fit = mod.getItemStorage().getSlotThatCanFitInPlayerInventory(cursor, false);
         fit.ifPresent(slot -> mod.getSlotHandler().clickSlot(slot, 0, ContainerInput.PICKUP));
         this.ticksSinceClick = 0;
         return null;
      }

      for (Map.Entry<Item, Integer> e : this.items.entrySet()) {
         Item item = e.getKey();
         if (this.mode == Mode.STORE) {
            if (this.inv(item) <= e.getValue()) {
               continue;
            }

            List<Slot> slots = mod.getItemStorage().getSlotsWithItemPlayerInventory(false, item);
            if (slots.isEmpty()) {
               continue;
            }

            Slot slot = slots.get(0);
            ItemStack stack = StorageHelper.getItemStackInSlot(slot);
            if (mod.getItemStorage().getSlotThatCanFitInOpenContainer(stack, false).isEmpty()) {
               // This chest is full (for this item at least).
               continue;
            }

            this.setDebugState("Storing " + stack.getCount() + " " + item.getDescriptionId());
            mod.getSlotHandler().clickSlot(slot, 0, ContainerInput.QUICK_MOVE);
            this.ticksSinceClick = 0;
            return null;
         }

         if (this.inv(item) >= e.getValue()) {
            continue;
         }

         List<Slot> slots = mod.getItemStorage().getSlotsWithItemContainer(item);
         if (slots.isEmpty()) {
            continue;
         }

         if (!mod.getItemStorage().hasEmptyInventorySlot()
            && mod.getItemStorage().getSlotThatCanFitInPlayerInventory(StorageHelper.getItemStackInSlot(slots.get(0)), true).isEmpty()) {
            Debug.logMessage("Inventory is full; took what fits.");
            this.finished = true;
            StorageHelper.closeScreen();
            return null;
         }

         mod.getSlotHandler().clickSlot(slots.get(0), 0, ContainerInput.QUICK_MOVE);
         this.ticksSinceClick = 0;
         return null;
      }

      // Nothing more to move with this chest.
      this.doneChests.add(this.current);
      FurnaceBank.get().refreshChestSnapshot(mod);
      StorageHelper.closeScreen();
      this.current = null;
      return null;
   }

   @Override
   protected void onStop(Task interruptTask) {
      AltoClef.getInstance().getBehaviour().pop();
      StorageHelper.closeScreen();
   }

   @Override
   public boolean isFinished() {
      return this.finished;
   }

   @Override
   protected boolean isEqual(Task other) {
      return other instanceof BankStorageTask t && t.mode == this.mode && t.items.equals(this.items);
   }

   @Override
   protected String toDebugString() {
      return (this.mode == Mode.STORE ? "Store in" : "Take from") + " furnace bank chests";
   }
}

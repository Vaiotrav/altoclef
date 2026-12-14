package adris.altoclef.autopilot.tasks;

import adris.altoclef.AltoClef;
import adris.altoclef.autopilot.McItems;
import adris.altoclef.tasks.InteractWithBlockTask;
import adris.altoclef.tasks.container.LootContainerTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.helpers.StorageHelper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;

/** Empties a farm's output chests and barrels into the inventory (until it is full). */
public final class CollectFarmTask extends Task {
   private final List<BlockPos> containers;
   private int index;
   private Task loot;
   private boolean full;
   private Map<String, Integer> before;

   public CollectFarmTask(List<BlockPos> containers) {
      this.containers = new ArrayList<>(containers);
   }

   public static boolean isOutputContainer(Block block) {
      return block instanceof ChestBlock || block instanceof BarrelBlock;
   }

   /** What came out so far (inventory now minus inventory at the start). */
   public Map<String, Integer> haul() {
      Map<String, Integer> out = new LinkedHashMap<>();
      if (this.before == null) {
         return out;
      }

      for (Map.Entry<String, Integer> e : McItems.inventory(AltoClef.getInstance().getPlayer()).entrySet()) {
         int gained = e.getValue() - this.before.getOrDefault(e.getKey(), 0);
         if (gained > 0) {
            out.put(e.getKey(), gained);
         }
      }

      return out;
   }

   public boolean stoppedBecauseFull() {
      return this.full;
   }

   @Override
   protected void onStart() {
      if (this.before == null) {
         this.before = McItems.inventory(AltoClef.getInstance().getPlayer());
      }

      this.loot = null;
   }

   @Override
   protected Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      while (this.index < this.containers.size()) {
         BlockPos pos = this.containers.get(this.index);
         if (McItems.emptySlots(mod.getPlayer()) == 0) {
            this.full = true;
            StorageHelper.closeScreen();
            return null;
         }

         if (mod.getWorld().isLoaded(pos) && !isOutputContainer(mod.getWorld().getBlockState(pos).getBlock())) {
            this.index++;
            continue;
         }

         if (this.loot != null) {
            if (this.loot.isFinished()) {
               StorageHelper.closeScreen();
               this.loot = null;
               this.index++;
               continue;
            }

            this.setDebugState("Emptying container " + (this.index + 1) + "/" + this.containers.size());
            return this.loot;
         }

         Optional<BlockPos> last = mod.getItemStorage().getLastBlockPosInteraction();
         if (mod.getPlayer().containerMenu instanceof ChestMenu menu && last.isPresent() && last.get().equals(pos)) {
            Container c = menu.getContainer();
            Set<Item> items = new LinkedHashSet<>();
            for (int i = 0; i < c.getContainerSize(); i++) {
               ItemStack stack = c.getItem(i);
               if (!stack.isEmpty()) {
                  items.add(stack.getItem());
               }
            }

            if (items.isEmpty()) {
               StorageHelper.closeScreen();
               this.index++;
               continue;
            }

            this.loot = new LootContainerTask(pos, new ArrayList<>(items));
            return this.loot;
         }

         this.setDebugState("Opening container " + (this.index + 1) + "/" + this.containers.size());
         return new InteractWithBlockTask(pos);
      }

      return null;
   }

   @Override
   protected void onStop(Task interruptTask) {
   }

   @Override
   public boolean isFinished() {
      return this.full || this.index >= this.containers.size();
   }

   @Override
   protected boolean isEqual(Task other) {
      return other == this;
   }

   @Override
   protected String toDebugString() {
      return "Collecting farm output";
   }
}

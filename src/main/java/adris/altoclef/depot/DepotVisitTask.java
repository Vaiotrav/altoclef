package adris.altoclef.depot;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.tasks.InteractWithBlockTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.helpers.StorageHelper;
import adris.altoclef.util.slots.Slot;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Base for depot jobs that walk from container to container: opens the next container the subclass picks, lets it
 * work while the container is open, closes it and moves on. Skips a container it can't open within 20 s (something on
 * top of a chest, unreachable) and one that is no longer there.
 */
public abstract class DepotVisitTask extends Task {
   private static final long OPEN_TIMEOUT_MS = 20_000L;
   protected final Set<Depot.Box> done = Collections.newSetFromMap(new IdentityHashMap<>());
   protected Depot.Box current;
   private int ticksOpen;
   private int ticksSinceClick = 100;
   private long tryingSinceMs;
   private boolean finished;
   /** Set when the job stops early: shown to the player. */
   protected String failure;

   /** The next container to open, or null when the job is done. */
   protected abstract Depot.Box nextBox();

   /** Work on the open container; true when finished with it. Call {@link #click} for slot clicks (one per call). */
   protected abstract boolean workOpen(AltoClef mod, Depot.Box box);

   /** A subtask to run before visiting more containers (e.g. place another chest), or null. */
   protected Task beforeVisit(AltoClef mod) {
      return null;
   }

   protected void onJobStart(AltoClef mod) {
   }

   /** True while {@link #workOpen} holds a stack on the cursor on purpose (taking part of a stack), so it is not put away. */
   protected boolean workingWithCursor() {
      return false;
   }

   protected void onJobStop(AltoClef mod) {
   }

   /** Called when the task stops, while the container may still be open. */
   protected void beforeClose(AltoClef mod) {
   }

   @Override
   protected final void onStart() {
      AltoClef mod = AltoClef.getInstance();
      mod.getBehaviour().push();
      this.done.clear();
      this.current = null;
      this.finished = false;
      this.failure = null;
      this.onJobStart(mod);
   }

   protected void finish() {
      this.finished = true;
      StorageHelper.closeScreen();
   }

   protected void fail(String message) {
      this.failure = message;
      this.finish();
   }

   public String failure() {
      return this.failure;
   }

   protected boolean isOpen(Depot.Box box) {
      AltoClef mod = AltoClef.getInstance();
      if (box == null || !(mod.getPlayer().containerMenu instanceof ChestMenu)) {
         return false;
      }

      Optional<BlockPos> last = mod.getItemStorage().getLastBlockPosInteraction();
      return last.isPresent() && box.covers(last.get());
   }

   protected void click(Slot slot, int button, ContainerInput input) {
      AltoClef.getInstance().getSlotHandler().clickSlot(slot, button, input);
      this.ticksSinceClick = 0;
   }

   protected static double dist(Depot.Box box) {
      Vec3 p = AltoClef.getInstance().getPlayer().position();
      return p.distanceTo(Vec3.atCenterOf(box.blockPos()));
   }

   @Override
   protected final Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      this.ticksSinceClick++;
      if (this.finished) {
         return null;
      }

      if (!Depot.get().exists()) {
         this.fail(Depot.missingMessage());
         return null;
      }

      if (this.current != null && this.isOpen(this.current)) {
         this.ticksOpen++;
         this.tryingSinceMs = 0;
         if (this.ticksOpen < 4 || this.ticksSinceClick < 2 || !mod.getSlotHandler().canDoSlotAction()) {
            return null;
         }

         Depot.get().snapshot(this.current, mod.getPlayer().containerMenu);
         ItemStack cursor = StorageHelper.getItemStackInCursorSlot();
         if (!cursor.isEmpty() && !this.workingWithCursor()) {
            Optional<Slot> fit = mod.getItemStorage().getSlotThatCanFitInPlayerInventory(cursor, false)
               .or(() -> mod.getItemStorage().getSlotThatCanFitInOpenContainer(cursor, false));
            fit.ifPresent(slot -> this.click(slot, 0, ContainerInput.PICKUP));
            return null;
         }

         if (this.workOpen(mod, this.current)) {
            Depot.get().snapshotIfOpen(this.current);
            this.done.add(this.current);
            this.current = null;
            StorageHelper.closeScreen();
         }

         return null;
      }

      this.ticksOpen = 0;
      Task before = this.beforeVisit(mod);
      if (before != null) {
         return before;
      }

      if (this.finished) {
         return null;
      }

      if (this.current == null || this.done.contains(this.current)) {
         this.current = this.nextBox();
         this.tryingSinceMs = System.currentTimeMillis();
      }

      if (this.current == null) {
         if (!this.finished) {
            this.finish();
         }

         return null;
      }

      BlockPos pos = this.current.blockPos();
      if (mod.getChunkTracker().isChunkLoaded(pos) && !Depot.isDepotBlock(mod.getWorld().getBlockState(pos))) {
         Debug.logWarning("Depot " + this.current.describe() + " is gone; run " + mod.getModSettings().getCommandPrefix() + "depot scan to update the depot.");
         this.done.add(this.current);
         this.current = null;
         return null;
      }

      if (this.tryingSinceMs > 0 && System.currentTimeMillis() - this.tryingSinceMs > OPEN_TIMEOUT_MS
         && mod.getPlayer().position().distanceTo(Vec3.atCenterOf(pos)) < 6) {
         Debug.logWarning("Can't open the depot " + this.current.describe() + " (is a block on top of it?). Skipping it.");
         this.done.add(this.current);
         this.current = null;
         return null;
      }

      if (Minecraft.getInstance().player != null && mod.getPlayer().position().distanceTo(Vec3.atCenterOf(pos)) >= 6) {
         // Still walking there: the open timeout only counts once we are close.
         this.tryingSinceMs = System.currentTimeMillis();
      }

      this.setDebugState(this.visitLabel() + " " + this.current.describe());
      return new InteractWithBlockTask(pos);
   }

   protected abstract String visitLabel();

   @Override
   protected final void onStop(Task interruptTask) {
      AltoClef mod = AltoClef.getInstance();
      mod.getBehaviour().pop();
      this.beforeClose(mod);
      StorageHelper.closeScreen();
      Depot.get().save();
      this.onJobStop(mod);
   }

   @Override
   public boolean isFinished() {
      return this.finished;
   }
}

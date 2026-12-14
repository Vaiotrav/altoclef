package adris.altoclef.tasks.resources;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.multiversion.ToolMaterialVer;
import adris.altoclef.multiversion.item.ItemHelper;
import adris.altoclef.multiversion.blockpos.BlockPosVer;
import adris.altoclef.smartget.WorkArea;
import adris.altoclef.tasks.AbstractDoToClosestObjectTask;
import adris.altoclef.tasks.ResourceTask;
import adris.altoclef.tasks.construction.DestroyBlockTask;
import adris.altoclef.tasks.movement.PickupDroppedItemTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.ItemTarget;
import adris.altoclef.util.MiningRequirement;
import adris.altoclef.util.helpers.StorageHelper;
import adris.altoclef.util.helpers.WorldHelper;
import adris.altoclef.util.progresscheck.MovementProgressChecker;
import adris.altoclef.util.slots.CursorSlot;
import adris.altoclef.util.slots.PlayerSlot;
import adris.altoclef.util.time.TimerGame;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import adris.altoclef.util.Tuple;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

public class MineAndCollectTask extends ResourceTask {
   private final Block[] _blocksToMine;
   private final MiningRequirement _requirement;
   private final TimerGame _cursorStackTimer = new TimerGame(3.0);
   private final MineAndCollectTask.MineOrCollectTask _subtask;

   public MineAndCollectTask(ItemTarget[] itemTargets, Block[] blocksToMine, MiningRequirement requirement) {
      super(itemTargets);
      this._requirement = requirement;
      this._blocksToMine = blocksToMine;
      this._subtask = new MineAndCollectTask.MineOrCollectTask(this._blocksToMine, this.itemTargets);
   }

   public MineAndCollectTask(ItemTarget[] blocksToMine, MiningRequirement requirement) {
      this(blocksToMine, itemTargetToBlockList(blocksToMine), requirement);
   }

   public MineAndCollectTask(ItemTarget target, Block[] blocksToMine, MiningRequirement requirement) {
      this(new ItemTarget[]{target}, blocksToMine, requirement);
   }

   public MineAndCollectTask(Item item, int count, Block[] blocksToMine, MiningRequirement requirement) {
      this(new ItemTarget(item, count), blocksToMine, requirement);
   }

   public static Block[] itemTargetToBlockList(ItemTarget[] targets) {
      List<Block> result = new ArrayList<>(targets.length);

      for (ItemTarget target : targets) {
         for (Item item : target.getMatches()) {
            Block block = Block.byItem(item);
            if (block != null && !WorldHelper.isAir(block)) {
               result.add(block);
            }
         }
      }

      return result.toArray(Block[]::new);
   }

   @Override
   protected void onResourceStart(AltoClef mod) {
      mod.getBehaviour().push();
      mod.getBehaviour().addProtectedItems(Items.WOODEN_PICKAXE, Items.STONE_PICKAXE, Items.IRON_PICKAXE, Items.DIAMOND_PICKAXE, Items.NETHERITE_PICKAXE);
      this._subtask.resetSearch();
   }

   @Override
   protected boolean shouldAvoidPickingUp(AltoClef mod) {
      return true;
   }

   @Override
   protected Task onResourceTick(AltoClef mod) {
      if (!StorageHelper.miningRequirementMet(this._requirement)) {
         return new SatisfyMiningRequirementTask(this._requirement);
      }

      if (this._subtask.isMining()) {
         this.makeSureToolIsEquipped(mod);
      }

      return this._subtask.wasWandering() && this.isInWrongDimension(mod) && !mod.getBlockScanner().anyFound(this._blocksToMine)
         ? this.getToCorrectDimensionTask(mod)
         : this._subtask;
   }

   @Override
   protected void onResourceStop(AltoClef mod, Task interruptTask) {
      mod.getBehaviour().pop();
   }

   @Override
   protected boolean isEqualResource(ResourceTask other) {
      return other instanceof MineAndCollectTask task ? Arrays.equals(task._blocksToMine, this._blocksToMine) : false;
   }

   @Override
   protected String toDebugStringName() {
      return "Mine And Collect";
   }

   private void makeSureToolIsEquipped(AltoClef mod) {
      if (this._cursorStackTimer.elapsed() && !mod.getFoodChain().needsToEat()) {
         assert Minecraft.getInstance().player != null;
         ItemStack cursorStack = StorageHelper.getItemStackInCursorSlot();
         if (cursorStack != null && !cursorStack.isEmpty()) {
            Item item = cursorStack.getItem();
            if (item.getDefaultInstance().isCorrectToolForDrops(mod.getWorld().getBlockState(this._subtask.miningPos()))) {
               Item currentlyEquipped = StorageHelper.getItemStackInSlot(PlayerSlot.getEquipSlot()).getItem();
               if (ItemHelper.isMiningTool(item)) {
                  if (ItemHelper.isMiningTool(currentlyEquipped)) {
                     Item swapPick = item;
                     Item currentPick = currentlyEquipped;
                     if (ToolMaterialVer.getMiningLevel(swapPick) > ToolMaterialVer.getMiningLevel(currentPick)) {
                        mod.getSlotHandler().forceEquipSlot(CursorSlot.SLOT);
                     }
                  } else {
                     mod.getSlotHandler().forceEquipSlot(CursorSlot.SLOT);
                  }
               }
            }
         }

         this._cursorStackTimer.reset();
      }
   }

   public static class MineOrCollectTask extends AbstractDoToClosestObjectTask<Object> {
      private final Block[] _blocks;
      private final ItemTarget[] _targets;
      private final Set<BlockPos> blacklist = new HashSet<>();
      private final MovementProgressChecker progressChecker = new MovementProgressChecker();
      private final Task _pickupTask;
      private BlockPos miningPos;

      public MineOrCollectTask(Block[] blocks, ItemTarget[] targets) {
         this._blocks = blocks;
         this._targets = targets;
         this._pickupTask = new PickupDroppedItemTask(this._targets, true);
      }

      @Override
      protected Vec3 getPos(AltoClef mod, Object obj) {
         if (obj instanceof BlockPos b) {
            return WorldHelper.toVec3d(b);
         } else if (obj instanceof ItemEntity item) {
            return item.position();
         } else {
            throw new UnsupportedOperationException(
               "Shouldn't try to get the position of object " + obj + " of type " + (obj != null ? obj.getClass().toString() : "(null object)")
            );
         }
      }

      @Override
      protected Optional<Object> getClosestTo(AltoClef mod, Vec3 pos) {
         Tuple<Double, Optional<BlockPos>> closestBlock = this.closestBlockInArea(mod, pos);
         Tuple<Double, Optional<ItemEntity>> closestDrop = getClosestItemDrop(mod, pos, this._targets);
         double blockSq = (Double)closestBlock.getA();
         double dropSq = (Double)closestDrop.getA();
         if (mod.getExtraBaritoneSettings().isInteractionPaused()) {
            return ((Optional)closestDrop.getB()).map(Object.class::cast);
         } else {
            return dropSq <= blockSq ? ((Optional)closestDrop.getB()).map(Object.class::cast) : ((Optional)closestBlock.getB()).map(Object.class::cast);
         }
      }

      public static Tuple<Double, Optional<ItemEntity>> getClosestItemDrop(AltoClef mod, Vec3 pos, ItemTarget... items) {
         Optional<ItemEntity> closestDrop = Optional.empty();
         if (mod.getEntityTracker().itemDropped(items)) {
            closestDrop = mod.getEntityTracker().getClosestItemDrop(pos, items);
         }

         return new Tuple(closestDrop.<Double>map(itemEntity -> itemEntity.distanceToSqr(pos) + 10.0).orElse(Double.POSITIVE_INFINITY), closestDrop);
      }

      private String resourceName() {
         if (this._targets != null && this._targets.length > 0) {
            ItemTarget t = this._targets[0];
            if (t.getCatalogueName() != null) {
               return t.getCatalogueName().replace('_', ' ');
            }

            if (t.getMatches().length > 0) {
               return adris.altoclef.util.helpers.ItemHelper.stripItemName(t.getMatches()[0]).replace('_', ' ');
            }
         }

         return "it";
      }

      /**
       * Stay close: the nearest block (to the player) within {@code gatherRadius} of where the task started; only when
       * none is known there, the nearest anywhere, and it says why it goes further (once per resource and task).
       */
      private Tuple<Double, Optional<BlockPos>> closestBlockInArea(AltoClef mod, Vec3 pos) {
         int radius = mod.getModSettings().getGatherRadius();
         Optional<Vec3> anchor = WorkArea.anchor();
         if (radius <= 0 || anchor.isEmpty()) {
            return getClosestBlock(mod, pos, this._blocks);
         }

         double r2 = (double)radius * radius;
         Vec3 from = anchor.get();
         Optional<BlockPos> inArea = mod.getBlockScanner()
            .getNearestBlock(
               pos,
               check -> !mod.getBlockScanner().isUnreachable(check) && WorldHelper.canBreak(check) && Vec3.atCenterOf(check).distanceToSqr(from) <= r2,
               this._blocks
            );
         if (inArea.isPresent()) {
            return new Tuple(BlockPosVer.getSquaredDistance(inArea.get(), pos), inArea);
         }

         Tuple<Double, Optional<BlockPos>> anywhere = getClosestBlock(mod, pos, this._blocks);
         Optional<BlockPos> far = anywhere.getB();
         if (far.isPresent() && WorkArea.firstTime("far:" + this.resourceName())) {
            Debug.logMessage(
               "No " + this.resourceName() + " known within " + radius + " blocks of where this task started: going to the nearest, "
                  + (int)Math.sqrt(Vec3.atCenterOf(far.get()).distanceToSqr(from)) + " blocks from there."
            );
         }

         return anywhere;
      }

      @Override
      protected Task getWanderTask(AltoClef mod) {
         if (WorkArea.anchor().isPresent() && WorkArea.firstTime("explore:" + this.resourceName())) {
            Debug.logMessage("No " + this.resourceName() + " known nearby: exploring to find some.");
         }

         return super.getWanderTask(mod);
      }

      public static Tuple<Double, Optional<BlockPos>> getClosestBlock(AltoClef mod, Vec3 pos, Block... blocks) {
         Optional<BlockPos> closestBlock = mod.getBlockScanner()
            .getNearestBlock(pos, check -> mod.getBlockScanner().isUnreachable(check) ? false : WorldHelper.canBreak(check), blocks);
         return new Tuple(closestBlock.<Double>map(blockPos -> BlockPosVer.getSquaredDistance(blockPos, pos)).orElse(Double.POSITIVE_INFINITY), closestBlock);
      }

      @Override
      protected Vec3 getOriginPos(AltoClef mod) {
         return mod.getPlayer().position();
      }

      @Override
      protected Task onTick() {
         AltoClef mod = AltoClef.getInstance();
         if (mod.getClientBaritone().getPathingBehavior().isPathing()) {
            this.progressChecker.reset();
         }

         if (this.miningPos != null && !this.progressChecker.check(mod)) {
            mod.getClientBaritone().getPathingBehavior().forceCancel();
            Debug.logMessage("Failed to mine block. Suggesting it may be unreachable.");
            mod.getBlockScanner().requestBlockUnreachable(this.miningPos, 2);
            this.blacklist.add(this.miningPos);
            this.miningPos = null;
            this.progressChecker.reset();
         }

         return super.onTick();
      }

      @Override
      protected Task getGoalTask(Object obj) {
         if (!(obj instanceof BlockPos newPos)) {
            if (obj instanceof ItemEntity) {
               this.miningPos = null;
               return this._pickupTask;
            } else {
               throw new UnsupportedOperationException(
                  "Shouldn't try to get the goal from object " + obj + " of type " + (obj != null ? obj.getClass().toString() : "(null object)")
               );
            }
         } else {
            if (this.miningPos == null || !this.miningPos.equals(newPos)) {
               this.progressChecker.reset();
            }

            this.miningPos = newPos;
            return new DestroyBlockTask(this.miningPos);
         }
      }

      @Override
      protected boolean isValid(AltoClef mod, Object obj) {
         if (obj instanceof BlockPos b) {
            return mod.getBlockScanner().isBlockAtPosition(b, this._blocks) && WorldHelper.canBreak(b);
         } else if (!(obj instanceof ItemEntity drop)) {
            return false;
         } else {
            Item item = drop.getItem().getItem();
            if (this._targets != null) {
               for (ItemTarget target : this._targets) {
                  if (target.matches(item)) {
                     return true;
                  }
               }
            }

            return false;
         }
      }

      @Override
      protected void onStart() {
         this.progressChecker.reset();
         this.miningPos = null;
      }

      @Override
      protected void onStop(Task interruptTask) {
      }

      @Override
      protected boolean isEqual(Task other) {
         return !(other instanceof MineAndCollectTask.MineOrCollectTask task)
            ? false
            : Arrays.equals(task._blocks, this._blocks) && Arrays.equals(task._targets, this._targets);
      }

      @Override
      protected String toDebugString() {
         return "Mining or Collecting";
      }

      public boolean isMining() {
         return this.miningPos != null;
      }

      public BlockPos miningPos() {
         return this.miningPos;
      }
   }
}

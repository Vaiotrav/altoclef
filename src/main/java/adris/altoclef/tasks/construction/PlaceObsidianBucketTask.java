package adris.altoclef.tasks.construction;

import adris.altoclef.AltoClef;
import adris.altoclef.BotBehaviour;
import adris.altoclef.Debug;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.tasks.InteractWithBlockTask;
import adris.altoclef.tasks.movement.GetToBlockTask;
import adris.altoclef.tasks.movement.TimeoutWanderTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.trackers.BlockScanner;
import adris.altoclef.util.ItemTarget;
import adris.altoclef.util.helpers.ItemHelper;
import adris.altoclef.util.helpers.WorldHelper;
import adris.altoclef.util.progresscheck.MovementProgressChecker;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;

public class PlaceObsidianBucketTask extends Task {
   public static final Vec3i[] CAST_FRAME = new Vec3i[]{
      new Vec3i(0, -1, 0),
      new Vec3i(0, -1, -1),
      new Vec3i(0, -1, 1),
      new Vec3i(-1, -1, 0),
      new Vec3i(1, -1, 0),
      new Vec3i(0, 0, -1),
      new Vec3i(0, 0, 1),
      new Vec3i(-1, 0, 0),
      new Vec3i(1, 0, 0),
      new Vec3i(1, 1, 0)
   };
   private final MovementProgressChecker _progressChecker = new MovementProgressChecker();
   private final BlockPos _pos;
   private BlockPos _currentCastTarget;
   private BlockPos _currentDestroyTarget;

   public PlaceObsidianBucketTask(BlockPos pos) {
      this._pos = pos;
   }

   @Override
   protected void onStart() {
      BotBehaviour botBehaviour = AltoClef.getInstance().getBehaviour();
      botBehaviour.push();
      botBehaviour.avoidBlockBreaking(this::isBlockInCastFrame);
      botBehaviour.avoidBlockPlacing(this::isBlockInCastWaterOrLava);
      this._progressChecker.reset();
      Debug.logInternal("Started onStart method");
      Debug.logInternal("Behaviour pushed");
      Debug.logInternal("Avoiding block breaking");
      Debug.logInternal("Avoiding block placing");
      Debug.logInternal("Progress checker reset");
   }

   private boolean isBlockInCastFrame(BlockPos block) {
      return Arrays.stream(CAST_FRAME).map(this._pos::offset).anyMatch(block::equals);
   }

   private boolean isBlockInCastWaterOrLava(BlockPos blockPos) {
      BlockPos waterTarget = this._pos.above();
      Debug.logInternal("blockPos: " + blockPos);
      Debug.logInternal("waterTarget: " + waterTarget);
      return blockPos.equals(this._pos) || blockPos.equals(waterTarget);
   }

   @Override
   protected Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      if (mod.getClientBaritone().getPathingBehavior().isPathing()) {
         this._progressChecker.reset();
      }

      if (mod.getBlockScanner().isBlockAtPosition(this._pos, Blocks.OBSIDIAN) && mod.getBlockScanner().isBlockAtPosition(this._pos.above(), Blocks.WATER)) {
         return new ClearLiquidTask(this._pos.above());
      }

      if (!mod.getItemStorage().hasItem(Items.WATER_BUCKET)) {
         this._progressChecker.reset();
         return TaskCatalogue.getItemTask(Items.WATER_BUCKET, 1);
      }

      if (!mod.getItemStorage().hasItem(Items.LAVA_BUCKET) && !mod.getBlockScanner().isBlockAtPosition(this._pos, Blocks.LAVA)) {
         this._progressChecker.reset();
         return TaskCatalogue.getItemTask(Items.LAVA_BUCKET, 1);
      }

      if (!this._progressChecker.check(mod)) {
         mod.getClientBaritone().getPathingBehavior().forceCancel();
         mod.getBlockScanner().requestBlockUnreachable(this._pos);
         this._progressChecker.reset();
         return new TimeoutWanderTask(5.0F);
      }

      if (this._currentCastTarget != null) {
         if (!WorldHelper.isSolidBlock(this._currentCastTarget)) {
            return new PlaceBlockTask(this._currentCastTarget, moldBlocks(mod));
         }

         this._currentCastTarget = null;
      }

      if (this._currentDestroyTarget != null) {
         if (WorldHelper.isSolidBlock(this._currentDestroyTarget)) {
            return new DestroyBlockTask(this._currentDestroyTarget);
         }

         this._currentDestroyTarget = null;
      }

      if (this._currentCastTarget != null && WorldHelper.isSolidBlock(this._currentCastTarget)) {
         this._currentCastTarget = null;
      }

      for (Vec3i castPosRelative : CAST_FRAME) {
         BlockPos castPos = this._pos.offset(castPosRelative);
         if (!WorldHelper.isSolidBlock(castPos)) {
            this._currentCastTarget = castPos;
            Debug.logInternal("Building cast frame...");
            return null;
         }
      }

      if (mod.getWorld().getBlockState(this._pos).getBlock() != Blocks.LAVA) {
         BlockPos targetPos = this._pos.offset(-1, 1, 0);
         if (!mod.getPlayer().blockPosition().equals(targetPos) && mod.getItemStorage().hasItem(Items.LAVA_BUCKET)) {
            Debug.logInternal("Positioning player before placing lava...");
            return new GetToBlockTask(targetPos, false);
         } else if (WorldHelper.isSolidBlock(this._pos)) {
            Debug.logInternal("Clearing space around lava...");
            this._currentDestroyTarget = this._pos;
            return null;
         } else if (WorldHelper.isSolidBlock(this._pos.above())) {
            Debug.logInternal("Clearing space around lava...");
            this._currentDestroyTarget = this._pos.above();
            return null;
         } else if (WorldHelper.isSolidBlock(this._pos.above(2))) {
            Debug.logInternal("Clearing space around lava...");
            this._currentDestroyTarget = this._pos.above(2);
            return null;
         } else {
            Debug.logInternal("Placing lava for cast...");
            return new InteractWithBlockTask(new ItemTarget(Items.LAVA_BUCKET, 1), Direction.WEST, this._pos.offset(1, 0, 0), false);
         }
      } else {
         BlockPos waterCheck = this._pos.above();
         if (mod.getWorld().getBlockState(waterCheck).getBlock() != Blocks.WATER) {
            Debug.logInternal("Placing water for cast...");
            BlockPos targetPos = this._pos.offset(-1, 1, 0);
            if (!mod.getPlayer().blockPosition().equals(targetPos) && mod.getItemStorage().hasItem(Items.WATER_BUCKET)) {
               Debug.logInternal("Positioning player before placing water...");
               return new GetToBlockTask(targetPos, false);
            } else if (WorldHelper.isSolidBlock(waterCheck)) {
               this._currentDestroyTarget = waterCheck;
               return null;
            } else if (WorldHelper.isSolidBlock(waterCheck.above())) {
               this._currentDestroyTarget = waterCheck.above();
               return null;
            } else {
               return new InteractWithBlockTask(new ItemTarget(Items.WATER_BUCKET, 1), Direction.WEST, this._pos.offset(1, 1, 0), true);
            }
         } else {
            return null;
         }
      }
   }

   @Override
   protected void onStop(Task interruptTask) {
      if (AltoClef.getInstance().getBehaviour() != null) {
         AltoClef.getInstance().getBehaviour().pop();
         Debug.logInternal("Behaviour popped.");
      }
   }

   @Override
   public boolean isFinished() {
      BlockScanner blockTracker = AltoClef.getInstance().getBlockScanner();
      BlockPos pos = this._pos;
      boolean isObsidian = blockTracker.isBlockAtPosition(pos, Blocks.OBSIDIAN);
      Debug.logInternal("isObsidian: " + isObsidian);
      boolean isNotWaterAbove = !blockTracker.isBlockAtPosition(pos.above(), Blocks.WATER);
      Debug.logInternal("isNotWaterAbove: " + isNotWaterAbove);
      boolean isFinished = isObsidian && isNotWaterAbove;
      Debug.logInternal("isFinished: " + isFinished);
      return isFinished;
   }

   @Override
   protected boolean isEqual(Task other) {
      if (other instanceof PlaceObsidianBucketTask task) {
         boolean isEqual = task.getPos().equals(this.getPos());
         Debug.logInternal("isEqual: " + isEqual);
         return isEqual;
      } else {
         Debug.logInternal("isEqual: false");
         return false;
      }
   }

   @Override
   protected String toDebugString() {
      return "Placing obsidian at " + this._pos + " with a cast";
   }

   /**
    * portal-key: blocks the cast cup may be made of. Throwaway blocks, but never ones that fall (sand, gravel: the cup
    * would collapse under the lava), burn (leaves: the lava sets them alight) or hurt (magma).
    */
   public static Block[] moldBlocks(AltoClef mod) {
      return Arrays.stream(ItemHelper.itemsToBlocks(mod.getModSettings().getThrowawayItems(mod))).filter(PlaceObsidianBucketTask::isMoldBlock).toArray(Block[]::new);
   }

   public static boolean isMoldBlock(Block b) {
      return b != null && b != Blocks.AIR && !(b instanceof FallingBlock) && !b.defaultBlockState().ignitedByLava() && b != Blocks.MAGMA_BLOCK
         && !Arrays.asList(ItemHelper.itemsToBlocks(ItemHelper.LEAVES)).contains(b);
   }

   public BlockPos getPos() {
      Debug.logInternal("Entering getPos()");
      return this._pos;
   }
}

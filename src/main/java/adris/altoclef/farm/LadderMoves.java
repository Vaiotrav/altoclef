package adris.altoclef.farm;

import adris.altoclef.AltoClef;
import adris.altoclef.util.helpers.LookHelper;
import adris.altoclef.util.helpers.StorageHelper;
import adris.altoclef.util.slots.Slot;
import baritone.api.utils.input.Input;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Moves on the farm's ladder column (farm-local x 20, z 11, against the pillar at x 21), done the way a player does
 * them: climbing with jump, getting off over the top by pushing toward the block beside the top rung, digging and
 * placing by clicking faces. Shared by {@link AccessLadderTask}, {@link OpenHatchTask} and {@link FarmLadderTask}.
 */
final class LadderMoves {
   private LadderMoves() {
   }

   static void release(AltoClef mod) {
      mod.getInputControls().release(Input.JUMP);
      mod.getInputControls().release(Input.SNEAK);
      mod.getInputControls().release(Input.MOVE_FORWARD);
      mod.getInputControls().release(Input.MOVE_BACK);
      mod.getInputControls().release(Input.CLICK_LEFT);
   }

   /** Feet in the column's block. */
   static boolean inColumn(LocalPlayer p, int ladderX, int z) {
      return (int)Math.floor(p.getX()) == ladderX && (int)Math.floor(p.getZ()) == z;
   }

   /** Standing on top of the block at (x, top - 1, z). */
   static boolean standingOn(LocalPlayer p, int x, int top, int z) {
      return p.onGround() && (int)Math.floor(p.getX()) == x && (int)Math.floor(p.getZ()) == z && Math.abs(p.getY() - top) < 0.6;
   }

   /** Face along {@code dir}, level, keeping in line with the column's centre. */
   static void face(AltoClef mod, int ladderX, int z, Direction dir) {
      LocalPlayer p = mod.getPlayer();
      LookHelper.lookAt(mod, new Vec3(ladderX + 0.5 + dir.getStepX() * 8, p.getEyeY(), z + 0.5 + dir.getStepZ() * 8));
   }

   /**
    * One tick of going up the column at (ladderX, z) and off it toward {@code dir}, onto the block next to the column
    * whose top is at height {@code top}: jump up the rungs, and for the last block also push toward that block, so the
    * climb carries over its edge. True once standing on it.
    */
   static boolean climbOff(AltoClef mod, int ladderX, int z, int top, Direction dir) {
      LocalPlayer p = mod.getPlayer();
      if (standingOn(p, ladderX + dir.getStepX(), top, z + dir.getStepZ())) {
         release(mod);
         return true;
      }

      face(mod, ladderX, z, dir);
      mod.getInputControls().release(Input.SNEAK);
      mod.getInputControls().release(Input.MOVE_BACK);
      mod.getInputControls().release(Input.CLICK_LEFT);
      double feet = p.getY();
      if (feet < top - 1.2) {
         mod.getInputControls().release(Input.MOVE_FORWARD);
         mod.getInputControls().hold(Input.JUMP);
         return false;
      }

      mod.getInputControls().hold(Input.MOVE_FORWARD);
      // No jump once level with the top: a jump on landing would carry on past it.
      if (feet < top - 0.02 && !p.onGround()) {
         mod.getInputControls().hold(Input.JUMP);
      } else {
         mod.getInputControls().release(Input.JUMP);
      }

      return false;
   }

   /** Look at the block and hold attack, with the best tool for it in hand. */
   static void dig(AltoClef mod, BlockPos pos) {
      LookHelper.lookAt(mod, Vec3.atCenterOf(pos));
      BlockState state = mod.getWorld().getBlockState(pos);
      Optional<Slot> best = StorageHelper.getBestToolSlot(mod, state);
      if (best.isPresent()) {
         ItemStack tool = StorageHelper.getItemStackInSlot(best.get());
         if (!tool.isEmpty()) {
            mod.getSlotHandler().forceEquipItem(tool.getItem());
         }
      }

      mod.getInputControls().hold(Input.CLICK_LEFT);
   }

   /**
    * Put the item against {@code face} of {@code against} (the game puts it on that side, or into the clicked block if
    * that can be replaced, like water). Returns false if there is none of it in the inventory.
    */
   static boolean place(AltoClef mod, Item item, BlockPos against, Direction face) {
      if (!mod.getSlotHandler().forceEquipItem(item)) {
         return false;
      }

      Minecraft mc = Minecraft.getInstance();
      // Never click with something else in hand: a cobblestone where a ladder goes would block the column.
      if (mc.gameMode != null && mc.player != null && mc.player.getMainHandItem().is(item)) {
         Vec3 hit = Vec3.atCenterOf(against).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
         mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, against, false));
      }

      return true;
   }

   static boolean isLadder(BlockState state) {
      return state.getBlock() instanceof LadderBlock;
   }

   /** Nothing to dig: air, water or anything else a block can be put into. */
   static boolean isOpen(BlockState state) {
      return state.isAir() || state.canBeReplaced();
   }

   /** Whether going down the column from {@code fromY} to the sea is safe all the way (see {@link FarmAccessPlan#safeDrop}). */
   static boolean safeDrop(AltoClef mod, int ladderX, int fromY, int z, int seaY) {
      return FarmAccessPlan.safeDrop(y -> {
         BlockPos pos = new BlockPos(ladderX, y, z);
         BlockState s = mod.getWorld().getBlockState(pos);
         // Source or flowing (one fluid in 26.4), waterlogged blocks and kelp too; no tags needed.
         if (s.getFluidState().getType() == Fluids.WATER) {
            return FarmAccessPlan.Space.WATER;
         }

         if (isLadder(s)) {
            return FarmAccessPlan.Space.RUNG;
         }

         // A torch or the like doesn't stop a fall: only something with a shape to land on does.
         return s.getCollisionShape(mod.getWorld(), pos).isEmpty() ? FarmAccessPlan.Space.AIR : FarmAccessPlan.Space.BLOCK;
      }, fromY, seaY);
   }

   /** From the player to the middle of a block. */
   static double distance(AltoClef mod, BlockPos to) {
      return mod.getPlayer().position().distanceTo(Vec3.atCenterOf(to));
   }
}

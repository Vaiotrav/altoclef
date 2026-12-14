package adris.altoclef.farm;

import adris.altoclef.farm.CreeperFarmDesign.Cell;
import adris.altoclef.farm.CreeperFarmDesign.Stage;
import baritone.api.schematic.ISchematic;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;

/**
 * One build stage of {@link CreeperFarmDesign} as a Baritone {@link ISchematic}: cells outside the stage are not
 * part of the schematic, so Baritone leaves them alone.
 *
 * <p>Orientation-free blocks (trapdoor facing, ladder side, fence connections, chest facing/type) are accepted in any
 * orientation via Baritone's {@code buildIgnoreProperties} during the build; trapdoors must still be top-half and
 * closed. Hoppers get their own stage with facing checked, so they point down into the chests.</p>
 */
public class FarmSchematic implements ISchematic {
   private final CreeperFarmDesign design;
   private final Stage stage;

   public FarmSchematic(CreeperFarmDesign design, Stage stage) {
      this.design = design;
      this.stage = stage;
   }

   @Override
   public int widthX() {
      return CreeperFarmDesign.WIDTH_X;
   }

   @Override
   public int heightY() {
      return this.design.heightY();
   }

   @Override
   public int lengthZ() {
      return CreeperFarmDesign.LENGTH_Z;
   }

   @Override
   public boolean inSchematic(int x, int y, int z, BlockState current) {
      Cell cell = this.design.cell(x, y, z);
      return this.stage.includes(cell, y - CreeperFarmDesign.BELOW);
   }

   @Override
   public BlockState desiredState(int x, int y, int z, BlockState current, List<BlockState> available) {
      Cell cell = this.design.cell(x, y, z);
      if (!this.stage.includes(cell, y - CreeperFarmDesign.BELOW)) {
         return current;
      }

      return desired(cell, current, available);
   }

   /** The block state Baritone should aim for, given what is there now. */
   public static BlockState desired(Cell cell, BlockState current, List<BlockState> available) {
      switch (cell) {
         case AIR:
            return Blocks.AIR.defaultBlockState();
         case SOLID:
            return Blocks.COBBLESTONE.defaultBlockState();
         case ANY_SOLID:
            if (!current.isAir() && current.isSolidRender() && !(current.getBlock() instanceof ChestBlock)) {
               return current;
            }

            return Blocks.COBBLESTONE.defaultBlockState();
         case GLASS:
            return Blocks.GLASS.defaultBlockState();
         case TRAPDOOR_TOP:
            if (current.getBlock() instanceof TrapDoorBlock && current.getValue(TrapDoorBlock.HALF) == Half.TOP && !current.getValue(TrapDoorBlock.OPEN)) {
               return current;
            }

            Block trapdoor = pick(available, TrapDoorBlock.class, Blocks.OAK_TRAPDOOR);
            return trapdoor.defaultBlockState().setValue(TrapDoorBlock.HALF, Half.TOP).setValue(TrapDoorBlock.OPEN, false);
         case LADDER:
            return current.getBlock() instanceof LadderBlock ? current : Blocks.LADDER.defaultBlockState();
         case FENCE:
            if (current.getBlock() instanceof FenceBlock && current.getBlock() != Blocks.NETHER_BRICK_FENCE) {
               return current;
            }

            return pick(available, FenceBlock.class, Blocks.OAK_FENCE).defaultBlockState();
         case TORCH:
            return current.getBlock() == Blocks.TORCH ? current : Blocks.TORCH.defaultBlockState();
         case CHEST:
            return current.getBlock() == Blocks.CHEST ? current : Blocks.CHEST.defaultBlockState();
         case HOPPER:
            if (current.getBlock() == Blocks.HOPPER && current.getValue(HopperBlock.FACING) != Direction.DOWN) {
               // Wrong way round: break it and place again.
               return Blocks.AIR.defaultBlockState();
            }

            return Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN);
         default:
            return current;
      }
   }

   private static Block pick(List<BlockState> available, Class<? extends Block> kind, Block fallback) {
      if (available != null) {
         for (BlockState s : available) {
            if (s != null && kind.isInstance(s.getBlock()) && s.getBlock() != Blocks.IRON_TRAPDOOR && s.getBlock() != Blocks.NETHER_BRICK_FENCE) {
               return s.getBlock();
            }
         }
      }

      return fallback;
   }

   /** Our own check of "this cell is done" (matches what Baritone accepts with the ignore list in place). */
   public static boolean isCorrect(Cell cell, BlockState state, BlockGetter level, BlockPos pos) {
      return switch (cell) {
         case AIR -> state.isAir();
         case SOLID -> state.getBlock() == Blocks.COBBLESTONE;
         case ANY_SOLID -> !state.isAir() && state.isSolidRender();
         case GLASS -> state.getBlock() == Blocks.GLASS;
         case TRAPDOOR_TOP -> state.getBlock() instanceof TrapDoorBlock && state.getValue(TrapDoorBlock.HALF) == Half.TOP && !state.getValue(TrapDoorBlock.OPEN);
         case LADDER -> state.getBlock() instanceof LadderBlock;
         case FENCE -> state.getBlock() instanceof FenceBlock;
         case TORCH -> state.getBlock() == Blocks.TORCH || state.getBlock() == Blocks.WALL_TORCH;
         case CHEST -> state.getBlock() instanceof ChestBlock;
         case HOPPER -> state.getBlock() == Blocks.HOPPER && state.getValue(HopperBlock.FACING) == Direction.DOWN;
         case WATER_SOURCE -> state.getFluidState().isSourceOfType(net.minecraft.world.level.material.Fluids.WATER);
         default -> true;
      };
   }
}

package adris.altoclef.farm;

import adris.altoclef.farm.CreeperFarmDesign.Cell;
import baritone.api.schematic.ISchematic;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Removes scaffold blocks (dirt) in a box around the farm, from the sea surface to above the AFK platform,
 * except where the design itself wants a block (the access pillars may be dirt and stay).
 */
public class CleanupSchematic implements ISchematic {
   public static final int MARGIN = 4;
   public static final Block SCAFFOLD = Blocks.DIRT;
   private final CreeperFarmDesign design;
   private final BlockPos origin;
   private final int height;

   public CleanupSchematic(CreeperFarmDesign design, int seaY) {
      this.design = design;
      BlockPos o = design.origin();
      this.origin = new BlockPos(o.getX() - MARGIN, seaY, o.getZ() - MARGIN);
      int top = o.getY() + design.heightY() + 3;
      this.height = Math.max(1, top - seaY);
   }

   public BlockPos origin() {
      return this.origin;
   }

   @Override
   public int widthX() {
      return CreeperFarmDesign.WIDTH_X + 2 * MARGIN;
   }

   @Override
   public int heightY() {
      return this.height;
   }

   @Override
   public int lengthZ() {
      return CreeperFarmDesign.LENGTH_Z + 2 * MARGIN;
   }

   /** True if the design needs a block at this (cleanup-local) spot. */
   private boolean structure(int x, int y, int z) {
      BlockPos world = this.origin.offset(x, y, z);
      BlockPos d = world.subtract(this.design.origin());
      if (this.design.access && FarmAccessPlan.kindAt(d.getX(), d.getY() - CreeperFarmDesign.BELOW, d.getZ(), this.design.baseY) != FarmAccessPlan.Kind.NONE) {
         // The access ladder's pillar and step stay, whatever they are made of.
         return true;
      }

      Cell cell = this.design.cell(d.getX(), d.getY(), d.getZ());
      return cell != Cell.DONT_CARE && cell != Cell.AIR && cell != Cell.WATER_FLOW && cell != Cell.WATER_SOURCE;
   }

   @Override
   public boolean inSchematic(int x, int y, int z, BlockState current) {
      return current.getBlock() == SCAFFOLD && !this.structure(x, y, z);
   }

   @Override
   public BlockState desiredState(int x, int y, int z, BlockState current, List<BlockState> available) {
      return this.inSchematic(x, y, z, current) ? Blocks.AIR.defaultBlockState() : current;
   }
}

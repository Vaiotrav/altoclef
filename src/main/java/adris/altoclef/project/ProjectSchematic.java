package adris.altoclef.project;

import baritone.api.schematic.ISchematic;
import java.util.List;
import java.util.Set;
import net.minecraft.world.level.block.state.BlockState;

/**
 * One layer of a placed design for Baritone's builder: only that layer's cells are part of the schematic (minus
 * cells given up on), so Baritone leaves everything else alone. Detail work (second slabs, water, ...) is not
 * Baritone's: see {@link ProjectPlan}.
 */
public final class ProjectSchematic implements ISchematic {
   private final ProjectPlan plan;
   private final int layer;
   private final Set<Long> skipped;

   public ProjectSchematic(ProjectPlan plan, int layer, Set<Long> skipped) {
      this.plan = plan;
      this.layer = layer;
      this.skipped = skipped;
   }

   /** Pack local coordinates (for the skipped set). */
   public static long key(int x, int y, int z) {
      return ((long)x & 0x1FFFFF) << 42 | ((long)y & 0x1FFFFF) << 21 | (long)z & 0x1FFFFF;
   }

   @Override
   public int widthX() {
      return this.plan.grid.width();
   }

   @Override
   public int heightY() {
      return this.plan.grid.height();
   }

   @Override
   public int lengthZ() {
      return this.plan.grid.length();
   }

   @Override
   public boolean inSchematic(int x, int y, int z, BlockState current) {
      if (y != this.layer || !this.plan.grid.inside(x, y, z)) {
         return false;
      }

      return this.plan.forBaritone(this.plan.id(x, y, z)) && !this.skipped.contains(key(x, y, z));
   }

   @Override
   public BlockState desiredState(int x, int y, int z, BlockState current, List<BlockState> available) {
      if (!this.inSchematic(x, y, z, current)) {
         return current;
      }

      return this.plan.desired(this.plan.id(x, y, z), current);
   }
}

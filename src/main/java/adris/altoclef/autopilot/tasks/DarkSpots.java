package adris.altoclef.autopilot.tasks;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** Finds surface spots near home where monsters could spawn: solid ground, air above, block light 0. */
public final class DarkSpots {
   private DarkSpots() {
   }

   /** Spots as {x, y, z} (the air block above the ground). Only loaded chunks are looked at. */
   public static List<int[]> find(Level level, BlockPos center, int radius) {
      List<int[]> out = new ArrayList<>();
      if (level == null) {
         return out;
      }

      for (int dx = -radius; dx <= radius; dx++) {
         for (int dz = -radius; dz <= radius; dz++) {
            if (dx * dx + dz * dz > radius * radius) {
               continue;
            }

            int x = center.getX() + dx;
            int z = center.getZ() + dz;
            BlockPos probe = new BlockPos(x, center.getY(), z);
            if (!level.isLoaded(probe)) {
               continue;
            }

            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos spot = new BlockPos(x, y, z);
            BlockPos ground = spot.below();
            BlockState g = level.getBlockState(ground);
            BlockState at = level.getBlockState(spot);
            if (!at.isAir() || !g.isFaceSturdy(level, ground, Direction.UP) || !g.getFluidState().isEmpty()) {
               continue;
            }

            if (Math.abs(y - center.getY()) > 12) {
               // A cliff or a pit far above/below home is not part of it.
               continue;
            }

            if (level.getBrightness(LightLayer.BLOCK, spot) == 0) {
               out.add(new int[]{x, y, z});
            }
         }
      }

      return out;
   }
}

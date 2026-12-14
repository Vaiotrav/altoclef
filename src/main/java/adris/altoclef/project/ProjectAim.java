package adris.altoclef.project;

import adris.altoclef.design.Footprint;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

/** Where a new design goes: the block you look at (up to 96 blocks away) and the way you face. */
public record ProjectAim(BlockPos anchor, String facing, boolean looked) {
   public static final double RANGE = 96.0;

   /** Where the player aims now, or null when not in a world. */
   public static ProjectAim now() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || mc.level == null) {
         return null;
      }

      Camera camera = mc.gameRenderer.mainCamera();
      Vec3 from = camera.position();
      Vector3fc f = camera.forwardVector();
      Vec3 dir = new Vec3(f.x(), f.y(), f.z()).normalize();
      String facing = lookFacing();
      BlockHitResult hit = mc.level.clip(new ClipContext(from, from.add(dir.scale(RANGE)), ClipContext.Block.OUTLINE, ClipContext.Fluid.SOURCE_ONLY, mc.player));
      if (hit.getType() == HitResult.Type.BLOCK) {
         BlockPos pos = hit.getBlockPos();
         BlockState state = mc.level.getBlockState(pos);
         // Grass, flowers, snow layers and water are built over: the design starts in their place.
         BlockPos anchor = state.canBeReplaced() ? pos : pos.relative(hit.getDirection());
         return new ProjectAim(anchor, facing, true);
      }

      // Looking at the sky: start two blocks in front of your feet.
      int[] step = Footprint.step(facing);
      return new ProjectAim(mc.player.blockPosition().offset(step[0] * 2, 0, step[1] * 2), facing, false);
   }

   /** The horizontal way the camera looks (Shoulder Surfing's camera included), "north"/"east"/"south"/"west". */
   public static String lookFacing() {
      Minecraft mc = Minecraft.getInstance();
      Vector3fc f = mc.gameRenderer.mainCamera().forwardVector();
      double hx = f.x();
      double hz = f.z();
      if (hx * hx + hz * hz > 0.0025) {
         return Math.abs(hx) > Math.abs(hz) ? (hx > 0 ? "east" : "west") : (hz > 0 ? "south" : "north");
      }

      return mc.player != null ? Footprint.fromYaw(mc.player.getYRot()) : "south";
   }
}

package adris.altoclef.ui;

import adris.altoclef.AltoClef;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.ui.screen.QuantityPromptScreen;
import adris.altoclef.util.helpers.HuntTargets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

/**
 * Point-to-command (default key J). Casts a ray from the <b>camera</b> (not the player's eyes), so it follows the
 * crosshair in third person and with Shoulder Surfing.
 * <ul>
 *   <li>Mob: count popup, then {@code @hunt <type> N}. Protected mobs (players, villagers, golems, pets) are refused.</li>
 *   <li>Block the bot can get: quantity popup, then {@code @get <item> N} (or queue it, or "Go here").</li>
 *   <li>Anything else (or Shift held): {@code @goto} that spot.</li>
 * </ul>
 */
public final class PointCommand {
   public static final double BLOCK_RANGE = 256.0;
   public static final double ENTITY_RANGE = 96.0;
   private static final Map<Block, String> ORE_DROPS = new LinkedHashMap<>();

   static {
      ORE_DROPS.put(Blocks.COAL_ORE, "coal");
      ORE_DROPS.put(Blocks.DEEPSLATE_COAL_ORE, "coal");
      ORE_DROPS.put(Blocks.IRON_ORE, "raw_iron");
      ORE_DROPS.put(Blocks.DEEPSLATE_IRON_ORE, "raw_iron");
      ORE_DROPS.put(Blocks.COPPER_ORE, "raw_copper");
      ORE_DROPS.put(Blocks.DEEPSLATE_COPPER_ORE, "raw_copper");
      ORE_DROPS.put(Blocks.GOLD_ORE, "raw_gold");
      ORE_DROPS.put(Blocks.DEEPSLATE_GOLD_ORE, "raw_gold");
      ORE_DROPS.put(Blocks.NETHER_GOLD_ORE, "gold_nugget");
      ORE_DROPS.put(Blocks.DIAMOND_ORE, "diamond");
      ORE_DROPS.put(Blocks.DEEPSLATE_DIAMOND_ORE, "diamond");
      ORE_DROPS.put(Blocks.EMERALD_ORE, "emerald");
      ORE_DROPS.put(Blocks.DEEPSLATE_EMERALD_ORE, "emerald");
      ORE_DROPS.put(Blocks.LAPIS_ORE, "lapis_lazuli");
      ORE_DROPS.put(Blocks.DEEPSLATE_LAPIS_ORE, "lapis_lazuli");
      ORE_DROPS.put(Blocks.REDSTONE_ORE, "redstone");
      ORE_DROPS.put(Blocks.DEEPSLATE_REDSTONE_ORE, "redstone");
      ORE_DROPS.put(Blocks.NETHER_QUARTZ_ORE, "quartz");
      ORE_DROPS.put(Blocks.STONE, "cobblestone");
      ORE_DROPS.put(Blocks.DEEPSLATE, "cobbled_deepslate");
      ORE_DROPS.put(Blocks.GRASS_BLOCK, "dirt");
   }

   private PointCommand() {
   }

   public static void trigger() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || mc.level == null || AltoClef.getCommandExecutor() == null) {
         return;
      }

      Camera camera = mc.gameRenderer.mainCamera();
      Vec3 from = camera.position();
      Vector3fc f = camera.forwardVector();
      Vec3 dir = new Vec3(f.x(), f.y(), f.z()).normalize();
      boolean shift = mc.player.isShiftKeyDown();
      BlockHitResult blockHit = mc.level.clip(new ClipContext(from, from.add(dir.scale(BLOCK_RANGE)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
      double blockDist = blockHit.getType() == HitResult.Type.MISS ? BLOCK_RANGE : blockHit.getLocation().distanceTo(from);
      double entityDist = Math.min(blockDist, ENTITY_RANGE);
      Vec3 entityEnd = from.add(dir.scale(entityDist));
      EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
         mc.player,
         from,
         entityEnd,
         new AABB(from, entityEnd).inflate(1.0),
         e -> e != mc.player && e.isPickable() && !e.isSpectator(),
         entityDist * entityDist
      );
      if (entityHit != null && entityHit.getEntity() instanceof LivingEntity living && !shift) {
         onEntity(living);
      } else if (blockHit.getType() == HitResult.Type.BLOCK) {
         onBlock(blockHit, shift);
      } else {
         Vec3 end = entityHit != null ? entityHit.getEntity().position() : from.add(dir.scale(BLOCK_RANGE));
         gotoXZ(end);
      }
   }

   private static void onEntity(LivingEntity entity) {
      String name = HuntTargets.typeName(entity.getType());
      if (HuntTargets.isProtected(entity)) {
         CommandDispatch.confirm("Won't hunt " + entity.getDisplayName().getString() + ": players, villagers, golems, pets and named mobs are protected.");
         return;
      }

      if (!HuntTargets.isHuntableType(entity.getType())) {
         CommandDispatch.confirm("Can't hunt " + name + ".");
         return;
      }

      ItemStack icon = net.minecraft.world.item.SpawnEggItem.byId(entity.getType()).map(ItemStack::new).orElse(ItemStack.EMPTY);
      open(
         new QuantityPromptScreen(
            Component.literal("Hunt " + name),
            "How many to kill? Mob defense stays on.",
            icon,
            1,
            List.of(
               new QuantityPromptScreen.Action("Hunt", n -> CommandDispatch.run("hunt " + name + " " + n)),
               new QuantityPromptScreen.Action("Queue hunt", n -> CommandDispatch.enqueue("hunt " + name + " " + n))
            )
         )
      );
   }

   private static void onBlock(BlockHitResult hit, boolean shift) {
      BlockPos pos = hit.getBlockPos();
      Block block = Minecraft.getInstance().level.getBlockState(pos).getBlock();
      String gotoLine = gotoLineFor(hit);
      Optional<String> catalogue = shift ? Optional.empty() : catalogueNameFor(block);
      if (catalogue.isEmpty()) {
         CommandDispatch.run(gotoLine);
         return;
      }

      String item = catalogue.get();
      Item[] matches = TaskCatalogue.getItemMatches(item);
      ItemStack icon = matches.length > 0 ? new ItemStack(matches[0]) : new ItemStack(block.asItem());
      String blockName = BuiltInRegistries.BLOCK.getKey(block).getPath();
      open(
         new QuantityPromptScreen(
            Component.literal("Get " + item),
            "Pointed at " + blockName + " at " + pos.getX() + " " + pos.getY() + " " + pos.getZ(),
            icon,
            16,
            List.of(
               new QuantityPromptScreen.Action("Get", n -> CommandDispatch.run("get " + item + " " + n)),
               new QuantityPromptScreen.Action("Queue get", n -> CommandDispatch.enqueue("get " + item + " " + n)),
               new QuantityPromptScreen.Action("Go here", n -> CommandDispatch.run(gotoLine))
            )
         )
      );
   }

   private static String gotoLineFor(BlockHitResult hit) {
      BlockPos pos = hit.getBlockPos();
      if (hit.getDirection() == Direction.UP) {
         return "goto " + pos.getX() + " " + (pos.getY() + 1) + " " + pos.getZ();
      }

      return "goto " + pos.getX() + " " + pos.getZ();
   }

   private static void gotoXZ(Vec3 point) {
      CommandDispatch.run("goto " + (int)Math.floor(point.x) + " " + (int)Math.floor(point.z));
   }

   /** The catalogue name to use with @get for a block the player points at, if AltoClef knows how to get it. */
   public static Optional<String> catalogueNameFor(Block block) {
      String mapped = ORE_DROPS.get(block);
      if (mapped != null && TaskCatalogue.taskExists(mapped)) {
         return Optional.of(mapped);
      }

      Item item = block.asItem();
      if (item == null || item == Items.AIR) {
         return Optional.empty();
      }

      String path = BuiltInRegistries.ITEM.getKey(item).getPath();
      if (TaskCatalogue.taskExists(path)) {
         return Optional.of(path);
      }

      String multi = null;

      for (String name : TaskCatalogue.resourceNames()) {
         Item[] matches = TaskCatalogue.getItemMatches(name);

         for (Item m : matches) {
            if (m == item) {
               if (matches.length == 1) {
                  return Optional.of(name);
               }

               multi = name;
            }
         }
      }

      return Optional.ofNullable(multi);
   }

   private static void open(QuantityPromptScreen screen) {
      Minecraft.getInstance().gui.setScreen(screen);
   }
}

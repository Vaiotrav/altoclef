package adris.altoclef.autopilot.tasks;

import adris.altoclef.autopilot.McItems;
import baritone.api.BaritoneAPI;
import baritone.api.schematic.IStaticSchematic;
import baritone.api.schematic.format.ISchematicFormat;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;

/** Reads schematic files with Baritone's own readers (.litematic, .schem, .schematic) and counts materials. */
public final class SchematicFiles {
   private SchematicFiles() {
   }

   public record Loaded(IStaticSchematic schematic, Map<String, Integer> materials, int[] size, int blocks) {
   }

   public static Loaded load(File file) throws IOException {
      if (file == null || !file.isFile()) {
         throw new IOException("Schematic file not found: " + (file == null ? "?" : file.getPath()));
      }

      Optional<ISchematicFormat> format = BaritoneAPI.getProvider().getSchematicSystem().getByFile(file);
      if (format.isEmpty()) {
         throw new IOException("Baritone can't read " + file.getName() + " (use .litematic, .schem or .schematic)");
      }

      IStaticSchematic s;
      try (InputStream in = new FileInputStream(file)) {
         s = format.get().parse(in);
      }

      Map<String, Integer> materials = new LinkedHashMap<>();
      int blocks = 0;
      for (int x = 0; x < s.widthX(); x++) {
         for (int y = 0; y < s.heightY(); y++) {
            for (int z = 0; z < s.lengthZ(); z++) {
               BlockState state = s.getDirect(x, y, z);
               String item = itemFor(state);
               if (item != null) {
                  materials.merge(item, itemsFor(state), Integer::sum);
                  blocks++;
               }
            }
         }
      }

      return new Loaded(s, materials, new int[]{s.widthX(), s.heightY(), s.lengthZ()}, blocks);
   }

   /** The item that places this block state, or null for air, fluids and the second half of two-block things. */
   public static String itemFor(BlockState state) {
      if (state == null || state.isAir() || !state.getFluidState().isEmpty() && state.getBlock().asItem() == Items.AIR) {
         return null;
      }

      if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
         return null;
      }

      if (state.hasProperty(BlockStateProperties.BED_PART) && state.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD) {
         return null;
      }

      Item item = state.getBlock().asItem();
      return item == Items.AIR ? null : McItems.id(item);
   }

   public static int itemsFor(BlockState state) {
      if (state.hasProperty(BlockStateProperties.SLAB_TYPE) && state.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE) {
         return 2;
      }

      return 1;
   }
}

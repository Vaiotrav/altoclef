package adris.altoclef.project;

import adris.altoclef.Debug;
import adris.altoclef.design.BlockRenames;
import adris.altoclef.design.BlockStateString;
import com.mojang.serialization.Dynamic;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.datafix.fixes.BlockStateData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

/** Block state text <-> Minecraft block states and items (the one place the pure schematic code meets the game). */
public final class McStates {
   private static final Map<String, Optional<BlockState>> STATES = new ConcurrentHashMap<>();

   private McStates() {
   }

   /** The block for a namespaced id (old names renamed), or null if the game has none. */
   public static Block block(String id) {
      String ns = BlockStateString.namespaced(id);
      Identifier key = Identifier.tryParse(BlockRenames.modern(ns));
      if (key == null || !BuiltInRegistries.BLOCK.containsKey(key)) {
         return null;
      }

      return BuiltInRegistries.BLOCK.getValue(key);
   }

   /** The game's state for this text (unknown properties ignored), or null if the block doesn't exist. */
   public static BlockState state(String text) {
      return STATES.computeIfAbsent(text, t -> Optional.ofNullable(parse(BlockStateString.parse(t)))).orElse(null);
   }

   public static BlockState state(BlockStateString s) {
      return state(s.toString());
   }

   private static BlockState parse(BlockStateString s) {
      Block block = block(s.block());
      if (block == null) {
         return null;
      }

      BlockState state = block.defaultBlockState();
      for (Map.Entry<String, String> e : s.props().entrySet()) {
         Property<?> p = block.getStateDefinition().getProperty(e.getKey());
         if (p != null) {
            state = with(state, p, e.getValue());
         }
      }

      return state;
   }

   private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> p, String value) {
      Optional<T> v = p.getValue(value);
      return v.isPresent() ? state.setValue(p, v.get()) : state;
   }

   /** Canonical text of a game state. */
   public static BlockStateString text(BlockState state) {
      TreeMap<String, String> props = new TreeMap<>();
      for (Property<?> p : state.getProperties()) {
         props.put(p.getName(), valueName(state, p));
      }

      return BlockStateString.of(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(), props);
   }

   private static <T extends Comparable<T>> String valueName(BlockState state, Property<T> p) {
      return p.getName(state.getValue(p));
   }

   public static String blockId(Block block) {
      return BuiltInRegistries.BLOCK.getKey(block).toString();
   }

   /** Whether an item with this namespaced id exists. */
   public static boolean itemExists(String id) {
      Identifier key = Identifier.tryParse(BlockStateString.namespaced(id));
      return key != null && BuiltInRegistries.ITEM.containsKey(key) && BuiltInRegistries.ITEM.getValue(key) != Items.AIR;
   }

   /** The item for a namespaced id, or null. */
   public static Item item(String id) {
      Identifier key = Identifier.tryParse(BlockStateString.namespaced(id));
      if (key == null || !BuiltInRegistries.ITEM.containsKey(key)) {
         return null;
      }

      Item item = BuiltInRegistries.ITEM.getValue(key);
      return item == Items.AIR ? null : item;
   }

   public static String itemId(Item item) {
      return BuiltInRegistries.ITEM.getKey(item).toString();
   }

   /** "minecraft:stone_bricks" -> "stone bricks". */
   public static String niceName(String id) {
      String p = id.indexOf(':') >= 0 ? id.substring(id.indexOf(':') + 1) : id;
      return p.replace('_', ' ');
   }

   /** The game's data version, written into saved schematics. */
   public static int dataVersion() {
      try {
         return SharedConstants.getCurrentVersion().dataVersion().version();
      } catch (Throwable t) {
         return 4400;
      }
   }

   /** Legacy (pre-1.13) block id * 16 + data -> state text, for MCEdit {@code .schematic} files. */
   public static String legacy(int key) {
      try {
         Dynamic<?> tag = BlockStateData.getTag(key);
         return tag == null ? null : legacyText(tag);
      } catch (Throwable t) {
         Debug.logInternal("legacy block " + key + ": " + t.getMessage());
         return null;
      }
   }

   private static <T> String legacyText(Dynamic<T> tag) {
      String name = tag.get("Name").asString().result().orElse(BlockStateString.AIR);
      TreeMap<String, String> props = new TreeMap<>();
      Optional<Dynamic<T>> properties = tag.get("Properties").result();
      if (properties.isPresent()) {
         Optional<Map<Dynamic<T>, Dynamic<T>>> map = properties.get().getMapValues().result();
         map.ifPresent(m -> m.forEach((k, v) -> {
            String kk = k.asString().result().orElse(null);
            String vv = v.asString().result().orElse(null);
            if (kk != null && vv != null) {
               props.put(kk, vv);
            }
         }));
      }

      return BlockRenames.from113(BlockStateString.of(name, props)).toString();
   }
}

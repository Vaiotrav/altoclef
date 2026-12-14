package adris.altoclef.design;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * A block state as text, e.g. {@code minecraft:oak_stairs[facing=north,half=bottom]}: a namespaced block id and its
 * properties, kept sorted so that equal states have equal text. Immutable; pure Java (no Minecraft classes), so the
 * schematic code can be unit tested.
 */
public final class BlockStateString {
   public static final String AIR = "minecraft:air";
   public static final String VOID = "minecraft:structure_void";
   private final String block;
   private final Map<String, String> props;
   private final String text;

   private BlockStateString(String block, TreeMap<String, String> props) {
      this.block = block;
      this.props = Collections.unmodifiableMap(props);
      StringBuilder sb = new StringBuilder(block);
      if (!props.isEmpty()) {
         sb.append('[');
         boolean first = true;
         for (Map.Entry<String, String> e : props.entrySet()) {
            if (!first) {
               sb.append(',');
            }

            sb.append(e.getKey()).append('=').append(e.getValue());
            first = false;
         }

         sb.append(']');
      }

      this.text = sb.toString();
   }

   /** Parse {@code [namespace:]id[k=v,...]}; the namespace defaults to {@code minecraft}. Never throws: junk becomes air. */
   public static BlockStateString parse(String s) {
      if (s == null) {
         return of(AIR);
      }

      String t = s.trim().toLowerCase(java.util.Locale.ROOT);
      String id = t;
      TreeMap<String, String> props = new TreeMap<>();
      int open = t.indexOf('[');
      if (open >= 0) {
         id = t.substring(0, open);
         int close = t.lastIndexOf(']');
         String body = t.substring(open + 1, close > open ? close : t.length());
         for (String part : body.split(",")) {
            int eq = part.indexOf('=');
            if (eq > 0) {
               String k = part.substring(0, eq).trim();
               String v = part.substring(eq + 1).trim();
               if (!k.isEmpty() && !v.isEmpty()) {
                  props.put(k, v);
               }
            }
         }
      }

      return new BlockStateString(namespaced(id.trim()), props);
   }

   /** A block with no properties. */
   public static BlockStateString of(String blockId) {
      return new BlockStateString(namespaced(blockId), new TreeMap<>());
   }

   /** A block with the given properties. */
   public static BlockStateString of(String blockId, Map<String, String> props) {
      return new BlockStateString(namespaced(blockId), new TreeMap<>(props));
   }

   /** {@code stone} -> {@code minecraft:stone}; empty -> air. */
   public static String namespaced(String id) {
      if (id == null || id.isEmpty()) {
         return AIR;
      }

      return id.indexOf(':') >= 0 ? id : "minecraft:" + id;
   }

   /** The namespaced block id, e.g. {@code minecraft:oak_stairs}. */
   public String block() {
      return this.block;
   }

   /** The block id without its namespace, e.g. {@code oak_stairs}. */
   public String path() {
      int i = this.block.indexOf(':');
      return i >= 0 ? this.block.substring(i + 1) : this.block;
   }

   public Map<String, String> props() {
      return this.props;
   }

   public String get(String prop) {
      return this.props.get(prop);
   }

   public boolean has(String prop) {
      return this.props.containsKey(prop);
   }

   public BlockStateString with(String prop, String value) {
      TreeMap<String, String> p = new TreeMap<>(this.props);
      p.put(prop, value);
      return new BlockStateString(this.block, p);
   }

   public BlockStateString without(String prop) {
      if (!this.props.containsKey(prop)) {
         return this;
      }

      TreeMap<String, String> p = new TreeMap<>(this.props);
      p.remove(prop);
      return new BlockStateString(this.block, p);
   }

   /** The same properties on another block (for substitutions). */
   public BlockStateString withBlock(String blockId) {
      return new BlockStateString(namespaced(blockId), new TreeMap<>(this.props));
   }

   /** Air of any kind (air, cave air, void air). */
   public boolean isAir() {
      return isAirId(this.block);
   }

   public static boolean isAirId(String block) {
      return block.equals(AIR) || block.equals("minecraft:cave_air") || block.equals("minecraft:void_air");
   }

   /** A structure void: "leave whatever is there". */
   public boolean isVoid() {
      return this.block.equals(VOID);
   }

   @Override
   public String toString() {
      return this.text;
   }

   @Override
   public boolean equals(Object o) {
      return o instanceof BlockStateString other && other.text.equals(this.text);
   }

   @Override
   public int hashCode() {
      return Objects.hashCode(this.text);
   }
}

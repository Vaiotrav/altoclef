package adris.altoclef.design;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Turns and mirrors block state properties along with their position (see {@link Transform}): facing, axis, sign
 * rotation (0-15), side connections (north/east/south/west), rail shapes, stair shapes, door hinges, chest halves and
 * crafter/jigsaw orientation. Pure Java.
 */
public final class StateTransform {
   private static final String[] SIDES = {"north", "east", "south", "west"};
   private static final Map<String, String> CACHE = new ConcurrentHashMap<>();

   private StateTransform() {
   }

   /** The state text after the transform (cached). */
   public static String apply(String state, Transform t) {
      if (t.isIdentity()) {
         return state;
      }

      String key = t.rotation() + (t.mirrorX() ? "x" : "") + (t.mirrorZ() ? "z" : "") + "|" + state;
      return CACHE.computeIfAbsent(key, k -> apply(BlockStateString.parse(state), t).toString());
   }

   public static BlockStateString apply(BlockStateString s, Transform t) {
      if (t.isIdentity() || s.props().isEmpty()) {
         return s;
      }

      Map<String, String> p = new LinkedHashMap<>(s.props());
      String path = s.path();
      // facing: horizontal names turn; up/down stay.
      if (p.containsKey("facing")) {
         p.put("facing", t.direction(p.get("facing")));
      }

      // axis: x <-> z on a quarter turn.
      if (p.containsKey("axis") && t.rotation() % 2 == 1) {
         String a = p.get("axis");
         p.put("axis", a.equals("x") ? "z" : a.equals("z") ? "x" : a);
      }

      // rotation 0-15 (signs, banners, heads): 0 = south, 4 = west, 8 = north, 12 = east.
      if (p.containsKey("rotation")) {
         try {
            int r = Integer.parseInt(p.get("rotation"));
            if (t.mirrorX()) {
               r = (16 - r) % 16;
            }

            if (t.mirrorZ()) {
               r = (8 - r + 16) % 16;
            }

            r = (r + 4 * t.rotation()) % 16;
            p.put("rotation", Integer.toString(r));
         } catch (NumberFormatException ignored) {
         }
      }

      // Side connections: the value moves with its side.
      boolean hasSides = false;
      for (String side : SIDES) {
         if (p.containsKey(side)) {
            hasSides = true;
            break;
         }
      }

      if (hasSides) {
         Map<String, String> moved = new LinkedHashMap<>();
         for (String side : SIDES) {
            if (s.props().containsKey(side)) {
               moved.put(t.direction(side), s.props().get(side));
            }
         }

         for (String side : SIDES) {
            p.remove(side);
         }

         p.putAll(moved);
      }

      // shape: rails turn their directions; stairs swap left/right when mirrored.
      if (p.containsKey("shape")) {
         String shape = p.get("shape");
         if (path.endsWith("rail")) {
            p.put("shape", railShape(shape, t));
         } else if (t.flipsHandedness() && (shape.endsWith("_left") || shape.endsWith("_right"))) {
            p.put("shape", shape.endsWith("_left") ? shape.substring(0, shape.length() - 5) + "_right" : shape.substring(0, shape.length() - 6) + "_left");
         }
      }

      if (t.flipsHandedness()) {
         // Door hinge and the halves of a double chest swap sides in a mirror image.
         if (p.containsKey("hinge")) {
            p.put("hinge", p.get("hinge").equals("left") ? "right" : "left");
         }

         if (path.endsWith("chest") && p.containsKey("type")) {
            String type = p.get("type");
            p.put("type", type.equals("left") ? "right" : type.equals("right") ? "left" : type);
         }
      }

      // Crafter / jigsaw: "<front>_<top>", e.g. north_up.
      if (p.containsKey("orientation")) {
         String[] parts = p.get("orientation").split("_");
         StringBuilder sb = new StringBuilder();
         for (String part : parts) {
            if (!sb.isEmpty()) {
               sb.append('_');
            }

            sb.append(t.direction(part));
         }

         p.put("orientation", sb.toString());
      }

      return BlockStateString.of(s.block(), p);
   }

   /** north_south, east_west, ascending_east, south_east, ... with each direction turned; corners named north/south first. */
   static String railShape(String shape, Transform t) {
      if (shape.startsWith("ascending_")) {
         return "ascending_" + t.direction(shape.substring("ascending_".length()));
      }

      String[] parts = shape.split("_");
      if (parts.length != 2) {
         return shape;
      }

      String a = t.direction(parts[0]);
      String b = t.direction(parts[1]);
      if (a.equals("north") && b.equals("south") || a.equals("south") && b.equals("north")) {
         return "north_south";
      }

      if (a.equals("east") && b.equals("west") || a.equals("west") && b.equals("east")) {
         return "east_west";
      }

      // Corner: north/south part first.
      boolean aNs = a.equals("north") || a.equals("south");
      return aNs ? a + "_" + b : b + "_" + a;
   }
}

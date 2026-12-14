package altoclef.schemgen.core;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turning a design a quarter turn clockwise, seen from above (north -> east -> south -> west -> north). Used to put
 * every design's front on its north side, which is the side AltoClef turns toward the player when placing a design.
 */
public final class Rotation {
    private Rotation() {
    }

    private static final List<String> DIRS = List.of("north", "east", "south", "west");

    /** A horizontal direction turned clockwise; anything else (up, down, x...) unchanged. */
    public static String turn(String dir) {
        int i = DIRS.indexOf(dir);
        return i < 0 ? dir : DIRS.get((i + 1) % 4);
    }

    /** A block state turned a quarter turn clockwise. */
    public static String cw(String state) {
        BlockStateString p = BlockStateString.parse(state);
        if (p.props().isEmpty()) return state;
        LinkedHashMap<String, String> out = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : p.props().entrySet()) {
            String k = e.getKey(), v = e.getValue();
            switch (k) {
                case "facing" -> out.put(k, turn(v));
                case "axis" -> out.put(k, v.equals("x") ? "z" : v.equals("z") ? "x" : v);
                case "rotation" -> out.put(k, String.valueOf((Integer.parseInt(v) + 4) % 16));
                case "north", "east", "south", "west" -> out.put(turn(k), v);
                case "shape", "orientation" -> out.put(k, turnWords(v));
                default -> out.put(k, v);
            }
        }
        StringBuilder b = new StringBuilder(p.id()).append('[');
        boolean first = true;
        for (Map.Entry<String, String> e : out.entrySet()) {
            if (!first) b.append(',');
            first = false;
            b.append(e.getKey()).append('=').append(e.getValue());
        }
        return b.append(']').toString();
    }

    /**
     * Rail shapes ("north_south", "ascending_east", "north_west"...) and orientations ("north_up"). Stair shapes
     * ("inner_left"...) have no direction words and come back unchanged.
     */
    static String turnWords(String v) {
        String[] parts = v.split("_");
        boolean any = false;
        for (int i = 0; i < parts.length; i++) {
            String t = turn(parts[i]);
            if (!t.equals(parts[i])) {
                parts[i] = t;
                any = true;
            }
        }
        if (!any) return v;
        String s = String.join("_", parts);
        // rail names put north/south first: "east_north" -> "north_east"; a straight rail is "north_south"/"east_west"
        return switch (s) {
            case "east_north" -> "north_east";
            case "west_north" -> "north_west";
            case "east_south" -> "south_east";
            case "west_south" -> "south_west";
            case "south_north" -> "north_south";
            case "west_east" -> "east_west";
            default -> s;
        };
    }

    /** A block position in a grid of z-length l, turned clockwise: the grid's west side becomes its north side. */
    public static int[] cw(int x, int y, int z, int l) {
        return new int[]{l - 1 - z, y, x};
    }
}

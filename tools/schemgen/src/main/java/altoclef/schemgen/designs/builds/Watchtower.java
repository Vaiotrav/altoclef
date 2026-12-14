package altoclef.schemgen.designs.builds;

import altoclef.schemgen.core.BlockRegistry;
import altoclef.schemgen.core.Design;
import altoclef.schemgen.core.Grid;
import altoclef.schemgen.designs.Kit;

import static altoclef.schemgen.designs.Kit.*;

/**
 * Watchtower: a square stone shaft on a sloped plinth, a timber lookout that juts out on stone corbels, and a pyramid
 * roof. A ladder inside goes up to a hatch in the lookout floor. Front = north (z = 0), door in the middle of it.
 */
public final class Watchtower {
    private Watchtower() {
    }

    private static final int TOP = 7;   // last stone layer of the shaft

    public static Design build(BlockRegistry reg) {
        Design d = new Design("watchtower", "Watchtower", "build");
        Grid g = new Grid(reg, 7, 17, 7);
        Kit k = new Kit(g, d.id);

        // plinth: a 5x5 stone base inside a sloped skirt of stairs
        for (int x = 0; x < 7; x++) {
            for (int z = 0; z < 7; z++) {
                if (x == 0 || x == 6 || z == 0 || z == 6) {
                    String f = z == 0 ? "south" : z == 6 ? "north" : x == 0 ? "east" : "west";
                    k.set(x, 0, z, stairs(stairsOf(k.footStone(x, 0, z)), f));
                } else {
                    k.set(x, 0, z, k.footStone(x, 0, z));
                }
            }
        }
        // the shaft: layered stone walls around a 3x3 room
        for (int y = 1; y <= TOP; y++) {
            for (int x = 1; x <= 5; x++) {
                for (int z = 1; z <= 5; z++) {
                    boolean wall = x == 1 || x == 5 || z == 1 || z == 5;
                    if (wall) k.set(x, y, z, Medieval.stone(k, x, y, z, 0, TOP + 1));
                }
            }
        }
        for (int x = 2; x <= 4; x++) for (int z = 2; z <= 4; z++) k.set(x, 0, z, "spruce_planks");
        // door, a step down to it, and a lantern over it
        k.set(3, 0, 0, k.pathStone(3, 0, 0));
        k.door(3, 1, 1, "spruce_door", "south", "left");
        k.set(3, 3, 1, "chiseled_stone_bricks");
        k.set(3, 5, 0, "spruce_fence");                       // a bracket on the wall...
        k.set(3, 4, 0, lantern(true));                         // ...with a lantern under it
        // arrow slits
        k.set(1, 5, 3, "glass_pane");
        k.set(5, 5, 3, "glass_pane");
        k.set(4, 5, 5, "glass_pane");                          // beside the ladder, which needs the wall behind it
        k.set(3, 6, 1, "glass_pane");
        k.set(1, 2, 3, "glass_pane");
        k.set(5, 2, 3, "glass_pane");
        // string course: a band of upside-down stairs around the shaft
        ring(k, 3, true);
        // corbels under the lookout
        ring(k, TOP, true);
        // ladder up the back wall to a hatch in the lookout floor
        for (int y = 1; y <= TOP; y++) k.set(3, y, 4, facing("ladder", "north"));

        // lookout floor, 7x7, with the hatch
        int fy = TOP + 1;
        for (int x = 0; x < 7; x++) for (int z = 0; z < 7; z++) k.set(x, fy, z, "spruce_planks");
        k.set(3, fy, 4, trapdoor("spruce_trapdoor", "north", "top", false));
        // corner posts, a railing between them, and a roof on top
        for (int x : new int[]{0, 6}) {
            for (int z : new int[]{0, 6}) {
                for (int y = fy + 1; y <= fy + 3; y++) k.set(x, y, z, axis("spruce_log", "y"));
            }
        }
        for (int i = 1; i <= 5; i++) {
            k.set(i, fy + 1, 0, "spruce_fence");
            k.set(i, fy + 1, 6, "spruce_fence");
            k.set(0, fy + 1, i, "spruce_fence");
            k.set(6, fy + 1, i, "spruce_fence");
        }
        // beams under the roof's eaves
        for (int i = 1; i <= 5; i++) {
            k.set(i, fy + 3, 0, axis("spruce_log", "x"));
            k.set(i, fy + 3, 6, axis("spruce_log", "x"));
            k.set(0, fy + 3, i, axis("spruce_log", "z"));
            k.set(6, fy + 3, i, axis("spruce_log", "z"));
        }
        pyramid(k, fy + 4, 0, 6, "spruce");
        k.set(3, fy + 7, 3, "spruce_planks");
        k.set(3, fy + 8, 3, "spruce_fence");
        k.set(3, fy + 6, 3, lantern(true));

        // overgrown touches
        Medieval.vines(k, 0, 6, 2, 3);
        Medieval.vines(k, 6, 5, 4, 2);
        Medieval.vines(k, 2, 4, 6, 2);
        Medieval.bush(k, 0, 1, 5, false);
        k.set(6, 1, 1, leaves("oak_leaves"));

        k.finish();
        d.grid = g;
        d.planCutY = 2;
        d.description = "A stone watchtower with a timber lookout on top. A ladder inside climbs to a hatch in the lookout "
                + "floor; from up there you see far over the land.";
        d.tags("tower", "lookout", "defence", "medieval");
        d.difficulty = "easy";
        d.note("Climb the ladder inside and open the hatch above you to get onto the lookout.");
        return d;
    }

    /** A ring of upside-down stairs around the shaft (on the plinth's line, x/z 0 and 6) at height y. */
    private static void ring(Kit k, int y, boolean top) {
        for (int i = 0; i < 7; i++) {
            k.set(i, y, 0, stairs(stairsOf(k.wallStone(i, y, 0, 0.6)), "south", top ? "top" : "bottom"));
            k.set(i, y, 6, stairs(stairsOf(k.wallStone(i, y, 6, 0.6)), "north", top ? "top" : "bottom"));
            if (i > 0 && i < 6) {
                k.set(0, y, i, stairs(stairsOf(k.wallStone(0, y, i, 0.6)), "east", top ? "top" : "bottom"));
                k.set(6, y, i, stairs(stairsOf(k.wallStone(6, y, i, 0.6)), "west", top ? "top" : "bottom"));
            }
        }
    }

    /** A pyramid roof of stairs from (lo, y, lo) to (hi, y, hi), one ring smaller per layer, a plank at the top. */
    static void pyramid(Kit k, int y, int lo, int hi, String wood) {
        while (lo < hi) {
            for (int x = lo; x <= hi; x++) {
                for (int z = lo; z <= hi; z++) {
                    if (x != lo && x != hi && z != lo && z != hi) continue;
                    String f = z == lo ? "south" : z == hi ? "north" : x == lo ? "east" : "west";
                    k.set(x, y, z, stairs(wood + "_stairs", f));
                }
            }
            lo++;
            hi--;
            y++;
        }
        if (lo == hi) k.set(lo, y, lo, wood + "_planks");
    }
}

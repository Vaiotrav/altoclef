package altoclef.schemgen.designs.builds;

import altoclef.schemgen.core.BlockRegistry;
import altoclef.schemgen.core.Design;
import altoclef.schemgen.core.Grid;
import altoclef.schemgen.designs.Kit;

import static altoclef.schemgen.designs.Kit.*;

/**
 * Wooden piers. The player aims at the water right at the shore: AltoClef starts a design on the water's top layer
 * when you aim at water, so y 0 is that layer. Posts stand in it (only full blocks there, so nothing gets waterlogged),
 * the deck is one block up, and a step at the shore end comes down to the beach.
 * <p>
 * Front = north (z = 0): the shore end. The pier runs away from the player, out over the water.
 */
public final class Dock {
    private Dock() {
    }

    /** Deck strip x0..x1 from z0 to z1: log edge beams, plank boards, posts in the water every 3 blocks. */
    static void walk(Kit k, int x0, int x1, int z0, int z1) {
        for (int z = z0; z <= z1; z++) {
            for (int x = x0; x <= x1; x++) {
                boolean edge = x == x0 || x == x1;
                k.set(x, 1, z, edge ? axis("spruce_log", "z") : k.pickSalt(x, 1, z, 31, "spruce_planks", 5, "oak_planks", 1));
                if (edge && (z - z0) % 3 == 0) k.set(x, 0, z, axis("spruce_log", "y"));
            }
        }
        for (int x = x0; x <= x1; x++) if (k.air(x, 0, z1)) k.set(x, 0, z1, axis("spruce_log", "y")); // the end stands on posts
    }

    /** A mooring post on the deck edge: a log stump, with a lantern on top if asked. */
    static void bollard(Kit k, int x, int z, boolean light) {
        k.set(x, 2, z, axis("spruce_log", "y"));
        if (light) k.set(x, 3, z, lantern(false));
    }

    public static Design shortDock(BlockRegistry reg) {
        Design d = new Design("dock-short", "Wooden Pier (short)", "build");
        Grid g = new Grid(reg, 5, 4, 11);
        Kit k = new Kit(g, d.id);

        // shore step: a stone footing with stairs up onto the deck
        for (int x = 0; x <= 4; x++) {
            k.set(x, 0, 0, k.footStone(x, 0, 0));
            k.set(x, 1, 0, x == 0 || x == 4 ? axis("spruce_log", "y") : stairs("spruce_stairs", "south"));
        }
        walk(k, 0, 4, 1, 10);
        // a rail along one side, mooring posts along the other
        for (int z = 1; z <= 10; z++) k.set(4, 2, z, z % 3 == 1 ? axis("spruce_log", "y") : "spruce_fence");
        bollard(k, 0, 4, false);
        bollard(k, 0, 7, false);
        bollard(k, 0, 10, true);
        k.set(4, 3, 10, lantern(false));
        k.set(0, 2, 0, lantern(false));
        k.set(4, 2, 0, lantern(false));
        // at the end: a barrel of tackle and a bench
        k.set(1, 2, 10, st("barrel", "facing", "up"));
        k.set(3, 2, 9, stairs("spruce_stairs", "east"));
        k.set(3, 2, 8, stairs("spruce_stairs", "east"));

        k.finish();
        d.grid = g;
        d.description = "A short wooden pier with a step down to the beach, a rail on one side, mooring posts on the "
                + "other and lanterns at both ends. Good for boats and fishing.";
        d.tags("dock", "pier", "jetty", "harbour", "boats", "fishing", "water", "medieval");
        d.difficulty = "easy";
        start(d);
        return d;
    }

    public static Design longDock(BlockRegistry reg) {
        Design d = new Design("dock-long", "Wooden Pier (long)", "build");
        Grid g = new Grid(reg, 11, 8, 19);
        Kit k = new Kit(g, d.id);

        // shore step
        for (int x = 3; x <= 7; x++) {
            k.set(x, 0, 0, k.footStone(x, 0, 0));
            k.set(x, 1, 0, x == 3 || x == 7 ? axis("spruce_log", "y") : stairs("spruce_stairs", "south"));
        }
        k.set(3, 2, 0, lantern(false));
        k.set(7, 2, 0, lantern(false));
        // the walk out, then a wide head across the end
        walk(k, 3, 7, 1, 11);
        walk(k, 0, 10, 12, 18);
        for (int z = 1; z <= 11; z += 1) {
            if (z % 3 == 1) {
                bollard(k, 3, z, z == 7);
                bollard(k, 7, z, z == 7);
            }
        }
        // the head: posts at the corners with lanterns, a fishing hut, a little crane, barrels and crates
        bollard(k, 0, 12, true);
        bollard(k, 10, 12, true);
        bollard(k, 0, 18, true);
        bollard(k, 10, 18, false);
        bollard(k, 4, 18, false);

        // fishing hut on the left side of the head (walls x 6..9, z 14..17): timber frame, small gable roof
        for (int x = 6; x <= 9; x++) {
            for (int z = 14; z <= 17; z++) {
                boolean corner = (x == 6 || x == 9) && (z == 14 || z == 17);
                boolean wall = x == 6 || x == 9 || z == 14 || z == 17;
                if (!wall) continue;
                for (int y = 2; y <= 4; y++) {
                    boolean window = y == 3 && !corner && (x == 9 && z == 16 || x == 6 && z == 15 || z == 17 && x == 7);
                    k.set(x, y, z, corner ? axis("spruce_log", "y") : window ? "glass_pane" : y == 4 ? axis("spruce_log", x == 6 || x == 9 ? "z" : "x")
                            : "birch_planks");
                }
            }
        }
        k.door(7, 2, 14, "spruce_door", "south", "left");
        k.set(8, 3, 14, "glass_pane");
        Medieval.roofAlongZ(k, 13, 18, 5, 10, 5, "spruce");
        Medieval.gableTimberZ(k, 14, 5, 10, 5, 5);
        Medieval.gableTimberZ(k, 17, 5, 10, 5, 5);
        Medieval.vergeZ(k, 13, 5, 10, 5, "spruce");
        Medieval.vergeZ(k, 18, 5, 10, 5, "spruce");
        k.set(8, 4, 13, lantern(true));
        // inside: a barrel and a bed of hay to sit on
        k.set(8, 2, 16, st("barrel", "facing", "up"));
        k.set(7, 2, 16, axis("hay_block", "y"));

        // a little crane on the right side: a mast, a boom, a chain with a lantern as the hook
        for (int y = 2; y <= 6; y++) k.set(2, y, 16, axis("spruce_log", "y"));
        k.set(2, 7, 16, slab("spruce_slab", "bottom"));
        for (int x = 0; x <= 1; x++) k.set(x, 6, 16, axis("spruce_log", "x"));
        k.set(0, 5, 16, "iron_chain");
        k.set(0, 4, 16, lantern(true));
        // cargo: barrels and a stack of logs
        k.set(1, 2, 13, st("barrel", "facing", "up"));
        k.set(2, 2, 13, st("barrel", "facing", "north"));
        k.set(1, 3, 13, st("barrel", "facing", "up"));
        k.set(4, 2, 13, axis("spruce_log", "x"));
        k.set(4, 2, 12, axis("spruce_log", "x"));
        // a bench at the far edge
        k.set(2, 2, 18, stairs("spruce_stairs", "south"));
        k.set(1, 2, 18, stairs("spruce_stairs", "south"));

        k.finish();
        d.grid = g;
        d.planCutY = 3;
        d.description = "A long wooden pier with a wide head at the end: a fishing hut, a little crane, barrels and "
                + "lanterns on posts. Room to moor several boats.";
        d.tags("dock", "pier", "jetty", "harbour", "boats", "fishing", "water", "medieval");
        d.difficulty = "easy";
        start(d);
        return d;
    }

    private static void start(Design d) {
        d.start("Stand on the shore facing the water and aim at the water right at the edge: the pier starts there and "
                        + "runs out over the water.",
                "Check the outline: the step at the near end should touch the beach. Then build.");
        d.note("The posts stand in the top layer of the water; the deck is one block above it.",
                "On a higher bank, move the pier up a block (@schem nudge up) so the step meets the ground.");
    }
}

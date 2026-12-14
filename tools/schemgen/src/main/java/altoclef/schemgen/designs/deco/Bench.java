package altoclef.schemgen.designs.deco;

import altoclef.schemgen.core.BlockRegistry;
import altoclef.schemgen.core.Design;
import altoclef.schemgen.core.Grid;
import altoclef.schemgen.designs.Kit;

import static altoclef.schemgen.designs.Kit.*;

/**
 * Seats: spruce stairs as the seat (the tall half is the backrest), open trapdoors as armrests. Front = north: whoever
 * sits on a bench faces the way you looked when you placed it, back toward you.
 */
public final class Bench {
    private Bench() {
    }

    /** A two-seat bench with armrests. */
    public static Design plain(BlockRegistry reg) {
        Design d = new Design("bench", "Bench", "decoration");
        d.family = "bench";
        d.sizeLabel = "plain";
        Grid g = new Grid(reg, 4, 1, 1);
        Kit k = new Kit(g, d.id);
        k.set(0, 0, 0, trapdoor("spruce_trapdoor", "west", "bottom", true));
        k.set(1, 0, 0, stairs("spruce_stairs", "south"));
        k.set(2, 0, 0, stairs("spruce_stairs", "south"));
        k.set(3, 0, 0, trapdoor("spruce_trapdoor", "east", "bottom", true));
        k.finish();
        d.grid = g;
        d.description = "A wooden bench for two with armrests. Put it along a path, by a well or under a lamp post.";
        d.tags("seat", "bench", "path", "garden", "village");
        return d;
    }

    /** A bench between two clipped bushes on stone planters. */
    public static Design planters(BlockRegistry reg) {
        Design d = new Design("bench-planters", "Bench with Planters", "decoration");
        d.family = "bench";
        d.sizeLabel = "with planters";
        Grid g = new Grid(reg, 4, 2, 1);
        Kit k = new Kit(g, d.id);
        for (int x : new int[]{0, 3}) {
            k.set(x, 0, 0, x == 0 ? "mossy_stone_bricks" : "stone_bricks");
            k.set(x, 1, 0, leaves("oak_leaves"));
        }
        k.set(1, 0, 0, stairs("spruce_stairs", "south"));
        k.set(2, 0, 0, stairs("spruce_stairs", "south"));
        k.finish();
        d.grid = g;
        d.description = "A wooden bench between two stone planters with clipped bushes. Nice in a garden or on a square.";
        d.tags("seat", "bench", "garden", "square", "village");
        return d;
    }

    /** A table with a bench on each side and a lantern on it. */
    public static Design table(BlockRegistry reg) {
        Design d = new Design("table-benches", "Table and Benches", "decoration");
        Grid g = new Grid(reg, 3, 2, 3);
        Kit k = new Kit(g, d.id);
        for (int x = 0; x < 3; x++) {
            k.set(x, 0, 0, stairs("spruce_stairs", "north"));
            k.set(x, 0, 1, slab("spruce_slab", "top"));
            k.set(x, 0, 2, stairs("spruce_stairs", "south"));
        }
        k.set(1, 1, 1, lantern(false));
        k.finish();
        d.grid = g;
        d.description = "An outdoor table with a bench on each side and a lantern on top: for a tavern yard, a market or "
                + "a picnic spot.";
        d.tags("seat", "bench", "table", "market", "village");
        return d;
    }
}

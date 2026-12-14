package altoclef.schemgen.designs.deco;

import altoclef.schemgen.core.BlockRegistry;
import altoclef.schemgen.core.Design;
import altoclef.schemgen.core.Grid;
import altoclef.schemgen.designs.Kit;

import static altoclef.schemgen.designs.Kit.*;

/**
 * Paths and roads, nine blocks long, made of stone slabs that lie on top of the ground. Slabs mean the player only has
 * to aim at the ground: nothing is dug out, and the step up onto them is half a block, which nobody notices.
 * <p>
 * They run away from the player (z), so a longer path is the same piece placed again where the last one ends.
 */
public final class Path {
    private Path() {
    }

    private static String slabOrAir(String id) {
        return id.equals("air") ? "air" : slab(id + "_slab", "bottom");
    }

    /** A three-wide cobbled path: a firm middle, ragged mossy edges where the grass comes through. */
    public static Design cobbled(BlockRegistry reg) {
        Design d = new Design("path-cobbled", "Cobbled Path", "decoration");
        d.family = "path";
        d.sizeLabel = "3 wide";
        Grid g = new Grid(reg, 3, 1, 9);
        Kit k = new Kit(g, d.id);
        for (int z = 0; z < 9; z++) {
            k.set(1, 0, z, slabOrAir(k.pickSalt(1, 0, z, 81, "cobblestone", 4, "stone_brick", 2, "andesite", 2,
                    "mossy_cobblestone", 1)));
            for (int x : new int[]{0, 2}) {
                k.set(x, 0, z, slabOrAir(k.pickSalt(x, 0, z, 82, "mossy_cobblestone", 3, "cobblestone", 3, "andesite", 1,
                        "air", 2)));
            }
        }
        k.finish();
        d.grid = g;
        d.description = "A cobbled footpath three blocks wide, with mossy, broken edges where the grass comes through.";
        d.tags("path", "road", "garden", "village", "medieval");
        start(d);
        return d;
    }

    /** A five-wide road: light kerbs, a spine of stone bricks, cobbles between. */
    public static Design road(BlockRegistry reg) {
        Design d = new Design("road-stone", "Stone Road", "decoration");
        d.family = "path";
        d.sizeLabel = "5 wide";
        Grid g = new Grid(reg, 5, 1, 9);
        Kit k = new Kit(g, d.id);
        for (int z = 0; z < 9; z++) {
            for (int x = 0; x < 5; x++) {
                String s;
                if (x == 0 || x == 4) s = k.pickSalt(x, 0, z, 83, "polished_andesite", 5, "smooth_stone", 2, "stone_brick", 1);
                else if (x == 2) s = k.pickSalt(x, 0, z, 84, "stone_brick", 5, "mossy_stone_brick", 1, "andesite", 1);
                else s = k.pickSalt(x, 0, z, 85, "cobblestone", 5, "andesite", 2, "mossy_cobblestone", 2, "stone", 1);
                k.set(x, 0, z, slabOrAir(s));
            }
        }
        k.finish();
        d.grid = g;
        d.description = "A stone road five blocks wide: light kerbs on both sides, a line of stone bricks down the middle "
                + "and cobbles between. Wide enough for a horse and a walker side by side.";
        d.tags("road", "path", "street", "village", "medieval");
        start(d);
        return d;
    }

    /** Stepping stones winding through the grass. */
    public static Design stepping(BlockRegistry reg) {
        Design d = new Design("path-stepping", "Stepping Stones", "decoration");
        d.family = "path";
        d.sizeLabel = "stepping stones";
        Grid g = new Grid(reg, 3, 1, 9);
        Kit k = new Kit(g, d.id);
        int[] line = {1, 1, 0, 0, 1, 2, 2, 1, 1};
        for (int z = 0; z < 9; z++) {
            if (z % 3 == 2) continue;                       // a strip of grass every third step
            k.set(line[z], 0, z, slabOrAir(k.pickSalt(line[z], 0, z, 86, "andesite", 3, "stone", 2, "polished_andesite", 2,
                    "mossy_cobblestone", 1)));
        }
        k.set(1, 0, 3, slabOrAir("smooth_stone"));
        k.set(1, 0, 6, slabOrAir("mossy_stone_brick"));
        k.finish();
        d.grid = g;
        d.description = "Flat stones winding across the grass, for a garden or a short way between two houses.";
        d.tags("path", "garden", "village");
        start(d);
        return d;
    }

    private static void start(Design d) {
        d.start("Aim at the ground where the path should begin: it runs away from you, on top of the grass.",
                "For a longer path, place it again where this piece ends.");
    }
}

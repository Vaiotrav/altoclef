package altoclef.schemgen.designs.builds;

import altoclef.schemgen.core.BlockRegistry;
import altoclef.schemgen.core.Design;
import altoclef.schemgen.core.Grid;
import altoclef.schemgen.designs.Kit;

import static altoclef.schemgen.designs.Kit.*;

/**
 * Village wells. Front = north (z = 0). x = east, z = south.
 * <ul>
 * <li>Small: a round-cornered stone ring around one water block, two posts carrying a windlass with a chain, and a
 * little gabled roof.</li>
 * <li>Large: a 3x3 basin in a stone ring with four timber posts, a frame with lanterns and a pyramid roof.</li>
 * </ul>
 */
public final class Well {
    private Well() {
    }

    public static Design small(BlockRegistry reg) {
        Design d = new Design("well-small", "Village Well (small)", "build");
        d.family = "well";
        d.sizeLabel = "small";
        Grid g = new Grid(reg, 5, 7, 5);
        Kit k = new Kit(g, d.id);

        // paving with ragged corners
        for (int x = 0; x < 5; x++) {
            for (int z = 0; z < 5; z++) {
                boolean corner = (x == 0 || x == 4) && (z == 0 || z == 4);
                if (corner && k.rnd(x, 0, z, 3) < 0.7) continue;
                k.set(x, 0, z, k.pathStone(x, 0, z));
            }
        }
        // ring: rough stone, with stone-brick slabs as the rim
        for (int x = 1; x <= 3; x++) {
            for (int z = 1; z <= 3; z++) {
                if (x == 2 && z == 2) continue;
                k.set(x, 0, z, k.footStone(x, 0, z));
                k.set(x, 1, z, k.pickSalt(x, 1, z, 9, "mossy_cobblestone", 3, "cobblestone", 2, "mossy_stone_bricks", 2, "stone_bricks", 1));
                if (x != 2 || z == 2) k.set(x, 2, z, slab(k.rnd(x, 2, z, 4) < 0.4 ? "mossy_stone_brick_slab" : "stone_brick_slab", "bottom"));
            }
        }
        k.set(2, 0, 2, "mossy_cobblestone");
        k.set(2, 1, 2, st("water", "level", "0"));
        // two posts on the east and west sides of the ring, carrying the windlass
        for (int x : new int[]{1, 3}) {
            k.set(x, 2, 2, "spruce_fence");
            k.set(x, 3, 2, "spruce_fence");
            k.set(x, 4, 2, axis("spruce_log", "x"));
            k.set(x, 5, 2, "spruce_planks");
        }
        k.set(2, 4, 2, axis("stripped_spruce_log", "x"));
        k.set(2, 3, 2, st("iron_chain", "axis", "y"));
        // the front and back of the rim stay open between the posts: slabs on the corners only
        k.set(2, 2, 1, slab("stone_brick_slab", "bottom"));
        k.set(2, 2, 3, slab("mossy_stone_brick_slab", "bottom"));

        // gabled roof running east-west
        for (int x = 0; x <= 4; x++) {
            k.set(x, 4, 0, stairs("spruce_stairs", "south"));
            k.set(x, 5, 1, stairs("spruce_stairs", "south"));
            k.set(x, 6, 2, slab("spruce_slab", "bottom"));
            k.set(x, 5, 3, stairs("spruce_stairs", "north"));
            k.set(x, 4, 4, stairs("spruce_stairs", "north"));
        }
        // thick verges: upside-down stairs under the gable ends
        for (int x : new int[]{0, 4}) {
            k.set(x, 4, 1, stairs("spruce_stairs", "north", "top"));
            k.set(x, 4, 3, stairs("spruce_stairs", "south", "top"));
            k.set(x, 5, 2, "spruce_planks");
        }
        k.set(2, 5, 2, axis("spruce_log", "x"));

        // overgrown touches: a vine on a post, a flower by the paving
        k.vineStrand(1, 3, 1, 1);
        k.set(4, 0, 3, "dirt");
        k.set(4, 1, 3, "poppy");
        k.set(0, 0, 1, "dirt");
        k.set(0, 1, 1, "cornflower");

        k.finish();
        d.grid = g;
        d.description = "A small stone well with a windlass and a little spruce roof. One water block inside, so it is also "
                + "a handy place to fill buckets.";
        d.tags("well", "water", "village", "medieval");
        d.difficulty = "easy";
        d.requires("1 water bucket");
        d.start("Build it. AltoClef's builder pours the water from a bucket at the end; by hand, pour one water bucket into the ring.");
        d.note("The water is a real source block: fill your buckets here.");
        return d;
    }

    public static Design large(BlockRegistry reg) {
        Design d = new Design("well-large", "Village Well (large)", "build");
        d.family = "well";
        d.sizeLabel = "large";
        Grid g = new Grid(reg, 9, 10, 9);
        Kit k = new Kit(g, d.id);
        int c = 4;

        // paving: a rough circle of stone, worn at the edge
        for (int x = 0; x < 9; x++) {
            for (int z = 0; z < 9; z++) {
                double r = Math.hypot(x - c, z - c);
                if (r > 4.6 || r > 4.1 && k.rnd(x, 0, z, 3) < 0.55) continue;
                k.set(x, 0, z, k.pathStone(x, 0, z));
            }
        }
        // basin: ring of 5x5 around 3x3 water
        for (int x = 2; x <= 6; x++) {
            for (int z = 2; z <= 6; z++) {
                boolean inner = x >= 3 && x <= 5 && z >= 3 && z <= 5;
                boolean corner = (x == 2 || x == 6) && (z == 2 || z == 6);
                if (inner) {
                    k.set(x, 0, z, k.pickSalt(x, 0, z, 8, "mossy_cobblestone", 2, "gravel", 1, "cobblestone", 1));
                    k.set(x, 1, z, st("water", "level", "0"));
                    continue;
                }
                k.set(x, 0, z, k.footStone(x, 0, z));
                k.set(x, 1, z, k.wallStone(x, 1, z, 0.35));
                if (corner) continue;
                // rim: stairs facing outward make a sloped top you can sit on
                String out = x == 2 ? "east" : x == 6 ? "west" : z == 2 ? "south" : "north";
                k.set(x, 2, z, stairs(k.rnd(x, 2, z, 4) < 0.35 ? "mossy_stone_brick_stairs" : "stone_brick_stairs", out));
            }
        }
        // posts on the four corners of the ring, frame on top
        for (int x : new int[]{2, 6}) {
            for (int z : new int[]{2, 6}) {
                k.set(x, 2, z, "mossy_cobblestone_wall");
                for (int y = 3; y <= 4; y++) k.set(x, y, z, axis("spruce_log", "y"));
            }
        }
        for (int i = 2; i <= 6; i++) {
            if (i != 2 && i != 6) {
                k.set(i, 5, 2, axis("spruce_log", "x"));
                k.set(i, 5, 6, axis("spruce_log", "x"));
                k.set(2, 5, i, axis("spruce_log", "z"));
                k.set(6, 5, i, axis("spruce_log", "z"));
            }
        }
        for (int x : new int[]{2, 6}) for (int z : new int[]{2, 6}) k.set(x, 5, z, axis("spruce_log", "y"));
        // windlass across the middle with a chain into the water
        for (int x = 3; x <= 5; x++) k.set(x, 5, c, axis("stripped_spruce_log", "x"));
        k.set(c, 4, c, st("iron_chain", "axis", "y"));
        k.set(c, 3, c, st("iron_chain", "axis", "y"));
        // lanterns under the frame
        k.set(2, 4, c, lantern(true));
        k.set(6, 4, c, lantern(true));
        k.set(c, 4, 2, lantern(true));
        k.set(c, 4, 6, lantern(true));

        // pyramid roof with an overhang
        for (int ring = 0; ring <= 3; ring++) {
            int lo = 1 + ring, hi = 7 - ring, y = 6 + ring;
            for (int x = lo; x <= hi; x++) {
                for (int z = lo; z <= hi; z++) {
                    if (x != lo && x != hi && z != lo && z != hi) continue;
                    if (lo == hi) {
                        k.set(x, y, z, "spruce_planks");
                        continue;
                    }
                    String f = z == lo ? "south" : z == hi ? "north" : x == lo ? "east" : "west";
                    k.set(x, y, z, stairs("spruce_stairs", f));
                }
            }
        }
        k.set(c, 9, c, slab("spruce_slab", "bottom"));
        // the roof's underside: planks over the frame so it reads solid from below
        for (int x = 3; x <= 5; x++) for (int z = 3; z <= 5; z++) if (!(x == c && z == c)) k.set(x, 7, z, "spruce_planks");
        k.set(c, 8, c, "spruce_planks");

        // overgrown touches
        k.vineStrand(2, 4, 1, 2);
        k.vineStrand(7, 5, 6, 2);
        for (int[] f : new int[][]{{0, 3, 0}, {8, 5, 1}, {1, 7, 2}, {7, 1, 3}}) {
            k.set(f[0], 0, f[1], "dirt");
            k.set(f[0], 1, f[1], switch (f[2]) {
                case 0 -> "poppy";
                case 1 -> "oxeye_daisy";
                case 2 -> "cornflower";
                default -> "dandelion";
            });
        }

        k.finish();
        d.grid = g;
        d.description = "A town well: a wide stone basin with nine water blocks, a timber frame with lanterns and a "
                + "pyramid roof. The rim is made of stairs, so you can sit on it.";
        d.tags("well", "water", "village", "square", "medieval");
        d.difficulty = "easy";
        d.requires("2 water buckets (the basin holds 9 water blocks; with 2 buckets the builder refills as it goes)");
        d.start("Build it. AltoClef's builder pours the water at the end; by hand, pour water into the four corners of "
                + "the basin and the rest fills itself (two buckets do it: refill them from the basin).");
        d.note("Lit at night by the four lanterns under the frame.");
        return d;
    }
}

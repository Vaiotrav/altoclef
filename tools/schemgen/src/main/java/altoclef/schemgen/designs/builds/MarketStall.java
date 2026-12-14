package altoclef.schemgen.designs.builds;

import altoclef.schemgen.core.BlockRegistry;
import altoclef.schemgen.core.Design;
import altoclef.schemgen.core.Grid;
import altoclef.schemgen.designs.Kit;

import static altoclef.schemgen.designs.Kit.*;

/**
 * Market stalls: a timber frame with a counter at the front, crates at the back and a striped wool awning that slopes
 * down toward the customer. Front = north (z = 0).
 * <ul>
 * <li>Single stall (5 x 6 x 5).</li>
 * <li>Market: four different stalls, two on each side of a paved lane, with a lamp post and a few crates in the
 * middle (13 x 6 x 13). The lane runs from the front to the back.</li>
 * </ul>
 */
public final class MarketStall {
    private MarketStall() {
    }

    /** What a stall sells, and its awning colour. */
    private enum Goods {
        GREENGROCER("brown_wool"), MILLER("light_gray_wool"), CLOTH("gray_wool"), SMITH("brown_wool");
        final String stripe;

        Goods(String stripe) {
            this.stripe = stripe;
        }
    }

    public static Design single(BlockRegistry reg) {
        Design d = new Design("market-stall", "Market Stall", "build");
        d.family = "market";
        d.sizeLabel = "single";
        Grid g = stall(reg, Goods.GREENGROCER, d.id, true);
        new Kit(g, d.id).finish();
        d.grid = g;
        d.description = "A greengrocer's stall: a timber frame with a counter of pumpkins and melons, crates at the back "
                + "and a striped canvas awning.";
        d.tags("market", "stall", "village", "medieval");
        d.difficulty = "easy";
        d.note("The awning is white and brown wool, colours sheep have naturally, so no dye is needed.");
        return d;
    }

    public static Design market(BlockRegistry reg) {
        Design d = new Design("market-square", "Market Square (four stalls)", "build");
        d.family = "market";
        d.sizeLabel = "four stalls";
        Grid g = new Grid(reg, 13, 6, 13);
        Kit k = new Kit(g, d.id);
        // the lane and the square: worn paving, ragged at the front and back
        for (int x = 0; x < 13; x++) {
            for (int z = 0; z < 13; z++) {
                boolean lane = x >= 5 && x <= 7;
                boolean edge = z == 0 || z == 12;
                if (edge && !lane && k.rnd(x, 0, z, 2) < 0.6) continue;
                k.set(x, 0, z, lane ? k.pickSalt(x, 0, z, 3, "cobblestone", 4, "andesite", 2, "coarse_dirt", 1, "stone_bricks", 2,
                        "mossy_cobblestone", 1) : k.pathStone(x, 0, z));
            }
        }
        // stalls: two on the west side facing east, two on the east side facing west (their fronts face the lane)
        paste(k, stall(reg, Goods.GREENGROCER, d.id + "-a", false), 1, 0, 1);    // west side, facing east
        paste(k, stall(reg, Goods.MILLER, d.id + "-b", false), 1, 0, 7);
        paste(k, stall(reg, Goods.CLOTH, d.id + "-c", false), 3, 8, 1);          // east side, facing west
        paste(k, stall(reg, Goods.SMITH, d.id + "-d", false), 3, 8, 7);
        // the middle: a lamp post on a stone foot, crates and a hay bale
        k.set(6, 1, 6, "mossy_stone_brick_wall");
        for (int y = 2; y <= 4; y++) k.set(6, y, 6, "spruce_fence");
        k.set(6, 5, 6, axis("spruce_log", "y"));
        k.set(5, 5, 6, "spruce_fence");
        k.set(7, 5, 6, "spruce_fence");
        k.set(5, 4, 6, lantern(true));
        k.set(7, 4, 6, lantern(true));
        k.set(5, 1, 11, st("barrel", "facing", "up"));
        k.set(7, 1, 1, axis("hay_block", "y"));
        k.set(5, 1, 1, st("barrel", "facing", "north"));
        // overgrown corners
        for (int[] f : new int[][]{{0, 0, 0}, {12, 12, 1}, {12, 0, 2}, {0, 12, 3}}) {
            k.set(f[0], 0, f[1], "dirt");
            k.set(f[0], 1, f[1], leaves("oak_leaves"));
        }
        k.finish();
        d.grid = g;
        d.description = "A small market: four stalls (greengrocer, miller, cloth merchant and smith) on both sides of a "
                + "paved lane, with a lamp post in the middle.";
        d.tags("market", "stall", "village", "square", "medieval");
        d.difficulty = "medium";
        d.note("The awnings are wool in colours sheep have naturally (white, brown, grey and light grey), so no dye is "
                + "needed.");
        return d;
    }

    /**
     * One stall in its own 5 x 6 x 5 grid, front at z = 0. The awning hangs over the front row; the counter stands at
     * z = 1 between the front posts, the crates at the back (z = 4).
     */
    private static Grid stall(BlockRegistry reg, Goods goods, String seed, boolean ground) {
        Grid g = new Grid(reg, 5, 6, 5);
        Kit k = new Kit(g, seed);
        if (ground) {
            for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) {
                if ((x == 0 || x == 4) && z == 0 && k.rnd(x, 0, z, 1) < 0.7) continue;
                k.set(x, 0, z, k.pathStone(x, 0, z));
            }
        }
        // posts: front ones 3 high, back ones 4 high so the awning slopes forward
        for (int x : new int[]{0, 4}) {
            for (int y = 1; y <= 3; y++) k.set(x, y, 1, axis("spruce_log", "y"));
            for (int y = 1; y <= 4; y++) k.set(x, y, 4, axis("spruce_log", "y"));
            k.set(x, 1, 2, "spruce_fence");                        // side rails
            k.set(x, 1, 3, "spruce_fence");
        }
        // awning: wool stripes running front to back, stepping up toward the back
        int[] rowY = {3, 4, 4, 5, 5};
        for (int x = 0; x < 5; x++) {
            String wool = x % 2 == 0 ? goods.stripe : "white_wool";
            for (int z = 0; z < 5; z++) k.set(x, rowY[z], z, wool);
        }
        // counter between the front posts, goods on it
        k.set(1, 1, 1, st("barrel", "facing", "north"));
        k.set(2, 1, 1, axis("stripped_spruce_log", "x"));
        k.set(3, 1, 1, st("barrel", "facing", "north"));
        // back wall of crates
        for (int x = 1; x <= 3; x++) k.set(x, 1, 4, st("barrel", "facing", x == 2 ? "up" : "north"));
        switch (goods) {
            case GREENGROCER -> {
                k.set(1, 2, 1, "pumpkin");
                k.set(2, 2, 1, "melon");
                k.set(3, 2, 1, "pumpkin");
                k.set(1, 2, 4, axis("hay_block", "y"));
                k.set(3, 2, 4, "melon");
            }
            case MILLER -> {
                k.set(1, 2, 1, axis("hay_block", "y"));
                k.set(2, 2, 1, st("composter", "level", "0"));
                k.set(3, 2, 1, axis("hay_block", "y"));
                k.set(1, 2, 4, axis("hay_block", "x"));
                k.set(2, 2, 4, axis("hay_block", "x"));
                k.set(3, 2, 4, axis("hay_block", "x"));
            }
            case CLOTH -> {
                k.set(1, 2, 1, "white_wool");
                k.set(2, 2, 1, "brown_wool");
                k.set(3, 2, 1, "light_gray_wool");
                k.set(1, 2, 4, "bookshelf");
                k.set(3, 2, 4, "black_wool");
            }
            case SMITH -> {
                k.set(1, 2, 1, st("anvil", "facing", "east"));
                k.set(2, 2, 1, lantern(false));
                k.set(3, 2, 1, st("grindstone", "face", "floor", "facing", "north"));
                k.set(1, 2, 4, st("blast_furnace", "facing", "north"));
                k.set(2, 2, 4, "smithing_table");
            }
        }
        return g;
    }

    /** Copies a stall grid (front at its z = 0) into k, turned so that its front faces east or west, at (ox, 0, oz). */
    private static void paste(Kit k, Grid stall, int turns, int ox, int oz) {
        Grid s = stall;
        for (int i = 0; i < turns; i++) s = s.rotatedCW();
        for (int y = 0; y < s.h; y++)
            for (int z = 0; z < s.l; z++)
                for (int x = 0; x < s.w; x++)
                    if (!s.isAir(x, y, z)) k.set(ox + x, y, oz + z, s.get(x, y, z));
    }
}

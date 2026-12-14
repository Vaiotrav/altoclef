package altoclef.schemgen.designs.builds;

import altoclef.schemgen.core.BlockRegistry;
import altoclef.schemgen.core.Design;
import altoclef.schemgen.core.Grid;
import altoclef.schemgen.designs.Kit;

import static altoclef.schemgen.designs.Kit.*;

/**
 * Stone arch bridges: one round arch between two abutments, stepped ramps at both ends, a cobbled deck between low
 * parapet walls, a projecting cornice along the arch, buttresses at the springing and lanterns at the ends and the top.
 * <p>
 * Front = north (z = 0): the near end. The bridge runs away from the player, across the water. Deck walk x 2..4,
 * parapets at x 1 and 5, cornice and buttresses in the outer columns x 0 and 6.
 */
public final class Bridge {
    private Bridge() {
    }

    public static Design shortBridge(BlockRegistry reg) {
        Design d = bridge(reg, "bridge-short", "Stone Arch Bridge (short)", 5, 3);
        d.description = "A small stone bridge with one round arch over a stream up to 5 blocks wide, low walls along the "
                + "sides and lanterns at both ends.";
        d.difficulty = "easy";
        return d;
    }

    public static Design longBridge(BlockRegistry reg) {
        Design d = bridge(reg, "bridge-long", "Stone Arch Bridge (long)", 11, 5);
        d.description = "A long stone bridge with one wide arch over a river up to 11 blocks wide, buttresses, a "
                + "cornice under the walls and lanterns at the ends and at the top.";
        d.difficulty = "medium";
        return d;
    }

    /**
     * @param span  width of the arch opening (odd)
     * @param deckY height of the deck: the ramps climb one block per step to it
     */
    private static Design bridge(BlockRegistry reg, String id, String name, int span, int deckY) {
        int s0 = deckY + 1;                 // first span column, after the ramp's deckY + 1 steps (y 0 .. deckY)
        int s1 = s0 + span - 1;             // last span column
        int len = s1 + 2 + deckY;           // and the ramp down again
        Design d = new Design(id, name, "build");
        Grid g = new Grid(reg, 7, deckY + 3, len);
        Kit k = new Kit(g, d.id);
        int mid = (s0 + s1) / 2;

        // opening height under the arch, in half blocks, for each span column (a flattened circle)
        int[] half = new int[len];
        double rise = deckY - 0.5;          // the crown's underside: a top slab just under the deck
        for (int z = s0; z <= s1; z++) {
            double u = (z - mid) / (span / 2.0);
            half[z] = (int) Math.round(2 * rise * Math.sqrt(Math.max(0, 1 - u * u)));
            half[z] = Math.max(2, Math.min(half[z], 2 * deckY - 1));
        }

        for (int z = 0; z < len; z++) {
            boolean span_ = z >= s0 && z <= s1;
            int ramp = z <= deckY ? z : z >= len - 1 - deckY ? len - 1 - z : -1;  // ramp step height, or -1 over the arch
            int top = ramp >= 0 ? ramp : deckY;                                   // walking surface block height
            for (int x = 1; x <= 5; x++) {
                boolean side = x == 1 || x == 5;
                int open = span_ ? half[z] / 2 : 0;                               // full open cells from y 0
                boolean halfCell = span_ && half[z] % 2 == 1;
                for (int y = open; y <= top; y++) {
                    String b;
                    if (y == open && halfCell) {
                        // the curve of the arch: an upside-down stair stepping toward the nearer abutment, a slab at the crown
                        b = z == mid ? slab("stone_brick_slab", "top") : stairs("stone_brick_stairs", z < mid ? "north" : "south", "top");
                    } else if (y == top && !side) {
                        // the walk: stairs on the ramps, cobbles on the flat
                        b = ramp >= 0 ? stairs(stairsOf(k.pickSalt(x, y, z, 21, "cobblestone", 3, "stone_bricks", 2,
                                "mossy_cobblestone", 1)), z <= deckY ? "south" : "north") : k.pathStone(x, y, z);
                    } else if (y == top && side) {
                        b = k.pickSalt(x, y, z, 22, "polished_andesite", 3, "stone_bricks", 2, "smooth_stone", 1);  // light band
                    } else if (span_ && y <= open + 1) {
                        b = k.pickSalt(x, y, z, 23, "stone_bricks", 4, "polished_andesite", 2, "cracked_stone_bricks", 1);  // dressed arch ring
                    } else {
                        // rough rubble walls around the dressed arch, mossier low down
                        b = y == 0 ? k.footStone(x, y, z) : k.wallStone(x, y, z, 0.05 + 0.3 * y / deckY);
                    }
                    k.set(x, y, z, b);
                }
                // parapet walls
                if (side) {
                    k.set(x, top + 1, z, k.pickSalt(x, top + 1, z, 24, "stone_brick_wall", 4, "mossy_stone_brick_wall", 2, "mossy_cobblestone_wall", 1));
                }
            }
        }

        // cornice along the arch and buttresses at the springing, in the outer columns
        for (int z = s0 - 1; z <= s1 + 1; z++) {
            k.set(0, deckY, z, stairs("stone_brick_stairs", "east", "top"));
            k.set(6, deckY, z, stairs("stone_brick_stairs", "west", "top"));
        }
        for (int zb : new int[]{s0 - 1, s1 + 1}) {
            Medieval.buttress(k, 0, zb, 0, deckY - 2, "east");
            Medieval.buttress(k, 6, zb, 0, deckY - 2, "west");
        }
        if (span >= 9) {                                   // the long bridge: buttresses at the ramp feet too
            for (int zb : new int[]{deckY / 2, len - 1 - deckY / 2}) {
                Medieval.buttress(k, 0, zb, 0, deckY / 2 - 1, "east");
                Medieval.buttress(k, 6, zb, 0, deckY / 2 - 1, "west");
            }
        }

        // lanterns on the parapets: at both ends and over the crown
        for (int x : new int[]{1, 5}) {
            k.set(x, 2, 0, lantern(false));
            k.set(x, 2, len - 1, lantern(false));
            k.set(x, deckY + 2, mid, lantern(false));
        }

        // a little green: vines down the arch faces under the cornice and on the abutments, bushes on the banks
        for (int z : new int[]{s0 + 1, s1 - 1, mid + 2}) {
            if (z > s0 && z < s1) {
                Medieval.vines(k, 0, deckY - 1, z, 1 + (z % 2));
                Medieval.vines(k, 6, deckY - 1, z + 1, 2);
            }
        }
        Medieval.vines(k, 2, Math.max(0, half[s0] / 2 - 1), s0, 1);
        Medieval.bush(k, 0, 0, 0, false);
        Medieval.bush(k, 6, 0, len - 1, true);
        k.set(6, 0, 0, "dirt");
        k.set(6, 1, 0, "oxeye_daisy");
        k.set(0, 0, len - 1, "dirt");
        k.set(0, 1, len - 1, "poppy");

        k.finish();
        d.grid = g;
        d.tags("bridge", "river", "arch", "stone", "medieval");
        d.start("Stand on one bank facing across the water and aim at the ground at the water's edge: the bridge starts "
                        + "there and runs across.",
                "Check the outline: both ends should rest on land, and the arch (" + span + " blocks wide) over the water. "
                        + "Then build.");
        d.note("If the far bank is higher or lower, move the bridge up or down a block (@schem nudge up or down) before "
                + "you confirm it.");
        return d;
    }
}

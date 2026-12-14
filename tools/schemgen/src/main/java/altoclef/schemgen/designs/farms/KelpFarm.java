package altoclef.schemgen.designs.farms;

import altoclef.schemgen.core.BlockRegistry;
import altoclef.schemgen.core.Design;
import altoclef.schemgen.core.Grid;
import altoclef.schemgen.core.TestSpec;
import altoclef.schemgen.designs.Kit;

import static altoclef.schemgen.designs.Kit.*;

/**
 * Kelp farm: two rows of 7 kelp plants facing each other across a shaft of glass panes, with a water stream at the
 * bottom of the shaft.
 * <p>
 * Each plant's bottom block is watched by an observer from behind. That block changes when the plant grows a second
 * block (and again when that block is cut), so the observer pulses then. The pulses run along a redstone line behind
 * the row, up a little stair at the west end through a repeater, and back along a second line on blocks on top of the
 * pistons, which fires all 7 pistons of the row. The piston in front of a grown plant cuts its second block and
 * pushes the kelp into the shaft; it falls through the panes into the stream, which carries it to two hoppers and a
 * chest.
 * <p>
 * Why it is built this way (all checked in the 26.4 code):
 * <ul>
 * <li>Kelp is a water source block, and so is any water that touches it from the side; a stream next to kelp would be
 * fed flat by it and stop flowing. Water that flows over other water does not spread either. So the stream runs on
 * a stone floor one block lower than the kelp, and the panes keep the plants' water out of the shaft: flowing water
 * cannot get into a pane.</li>
 * <li>The space each plant grows into must hold water again after every cut, even when all 7 pistons of a row fire at
 * once and no water source is left beside it. A row of water sources on top (the "header") pours down into it.</li>
 * </ul>
 * Layout: x = east, z = south. North row: redstone line 1 at z 0, observers and pistons at z 1 (pushing south), kelp at
 * z 2, panes at z 3. South row mirrored: panes at z 4, kelp at z 5, observers and pistons at z 6, line at z 7. The
 * stream runs along z 3..4 at y 1, kelp grows from y 2 into y 3, headers at y 4.
 */
public final class KelpFarm {
    private KelpFarm() {
    }

    private static final int X0 = 3, X1 = 9; // plant columns

    public static Design build(BlockRegistry reg) {
        Design d = new Design("kelp-farm", "Kelp Farm", "farm");
        Grid g = new Grid(reg, 11, 6, 8);
        Kit k = new Kit(g, d.id);

        for (int x = X0; x <= X1; x++) {
            row(k, x, false);
            row(k, x, true);
            for (int z = 3; z <= 4; z++) {
                k.set(x, 0, z, x == X1 ? st("hopper", "facing", z == 3 ? "east" : "north") : k.footStone(x, 0, z));
                for (int y = 2; y <= 4; y++) k.set(x, y, z, "glass_pane");   // the shaft; flowing water can't get in
            }
        }
        // stream: two sources at the west end flow east 7 blocks, over the hoppers at the end
        k.set(X0 - 1, 1, 3, st("water", "level", "0"));
        k.set(X0 - 1, 1, 4, st("water", "level", "0"));

        // west end: solid block around the stream's sources, and the two redstone stairs
        for (int x = 0; x <= 2; x++) {
            for (int z = 2; z <= 5; z++) {
                for (int y = 0; y <= 4; y++) {
                    if (x == 2 && y == 1 && (z == 3 || z == 4)) continue;           // the stream's sources
                    k.set(x, y, z, y == 0 ? k.footStone(x, y, z) : k.wallStone(x, y, z, y / 6.0));
                }
                k.set(x, 5, z, slab("stone_brick_slab", "bottom"));
            }
        }
        bridge(k, false);
        bridge(k, true);

        // east end: closes the plants' water, the stream and the shaft; chest beside the hoppers
        int xe = X1 + 1;
        for (int z = 0; z <= 7; z++) {
            k.set(xe, 0, z, k.footStone(xe, 0, z));
            if (z == 3) continue;
            boolean shaft = z == 4;
            for (int y = 1; y <= 4; y++) {
                if (shaft && y >= 1) k.set(xe, y, z, y == 1 ? "stone_bricks" : "glass");
                else if (z == 2 || z == 5) k.set(xe, y, z, k.wallStone(xe, y, z, y / 6.0));
            }
        }
        k.set(xe, 0, 3, st("chest", "facing", "east"));
        k.set(xe, 1, 3, "glass");                                              // the chest still opens under glass
        for (int y = 2; y <= 4; y++) k.set(xe, y, 3, "glass");
        for (int z = 2; z <= 5; z++) k.set(xe, 5, z, slab("stone_brick_slab", "bottom"));

        k.finish();
        d.grid = g;
        d.front = "east";                 // the chest end

        d.description = "Fourteen kelp plants cut by pistons the moment they grow; the kelp drops into a stream that "
                + "carries it to a chest. Dry it in a furnace for food, or press it into dried kelp blocks for fuel.";
        d.tags("kelp", "fuel", "food", "observer", "afk");
        d.startSummary = "the builder pours the water itself; plant a kelp at the bottom of each of the 14 water columns "
                + "(stand in the water on top) if it couldn't.";
        d.difficulty = "medium";
        d.requires("14 kelp (pick it from any ocean)", "14 observers (needs Nether quartz)", "14 pistons",
                "2 water buckets (the water goes in 16 places; make a 2x2 pool nearby to refill from)",
                "Stay within about 100 blocks while it runs");
        d.start("Build it. AltoClef's builder pours the water from buckets as it goes: two sources at the back end of the "
                        + "stream (bottom layer) and a row of 7 on top of each row of plants.",
                "The builder can't plant kelp before that water is in, so it may leave the kelp out. Then stand in the water "
                        + "on top of a row of plants and plant one kelp at the bottom of each of the 7 water columns below you; "
                        + "same for the other row.",
                "Empty the chest at the front now and then.");
        d.note("Kelp grows slowly whatever you do: each plant gives about 7 kelp an hour.",
                "Cook kelp in a furnace or smoker to get dried kelp; 9 dried kelp make a dried kelp block, which smelts 20 items.");
        d.estimatedOutputPerHour.put("minecraft:kelp", 103);
        d.estimateNote = "14 plants x 7.4 per hour (14% chance per random tick, random tick speed 3)";

        TestSpec t = new TestSpec();
        t.collect(xe, 0, 3);
        t.ticks = 72000;
        t.traceEvery = 6000;
        t.expect("kelp", 50);
        t.countItems.add("minecraft:kelp");
        t.method = "Planted as built (one kelp per spot, water poured first); one hour of play counted.";
        d.test = t;
        return d;
    }

    /** One plant column; south=true builds the south row (kelp at z 5, observer and piston at z 6, line at z 7). */
    private static void row(Kit k, int x, boolean south) {
        int zK = south ? 5 : 2, zP = south ? 6 : 1, zL = south ? 7 : 0;
        String toward = south ? "north" : "south";
        for (int z : new int[]{zK, zP, zL}) k.set(x, 0, z, k.footStone(x, 0, z));
        k.set(x, 1, zL, k.wallStone(x, 1, zL, 0.15));
        k.set(x, 1, zP, k.wallStone(x, 1, zP, 0.15));
        k.set(x, 1, zK, k.wallStone(x, 1, zK, 0.15));                     // the kelp stands on this
        k.set(x, 2, zL, k.wallStone(x, 2, zL, 0.3));                      // powered by the observer, feeds line 1
        k.set(x, 2, zP, st("observer", "facing", toward));                // watches the kelp's bottom block
        k.set(x, 2, zK, st("kelp", "age", "0"));
        k.set(x, 3, zL, "redstone_wire");                                   // line 1
        k.set(x, 3, zP, st("piston", "facing", toward));                  // cuts the block the kelp grows into (y 3)
        k.set(x, 4, zP, "smooth_stone");                                    // powered by line 2 on top of it
        k.set(x, 4, zK, st("water", "level", "0"));                        // header: pours down into y 3 after a cut
        k.set(x, 5, zP, "redstone_wire");                                   // line 2 (the header stays open: stand
                                                                            // in it to plant kelp below by hand)
    }

    /** West end: line 1 climbs two steps, turns, and feeds line 2 through a repeater (refreshes the signal). */
    private static void bridge(Kit k, boolean south) {
        int zL = south ? 7 : 0, zP = south ? 6 : 1;
        for (int y = 0; y <= 2; y++) k.set(2, y, zL, y == 0 ? k.footStone(2, y, zL) : k.wallStone(2, y, zL, y / 6.0));
        k.set(2, 3, zL, "redstone_wire");
        for (int y = 0; y <= 3; y++) k.set(1, y, zL, y == 0 ? k.footStone(1, y, zL) : k.wallStone(1, y, zL, y / 6.0));
        k.set(1, 4, zL, "redstone_wire");
        for (int y = 0; y <= 4; y++) k.set(0, y, zL, y == 0 ? k.footStone(0, y, zL) : k.wallStone(0, y, zL, y / 6.0));
        k.set(0, 5, zL, "redstone_wire");
        for (int x = 0; x <= 2; x++) for (int y = 0; y <= 4; y++) k.set(x, y, zP, y == 0 ? k.footStone(x, y, zP) : k.wallStone(x, y, zP, y / 6.0));
        k.set(0, 5, zP, "redstone_wire");
        k.set(1, 5, zP, "redstone_wire");
        k.set(2, 5, zP, st("repeater", "facing", "west"));                // input from the west, output east into line 2
    }
}

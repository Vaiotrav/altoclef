package altoclef.schemgen.designs.farms;

import altoclef.schemgen.core.BlockRegistry;
import altoclef.schemgen.core.Design;
import altoclef.schemgen.core.Grid;
import altoclef.schemgen.core.TestSpec;
import altoclef.schemgen.designs.Kit;

import static altoclef.schemgen.designs.Kit.*;

/**
 * Sugar cane farm: two rows of 8 cane plants either side of a water channel.
 * <p>
 * Each plant's bottom block is watched by an observer from behind. That block's growth counter changes
 * every few minutes and it resets when the plant grows its second block, so the observer pulses then.
 * The pulses run along a redstone line behind the row, up a little stair at the west end through a
 * repeater, and back along a second line that sits on blocks on top of the pistons. Every pulse fires all
 * 8 pistons of the row: a piston whose plant has a second block breaks it and pushes the cane into the
 * channel; the others just punch air. A slab over each plant stops it at 2 blocks. Watching the bottom
 * block (not the block the piston moves into) means a piston never sets its own observer off again.
 * <p>
 * The water flows east to two hoppers and a chest. Layout: x = east, z = south, rows at z 0..2 and 5..7, and a
 * 2-wide channel between them so a drop pushed out by one row can never land on the other row's dirt.
 */
public final class SugarCaneFarm {
    private SugarCaneFarm() {
    }

    private static final int X0 = 3, X1 = 10; // plant columns

    public static Design build(BlockRegistry reg) {
        Design d = new Design("sugar-cane-farm", "Sugar Cane Farm", "farm");
        Grid g = new Grid(reg, 12, 6, 8);
        Kit k = new Kit(g, d.id);

        for (int x = X0; x <= X1; x++) {
            row(k, x, false);
            row(k, x, true);
            k.set(x, 0, 3, "stone_bricks");                       // channel floor, 2 wide so a drop can never
            k.set(x, 0, 4, "stone_bricks");                       // land on the other row's dirt
        }
        k.set(X1, 0, 3, st("hopper", "facing", "east"));
        k.set(X1, 0, 4, st("hopper", "facing", "north"));
        k.set(X0, 1, 3, st("water", "level", "0"));                // flows east 7 blocks to the hoppers
        k.set(X0, 1, 4, st("water", "level", "0"));
        k.set(X1 + 1, 0, 3, st("chest", "facing", "east"));
        k.set(X1 + 1, 0, 4, "stone_bricks");
        k.set(X1 + 1, 1, 3, "glass");                              // stops the water, chest still opens
        k.set(X1 + 1, 1, 4, "glass");
        // west end: solid block with the two redstone stairs
        for (int x = 0; x <= 2; x++) {
            for (int z = 2; z <= 5; z++) {
                k.set(x, 0, z, "cobblestone");
                k.set(x, 1, z, "cobblestone");
                k.set(x, 2, z, slab("cobblestone_slab", "bottom"));
            }
        }
        bridge(k, false);
        bridge(k, true);

        k.finish();
        d.grid = g;
        d.description = "Two rows of sugar cane harvested by pistons the moment a plant grows its second block. "
                + "The cane floats down a water channel into a chest.";
        d.tags("sugar cane", "paper", "observer", "afk");
        d.startSummary = "pour water into the two west corners of the channel and plant cane on the 16 dirt blocks.";
        d.difficulty = "medium";
        d.requires("16 observers (needs Nether quartz)", "16 pistons", "2 water buckets", "Stay within about 100 blocks while it runs");
        d.start("Build it; pour water into both west corners of the middle channel if your builder skipped liquids.",
                "Plant sugar cane on the 16 dirt blocks beside the channel (the builder may already have done it).",
                "Empty the chest at the east end now and then.");
        d.note("Sugar cane grows slowly whatever you do: each plant gives about 3 cane an hour.");
        d.estimatedOutputPerHour.put("minecraft:sugar_cane", 53);
        d.estimateNote = "16 plants x 3.3 per hour (random tick speed 3)";

        TestSpec t = new TestSpec();
        t.collect(X1 + 1, 0, 3);
        t.warmupTicks = 24000; // freshly planted cane needs ~18 minutes for its first harvest; count the steady rate
        t.ticks = 72000;
        t.expect("sugar_cane", 30);
        t.countItems.add("minecraft:sugar_cane");
        t.method = "Planted as built (one cane block per spot); one in-game day to get going, then one hour of play counted.";
        d.test = t;
        return d;
    }

    /** One plant column; south=true builds the south row (z 5..7, pushing north). */
    private static void row(Kit k, int x, boolean south) {
        int zS = south ? 7 : 0, zO = south ? 6 : 1, zC = south ? 5 : 2;
        String toward = south ? "north" : "south";
        k.set(x, 0, zS, "cobblestone");
        k.set(x, 0, zO, "cobblestone");
        k.set(x, 0, zC, "cobblestone");
        k.set(x, 1, zS, "cobblestone");
        k.set(x, 1, zO, "cobblestone");
        k.set(x, 1, zC, "dirt");
        k.set(x, 2, zS, "stone_bricks");                              // powered by the observer, feeds line 1
        k.set(x, 2, zO, st("observer", "facing", toward));            // watches the cane's bottom block
        k.set(x, 2, zC, "sugar_cane");
        k.set(x, 3, zS, "redstone_wire");                             // line 1
        k.set(x, 3, zO, st("piston", "facing", toward));
        k.set(x, 4, zO, "smooth_stone");                              // powered by line 2 on top of it
        k.set(x, 4, zC, slab("smooth_stone_slab", "bottom"));         // keeps the cane at 2 blocks
        k.set(x, 5, zO, "redstone_wire");                             // line 2
    }

    /** West end: line 1 climbs two steps, turns, and feeds line 2 through a repeater (refreshes the signal). */
    private static void bridge(Kit k, boolean south) {
        int z0 = south ? 7 : 0, z1 = south ? 6 : 1;
        for (int y = 0; y <= 2; y++) k.set(2, y, z0, "stone_bricks");
        k.set(2, 3, z0, "redstone_wire");
        for (int y = 0; y <= 3; y++) k.set(1, y, z0, "stone_bricks");
        k.set(1, 4, z0, "redstone_wire");
        for (int y = 0; y <= 4; y++) k.set(0, y, z0, "stone_bricks");
        k.set(0, 5, z0, "redstone_wire");
        for (int x = 0; x <= 2; x++) for (int y = 0; y <= 4; y++) k.set(x, y, z1, "stone_bricks");
        k.set(0, 5, z1, "redstone_wire");
        k.set(1, 5, z1, "redstone_wire");
        k.set(2, 5, z1, st("repeater", "facing", "west"));            // input from the west, output east into line 2
    }
}

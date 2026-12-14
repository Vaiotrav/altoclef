package altoclef.schemgen.designs.farms;

import altoclef.schemgen.core.BlockRegistry;
import altoclef.schemgen.core.Design;
import altoclef.schemgen.core.Grid;
import altoclef.schemgen.core.TestSpec;
import altoclef.schemgen.designs.Kit;

import static altoclef.schemgen.designs.Kit.*;

/**
 * Pumpkin or melon farm: two rows of 7 stems either side of a water channel.
 * <p>
 * Stems sit on wet farmland at even x; the fruit grows on the dirt spots at odd x between them. An
 * observer above each stem looks down at it: the stem changes when a fruit grows next to it, the
 * observer pulses, and the redstone line behind the row fires the 8 pistons that face the fruit
 * spots. The piston that hits a fruit breaks it and shoves the drop into the channel; the others
 * punch air. The water carries everything to a hopper in the middle, which feeds a chest at the front.
 * <p>
 * Layout: x = east, z = south. Row A: soil z=1, pistons z=0. Channel z=2. Row B: soil z=3,
 * pistons z=4. Chest at z=5.
 */
public final class StemFarm {
    private StemFarm() {
    }

    private static final int X0 = 1, X1 = 15; // fruit spots and stems
    private static final int[] TORCHES = {1, 5, 11, 15};

    public static Design pumpkin(BlockRegistry reg) {
        Design d = build(reg, "pumpkin-farm", "Pumpkin Farm", "pumpkin_stem");
        d.description = "Fourteen pumpkin stems; a piston knocks each pumpkin into a water channel the moment it grows, "
                + "and the channel carries it to a chest.";
        d.tags("pumpkin", "observer", "afk", "food");
        d.startSummary = "pour water into both ends of the channel and plant pumpkin seeds on the 14 farmland blocks.";
        d.requires("14 observers (needs Nether quartz)", "16 pistons", "2 water buckets", "14 pumpkin seeds",
                "Stay within about 100 blocks while it runs");
        d.estimatedOutputPerHour.put("minecraft:pumpkin", 52);
        d.estimateNote = "14 stems x 3.8 pumpkins per hour once grown (random tick speed 3)";
        TestSpec t = d.test;
        t.countItems.add("minecraft:pumpkin");
        t.expect("pumpkin", 25);
        return d;
    }

    public static Design melon(BlockRegistry reg) {
        Design d = build(reg, "melon-farm", "Melon Farm", "melon_stem");
        d.description = "Fourteen melon stems; a piston breaks each melon into slices the moment it grows, "
                + "and a water channel carries the slices to a chest.";
        d.tags("melon", "observer", "afk", "food");
        d.startSummary = "pour water into both ends of the channel and plant melon seeds on the 14 farmland blocks.";
        d.requires("14 observers (needs Nether quartz)", "16 pistons", "2 water buckets", "14 melon seeds",
                "Stay within about 100 blocks while it runs");
        d.estimatedOutputPerHour.put("minecraft:melon_slice", 260);
        d.estimateNote = "14 stems x 3.8 melons per hour x 5 slices (random tick speed 3)";
        TestSpec t = d.test;
        t.countItems.add("minecraft:melon_slice");
        t.expect("melon_slice", 120);
        return d;
    }

    private static Design build(BlockRegistry reg, String id, String name, String stem) {
        Design d = new Design(id, name, "farm");
        d.family = "stem-farm";
        Grid g = new Grid(reg, 17, 5, 6);
        Kit k = new Kit(g, "stem-farm");

        // base and the low frame around the soil and the channel
        for (int x = 0; x <= 16; x++) {
            for (int z = 0; z <= 4; z++) {
                k.set(x, 0, z, k.footStone(x, 0, z));
                if (x == 0 || x == 16 || z == 0 || z == 4) k.set(x, 1, z, k.footStone(x, 1, z));
            }
        }
        // end caps: a short wall closing each row end, slab on top
        for (int x : new int[]{0, 16}) {
            for (int z = 0; z <= 4; z++) {
                k.set(x, 2, z, k.wallStone(x, 2, z, 0.3));
                k.set(x, 3, z, z == 2 ? slab(slabOf("stone_bricks"), "bottom") : k.wallStone(x, 3, z, 0.6));
            }
        }
        for (int x = X0; x <= X1; x++) {
            boolean stemCol = x % 2 == 0;
            for (int row = 0; row < 2; row++) {
                boolean b = row == 1;
                int zP = b ? 4 : 0, zS = b ? 3 : 1;          // piston line, soil
                String toward = b ? "north" : "south";
                k.set(x, 1, zS, stemCol ? st("farmland", "moisture", "7") : "dirt");
                if (stemCol) {
                    k.set(x, 2, zS, st(stem, "age", "0"));
                    k.set(x, 2, zP, k.wallStone(x, 2, zP, 0.35));                       // back block
                    k.set(x, 3, zS, st("observer", "facing", "down"));                // looks at the stem
                    k.set(x, 4, zS, "redstone_wire");                                 // observer output -> line
                } else {
                    k.set(x, 2, zP, st("piston", "facing", toward));
                    if (contains(TORCHES, x)) k.set(x, 3, zS, st("wall_torch", "facing", toward));
                }
                k.set(x, 3, zP, "stone_bricks");                                      // powers the piston below
                k.set(x, 4, zP, "redstone_wire");                                     // the line
            }
        }
        // channel: two sources at the ends flow to the middle, where a hopper takes the drops
        k.set(X0, 1, 2, st("water", "level", "0"));
        k.set(X1, 1, 2, st("water", "level", "0"));
        k.set(8, 0, 2, st("hopper", "facing", "south"));
        k.set(8, 0, 3, st("hopper", "facing", "south"));
        k.set(8, 0, 4, st("hopper", "facing", "south"));
        k.set(8, 0, 5, st("chest", "facing", "south"));
        k.set(7, 0, 5, slab(slabOf("stone_bricks"), "bottom"));
        k.set(9, 0, 5, slab(slabOf("stone_bricks"), "bottom"));

        k.finish();
        d.grid = g;
        d.front = "south";                // the chest side
        d.difficulty = "medium";
        String fruit = stem.startsWith("melon") ? "melon" : "pumpkin";
        d.start("Build it; pour a water bucket into each end of the middle channel if your builder skipped liquids.",
                "Plant " + fruit + " seeds on the 14 farmland blocks under the observers (the builder may already have done it).",
                "Leave the dirt spots between the stems empty: that is where the fruit grows.",
                "Empty the chest at the front now and then.");
        d.note("The stems take about an hour to grow before the first " + fruit + "s appear.",
                "Don't put anything on the dirt spots or in the channel.");

        TestSpec t = new TestSpec();
        t.collect(8, 0, 5);
        t.ticks = 72000;
        for (int x = X0 + 1; x <= X1 - 1; x += 2) {
            t.bonemeal(x, 2, 1);
            t.bonemeal(x, 2, 3);
        }
        t.method = "Stems set fully grown at the start (as on a farm that has been running a while), then one hour of game time.";
        d.test = t;
        return d;
    }

    private static boolean contains(int[] a, int v) {
        for (int i : a) if (i == v) return true;
        return false;
    }
}

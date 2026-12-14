package altoclef.schemgen.designs.builds;

import altoclef.schemgen.core.BlockRegistry;
import altoclef.schemgen.core.Design;
import altoclef.schemgen.core.Grid;
import altoclef.schemgen.core.TestSpec;
import altoclef.schemgen.designs.Kit;

import static altoclef.schemgen.designs.Kit.*;

/**
 * Blacksmith's forge: a two-storey smithy (stone below, a timber-framed upper floor that juts out over the front)
 * whose roof sweeps down on one side over an open forge shed. In the shed stands a working smelter against a big stone
 * chimney: ore goes in the chest on top, coal in the chests at its two sides, and two hopper-fed furnaces smelt
 * everything into the chest at the bottom. An anvil, a grindstone and a quenching cauldron sit in the shed; the shop
 * has a smithing table, a blast furnace, chests and barrels, and a ladder up to a bedroom.
 * <p>
 * Front = north (z = 0). House walls x 5..11, z 3 (ground-floor front; the upper floor juts out to z 2) to 10. Forge
 * shed x 1..4 under the long west slope of the house roof. Smelter at z 9, x 1..4; chimney x 2..3, z 10..11.
 * <pre>
 *  smelter, seen from the front (x 4 on the left):
 *  y4        [ore chest  ]
 *  y3  [coal][hopper][hopper][coal]
 *  y2  [hopper>][furnace][furnace][<hopper]
 *  y1  [out chest][hopper<][hopper<][cauldron]
 * </pre>
 */
public final class Blacksmith {
    private Blacksmith() {
    }

    static final int HX0 = 5, HX1 = 11, HZ0 = 3, HZJ = 2, HZ1 = 10;  // house walls; HZJ = jettied upper front
    static final int G_TOP = 4, BEAM = 5, U_TOP = 8, EAVE = 9;       // ground floor, floor beams, upper floor, roof
    static final int ZS = 9;                                          // smelter row

    public static Design build(BlockRegistry reg) {
        Design d = new Design("blacksmith", "Blacksmith's Forge", "build");
        Grid g = new Grid(reg, 13, 14, 12);
        Kit k = new Kit(g, d.id);

        // ---------------------------------------------------------------- ground: yard, shed floor, shop floor
        for (int x = 0; x <= 12; x++) {
            for (int z = 0; z <= 11; z++) {
                boolean house = x >= HX0 && x <= HX1 && z >= HZ0 && z <= HZ1;
                boolean houseWall = house && (x == HX0 || x == HX1 || z == HZ0 || z == HZ1);
                boolean shed = x >= 1 && x <= 4 && z >= HZ0 && z <= HZ1 + 1;
                if (houseWall) k.set(x, 0, z, k.footStone(x, 0, z));
                else if (house) k.set(x, 0, z, k.pickSalt(x, 0, z, 3, "stone_bricks", 4, "polished_andesite", 1, "cracked_stone_bricks", 1));
                else if (shed) k.set(x, 0, z, k.pickSalt(x, 0, z, 4, "cobblestone", 3, "coarse_dirt", 2, "andesite", 1, "stone", 1));
                else if (z <= 2) {
                    // a cobbled yard in front, ragged at its outer edge
                    if (z > 0 || k.rnd(x, 0, z, 9) < 0.7) k.set(x, 0, z, k.pathStone(x, 0, z));
                } else if (x == 0 && k.rnd(x, 0, z, 10) < 0.6) {
                    k.set(x, 0, z, k.pathStone(x, 0, z));             // drip line under the low eave
                }
            }
        }

        // ---------------------------------------------------------------- the house
        // ground floor: layered stone
        Medieval.stoneWall(k, HX0, HZ0, HX1, HZ0, 1, G_TOP);
        Medieval.stoneWall(k, HX0, HZ1, HX1, HZ1, 1, G_TOP);
        Medieval.stoneWall(k, HX0, HZ0 + 1, HX0, HZ1 - 1, 1, G_TOP);
        Medieval.stoneWall(k, HX1, HZ0 + 1, HX1, HZ1 - 1, 1, G_TOP);
        k.door(8, 1, HZ0, "spruce_door", "south", "left");
        for (int[] w : new int[][]{{6, HZ0}, {10, HZ0}, {7, HZ1}}) k.set(w[0], 2, w[1], "iron_bars");   // shop windows
        k.set(HX1, 2, 5, "iron_bars");
        k.set(HX1, 2, 8, "iron_bars");

        // floor beams at y 5: the side beams run out to the jettied front, front and back beams across
        for (int z = HZJ; z <= HZ1; z++) {
            k.set(HX0, BEAM, z, axis("spruce_log", "z"));
            k.set(HX1, BEAM, z, axis("spruce_log", "z"));
        }
        for (int x = HX0 + 1; x <= HX1 - 1; x++) {
            k.set(x, BEAM, HZJ, axis("spruce_log", "x"));
            k.set(x, BEAM, HZ1, axis("spruce_log", "x"));
            for (int z = HZ0; z < HZ1; z++) k.set(x, BEAM, z, "spruce_planks");      // the upper floor
        }
        // brackets under the jetty
        for (int x : new int[]{HX0, 8, HX1}) k.set(x, G_TOP, HZJ, stairs("spruce_stairs", "south", "top"));

        // upper floor: timber frame with windows
        for (int x : new int[]{7, 9}) {
            k.set(x, 7, HZJ, "glass_pane");
            k.set(x, 7, HZ1, "glass_pane");
        }
        k.set(HX1, 7, 4, "glass_pane");
        k.set(HX1, 7, 8, "glass_pane");
        Medieval.timberX(k, HZJ, HX0, HX1, 6, U_TOP, HX0, 8, HX1);
        Medieval.timberX(k, HZ1, HX0, HX1, 6, U_TOP, HX0, 8, HX1);
        Medieval.timberZ(k, HX0, HZJ + 1, HZ1 - 1, 6, U_TOP, 6);
        Medieval.timberZ(k, HX1, HZJ + 1, HZ1 - 1, 6, U_TOP, 6);
        // wall plates the roof sits on
        for (int z = HZJ; z <= HZ1; z++) {
            k.set(HX0, EAVE, z, axis("spruce_log", "z"));
            k.set(HX1, EAVE, z, axis("spruce_log", "z"));
        }

        // roof: ridge front to back, gables over the jettied front and the back
        Medieval.roofAlongZ(k, 1, 11, 4, 12, EAVE, "spruce");
        k.set(8, 10, HZJ, "glass_pane");                                          // a small window in the front gable
        Medieval.gableTimberZ(k, HZJ, 4, 12, EAVE, EAVE);
        Medieval.gableTimberZ(k, HZ1, 4, 12, EAVE, EAVE);
        Medieval.vergeZ(k, 1, 4, 12, EAVE, "spruce");
        Medieval.vergeZ(k, 11, 4, 12, EAVE, "spruce");
        for (int zc : new int[]{4, 8}) {                                           // dormers light the attic
            Medieval.dormerZ(k, zc, 4, EAVE, -1, "spruce");
            Medieval.dormerZ(k, zc, 12, EAVE, 1, "spruce");
        }

        // ---------------------------------------------------------------- the forge shed under a catslide roof
        // chimney: a 2x2 stack behind the smelter, through the roof, with two campfires smoking on top
        for (int x = 2; x <= 3; x++) {
            for (int z = HZ1; z <= HZ1 + 1; z++) {
                for (int y = 1; y <= 11; y++) {
                    k.set(x, y, z, y == 1 ? k.footStone(x, y, z) : y >= 9 ? k.pickSalt(x, y, z, 12, "stone_bricks", 3, "polished_andesite", 1)
                            : Medieval.stone(k, x, y, z, 1, 11));
                }
            }
        }
        k.set(2, 12, HZ1, st("campfire", "lit", "true", "signal_fire", "false", "facing", "north"));
        k.set(3, 12, HZ1 + 1, st("campfire", "lit", "true", "signal_fire", "false", "facing", "north"));
        k.set(3, 12, HZ1, slab("stone_brick_slab", "bottom"));
        k.set(2, 12, HZ1 + 1, slab("stone_brick_slab", "bottom"));
        // back wall of the shed beside the chimney
        for (int y = 1; y <= 5; y++) k.set(1, y, HZ1, Medieval.stone(k, 1, y, HZ1, 1, 8));
        for (int y = 1; y <= 8; y++) k.set(4, y, HZ1, Medieval.stone(k, 4, y, HZ1, 1, 8));

        // the long west slope of the house roof carries on down over the shed (x 3 at y 8 ... x 0 at y 5)
        for (int x = 0; x <= 3; x++) {
            for (int z = 1; z <= 11; z++) {
                if (k.air(x, 5 + x, z)) k.set(x, 5 + x, z, stairs("spruce_stairs", "east"));
            }
        }
        for (int x = 1; x <= 4; x++) {                                         // thick edges front and back
            for (int z : new int[]{1, 11}) if (k.air(x, 4 + x, z)) k.set(x, 4 + x, z, stairs("spruce_stairs", "west", "top"));
        }

        // posts along the open west side, a beam across the front, a timber panel above it
        for (int z : new int[]{HZ0, 6}) {
            for (int y = 1; y <= 5; y++) k.set(1, y, z, axis("spruce_log", "y"));
        }
        for (int x = 2; x <= 4; x++) k.set(x, 5, HZ0, axis("spruce_log", "x"));
        for (int x = 2; x <= 4; x++) {
            for (int y = 6; y <= 4 + x; y++) k.set(x, y, HZ0, x == 4 ? axis("spruce_log", "y") : "birch_planks");
        }
        // a low stone wall with a rail between the front posts
        for (int z = 4; z <= 5; z++) {
            k.set(1, 1, z, k.footStone(1, 1, z));
            k.set(1, 2, z, "spruce_fence");
        }

        // ---------------------------------------------------------------- the smelter (see the class comment)
        k.set(2, 4, ZS, st("chest", "facing", "north", "type", "left"));          // ore in
        k.set(3, 4, ZS, st("chest", "facing", "north", "type", "right"));
        k.set(2, 3, ZS, st("hopper", "facing", "down"));
        k.set(3, 3, ZS, st("hopper", "facing", "down"));
        k.set(2, 2, ZS, st("furnace", "facing", "north", "lit", "false"));
        k.set(3, 2, ZS, st("furnace", "facing", "north", "lit", "false"));
        k.set(1, 3, ZS, st("chest", "facing", "north", "type", "single"));        // coal for the right furnace
        k.set(1, 2, ZS, st("hopper", "facing", "east"));
        k.set(4, 3, ZS, st("chest", "facing", "north", "type", "single"));        // coal for the left furnace
        k.set(4, 2, ZS, st("hopper", "facing", "west"));
        k.set(2, 1, ZS, st("hopper", "facing", "east"));                          // ingots out...
        k.set(3, 1, ZS, st("hopper", "facing", "east"));
        k.set(4, 1, ZS, st("chest", "facing", "north", "type", "single"));        // ...into this chest
        k.set(1, 1, ZS, "cauldron");                                              // quenching tub
        k.set(1, 4, ZS, slab("stone_brick_slab", "bottom"));                     // shelves over the coal chests
        k.set(4, 4, ZS, slab("stone_brick_slab", "bottom"));                     // (a full block would keep them shut)

        // shed tools and light
        k.set(4, 1, 5, st("anvil", "facing", "east"));
        k.set(4, 1, 7, st("grindstone", "face", "floor", "facing", "east"));
        k.set(3, 7, 6, lantern(true));
        k.set(2, 6, 4, lantern(true));
        // a log pile for the forge under the low eave
        for (int z : new int[]{4, 7, 8}) if (k.air(0, 0, z)) k.set(0, 0, z, k.footStone(0, 0, z));
        for (int z = 7; z <= 8; z++) k.set(0, 1, z, axis("spruce_log", "z"));
        k.set(0, 2, 8, axis("spruce_log", "z"));
        k.set(0, 1, 4, "barrel");

        // ---------------------------------------------------------------- inside the house
        k.set(6, 1, 9, st("blast_furnace", "facing", "north", "lit", "false"));
        k.set(7, 1, 9, "smithing_table");
        k.set(6, 1, 4, st("barrel", "facing", "up"));
        k.set(6, 1, 5, st("barrel", "facing", "up"));
        k.set(6, 2, 4, lantern(false));
        k.set(10, 1, 6, st("chest", "facing", "west", "type", "right"));
        k.set(10, 1, 7, st("chest", "facing", "west", "type", "left"));
        for (int y = 1; y <= 6; y++) k.set(10, y, 9, st("ladder", "facing", "north"));
        k.set(8, G_TOP, 6, lantern(true));
        // upstairs: a bed, a chest and a lantern
        k.bed(6, 6, 8, "white_bed", "south");
        k.set(7, 6, 9, st("chest", "facing", "north", "type", "single"));
        k.set(9, 6, 4, lantern(false));

        // ---------------------------------------------------------------- outside touches
        k.set(7, G_TOP, HZJ, lantern(true));                                      // under the jetty, by the door
        Medieval.vines(k, 10, G_TOP, HZJ, 2);
        Medieval.vines(k, 12, 4, 6, 3);
        Medieval.vines(k, 1, 8, HZ1 + 1, 2);
        Medieval.bush(k, 12, 1, 9, true);
        Medieval.bush(k, 0, 1, 10, false);
        for (int[] f : new int[][]{{6, 1, 0}, {10, 1, 1}, {12, 3, 2}}) {
            k.set(f[0], 0, f[1], "dirt");
            k.set(f[0], 1, f[1], switch (f[2]) {
                case 0 -> "poppy";
                case 1 -> "cornflower";
                default -> "oxeye_daisy";
            });
        }
        k.set(12, 0, 9, "dirt");
        k.set(0, 0, 10, "dirt");

        k.finish();
        d.grid = g;
        d.planCutY = 2;
        d.description = "A two-storey smithy with a timber-framed upper floor and a big stone chimney. Its open forge "
                + "shed holds a working smelter: two furnaces fed by hoppers turn the ore you drop in into ingots on their own.";
        d.tags("blacksmith", "smithy", "forge", "furnace", "smelter", "village", "medieval");
        d.difficulty = "medium";
        d.start("Put ore, raw metal, sand or anything else you want smelted in the big chest at the top of the smelter, in the forge shed.",
                "Put coal (or charcoal) in the two smaller chests at its sides, one for each furnace.",
                "Take the results from the chest at the bottom on the left. Both furnaces work at once, about 12 items a minute.");
        d.note("Only put things that can be smelted in the top chest: anything else gets stuck in a furnace and stops it.",
                "The two campfires on the chimney make the smoke. They burn forever and do not spread fire.",
                "Upstairs is a bedroom; the ladder is in the back corner of the shop.");
        d.requires("Coal or charcoal to run the smelter");

        TestSpec t = new TestSpec();
        t.load(2, 4, ZS, "raw_iron", 32);
        t.load(1, 3, ZS, "coal", 4);
        t.load(4, 3, ZS, "coal", 4);
        t.collect(4, 1, ZS);
        t.ticks = 6000;
        t.traceEvery = 1200;
        t.expect("iron_ingot", 32);
        t.countItems.add("minecraft:iron_ingot");
        t.checkPlacement = true;
        t.method = "Built block by block in a test world; 32 raw iron went into the ore chest and 4 coal into each coal "
                + "chest. Five minutes later all 32 iron ingots had to be in the output chest, and every block of the "
                + "building had to be still as designed.";
        d.test = t;
        return d;
    }
}

package altoclef.schemgen.designs.farms;

import altoclef.schemgen.core.BlockRegistry;
import altoclef.schemgen.core.Design;
import altoclef.schemgen.core.Grid;
import altoclef.schemgen.core.TestSpec;
import altoclef.schemgen.designs.Kit;

import java.util.ArrayList;
import java.util.List;

import static altoclef.schemgen.designs.Kit.*;

/**
 * Iron farm: three villagers in a small bedroom high above a water-covered platform, and a zombie in a
 * cell at the other end of the platform.
 * <p>
 * How it works (26.4 rules): a villager panics while it sees a zombie within 8 blocks, and every 5 seconds
 * a panicking villager tries to summon a golem if three villagers nearby have slept in the last day and
 * none has seen a golem in the last 30 seconds. The beds point their heads at the zombie, which stands
 * 7 blocks from the head end and 2.5 blocks lower. A villager that has just got up stands on the head end:
 * it sees the zombie over the fence and panics all day. Lying in bed its eyes are below the top of that
 * fence, so it cannot see the zombie and sleeps through the night (the game test showed that villagers
 * standing at the foot end, more than 8 blocks away, never panic). Golems can only appear on the
 * platform (every other surface in reach is a slab, stair, fence, sign or glass); the water pushes them
 * to a 2x2 hole held by signs, they drop through a lava layer (also held by signs) onto hoppers and burn.
 * Iron and poppies go into the chest at the bottom.
 * <p>
 * Layout: x = east, z = south. The bedroom is at the south end, the zombie cell at the north end, stairs
 * up the west side, chest at the bottom reached from the north.
 */
public final class IronFarm {
    private IronFarm() {
    }

    private static final int OX = 1; // farm x offset; the staircase uses x = 0

    public static Design basic(BlockRegistry reg) {
        Design d = new Design("iron-farm-basic", "Basic Iron Farm", "farm");
        Grid g = new Grid(reg, 11, 16, 13);
        Kit k = new Kit(g, d.id);
        P p = new P(k);

        // ---------------------------------------------------------- floor, pillars
        for (int x = 3; x <= 6; x++) for (int z = 4; z <= 7; z++) p.set(x, 0, z, k.footStone(x + OX, 0, z));
        for (int x = 4; x <= 5; x++) for (int z = 0; z <= 3; z++) p.set(x, 0, z, k.pathStone(x + OX, 0, z));
        int[][] pillars = {{0, 1}, {9, 1}, {0, 10}, {9, 10}, {3, 10}};
        for (int[] c : pillars) {
            for (int y = 0; y <= 5; y++) p.set(c[0], y, c[1], y == 0 ? k.footStone(c[0] + OX, y, c[1]) : k.wallStone(c[0] + OX, y, c[1], y / 9.0));
        }

        // ---------------------------------------------------------- kill chamber (x 3..6, z 4..7, y 1..5)
        for (int y = 1; y <= 5; y++) {
            for (int x = 3; x <= 6; x++) {
                for (int z = 4; z <= 7; z++) {
                    boolean ring = x == 3 || x == 6 || z == 4 || z == 7;
                    boolean alcove = z == 4 && (x == 4 || x == 5) && y <= 2;
                    if (ring && !alcove) p.set(x, y, z, k.wallStone(x + OX, y, z, 0.15 + y / 12.0));
                }
            }
        }
        p.set(4, 1, 5, st("chest", "facing", "north", "type", "left"));
        p.set(5, 1, 5, st("chest", "facing", "north", "type", "right"));
        p.set(4, 1, 6, "cobblestone");
        p.set(5, 1, 6, "cobblestone");
        p.set(4, 2, 5, st("hopper", "facing", "down"));
        p.set(5, 2, 5, st("hopper", "facing", "down"));
        p.set(4, 2, 6, st("hopper", "facing", "north"));
        p.set(5, 2, 6, st("hopper", "facing", "north"));
        signs2x2(p, 4);                       // hold the lava
        p.set(4, 5, 5, st("lava", "level", "0"));
        // torches on the chamber so nothing spawns under the platform
        p.set(2, 3, 5, st("wall_torch", "facing", "west"));
        p.set(7, 3, 6, st("wall_torch", "facing", "east"));
        p.set(5, 3, 8, st("wall_torch", "facing", "south"));
        p.set(4, 3, 3, st("wall_torch", "facing", "north"));

        // ---------------------------------------------------------- platform (x 0..9, z 1..10)
        for (int x = 0; x <= 9; x++) {
            for (int z = 1; z <= 10; z++) {
                boolean ring = x == 0 || x == 9 || z == 1 || z == 10;
                boolean hole = (x == 4 || x == 5) && (z == 5 || z == 6);
                if (hole) continue;
                p.set(x, 6, z, ring ? k.wallStone(x + OX, 6, z, 0.45) : "cobblestone");
                if (ring) {
                    p.set(x, 7, z, k.wallStone(x + OX, 7, z, 0.6));
                    p.set(x, 8, z, slab(slabOf(k.wallStone(x + OX, 8, z, 0.8)), "bottom"));
                }
            }
        }
        signs2x2(p, 6);                       // hold the water over the hole
        for (int[] c : new int[][]{{1, 2}, {8, 2}, {1, 9}, {8, 9}}) p.set(c[0], 7, c[1], st("water", "level", "0"));
        // stone column carrying the bedroom's south-west corner
        p.set(3, 8, 10, k.wallStone(3 + OX, 8, 10, 0.7));
        p.set(3, 9, 10, k.wallStone(3 + OX, 9, 10, 0.8));
        p.set(3, 10, 10, k.wallStone(3 + OX, 10, 10, 0.9));

        // ---------------------------------------------------------- zombie cell (x 3..5, z 0..2, y 9..12)
        for (int x = 3; x <= 5; x++) for (int z = 0; z <= 2; z++) p.set(x, 9, z, k.footStone(x + OX, 9, z));
        for (int y = 10; y <= 11; y++) {
            for (int z = 0; z <= 2; z++) {
                p.set(3, y, z, k.pickSalt(3 + OX, y, z, 9, "mossy_cobblestone", 2, "cobblestone", 2, "stone_bricks", 1));
                p.set(5, y, z, k.pickSalt(5 + OX, y, z, 9, "mossy_cobblestone", 2, "cobblestone", 2, "stone_bricks", 1));
            }
            p.set(4, y, 0, k.pickSalt(4 + OX, y, 0, 9, "mossy_cobblestone", 2, "cobblestone", 2));
        }
        p.set(4, 10, 2, "spruce_fence");      // the villagers see the zombie over this fence
        for (int x = 3; x <= 5; x++) for (int z = 0; z <= 2; z++) {
            if (x == 4 && z == 2) continue;   // open: line of sight passes here
            if (x == 4 && z == 1) continue;   // the hatch
            p.set(x, 12, z, slab("cobblestone_slab", "bottom"));
        }
        p.set(4, 12, 1, trapdoor("spruce_trapdoor", "south", "bottom", false));
        // a little roof high over the cell: a closed trapdoor lets sunlight through, so without it the zombie
        // burns on the first sunny day. High enough to walk under while luring the zombie in.
        for (int y = 13; y <= 14; y++) {
            p.set(3, y, 0, "spruce_fence");
            p.set(5, y, 0, "spruce_fence");
        }
        for (int x = 3; x <= 5; x++) for (int z = 0; z <= 2; z++) p.set(x, 15, z, slab("spruce_slab", "bottom"));

        // ---------------------------------------------------------- bedroom (x 2..6, z 7..10, floor y 11)
        for (int x = 2; x <= 6; x++) for (int z = 7; z <= 10; z++) p.set(x, 11, z, "spruce_planks");
        for (int x = 3; x <= 5; x++) {
            k.bed(x + OX, 12, 9, "red_bed", "north"); // head at z 8, towards the zombie
            p.set(x, 12, 7, "spruce_fence");   // open above: the villagers look out over it
        }
        for (int y = 12; y <= 14; y++) {
            for (int z = 7; z <= 10; z++) {
                boolean corner = z == 7 || z == 10;
                p.set(2, y, z, corner ? axis("stripped_spruce_log", "y") : "spruce_planks");
                p.set(6, y, z, corner ? axis("stripped_spruce_log", "y") : "spruce_planks");
            }
            for (int x = 3; x <= 5; x++) p.set(x, y, 10, "spruce_planks");
        }
        // gate in the west wall: step up onto the wall block, gate above it
        p.set(2, 13, 9, st("spruce_fence_gate", "facing", "east"));
        p.air(2, 14, 9);
        for (int x = 2; x <= 6; x++) for (int z = 7; z <= 10; z++) p.set(x, 15, z, slab("spruce_slab", "bottom"));

        // ---------------------------------------------------------- stairs, walkway, railing
        // stairs on the west side (x = -1 in farm coordinates), climbing north from z = 12 to z = 1
        for (int z = 1; z <= 12; z++) {
            int y = 12 - z;
            p.set(-1, y, z, stairs("stone_brick_stairs", "north"));
            if (y >= 1) p.set(-1, y - 1, z, k.wallStone(OX - 1, y - 1, z, 0.3));
        }
        // walkway at the top: east over the cell roof to the hatch, and south along the west edge to the bedroom gate
        for (int x = 0; x <= 2; x++) p.set(x, 12, 1, slab("spruce_slab", "bottom"));
        for (int z = 2; z <= 9; z++) p.set(0, 12, z, slab("spruce_slab", "bottom"));
        p.set(1, 12, 9, slab("spruce_slab", "bottom"));
        for (int z = 2; z <= 8; z++) p.set(1, 12, z, "spruce_fence");

        k.finish();
        d.grid = g;

        // golems may only appear on the platform
        List<int[]> villagers = new ArrayList<>();
        for (int x = 3; x <= 5; x++) for (int z = 8; z <= 9; z++) villagers.add(new int[]{x + OX, 12, z});
        GolemSpawnCheck.Result r = GolemSpawnCheck.check(g, villagers,
                pos -> pos[1] == 7 && pos[0] >= 1 + OX && pos[0] <= 8 + OX && pos[2] >= 2 && pos[2] <= 9);
        if (!r.bad().isEmpty()) throw new IllegalStateException("iron farm: golems could spawn off the platform at " + r.bad());
        System.out.printf("      golem spots on the platform: %d columns, %.0f%% of tries land there%n", r.goodColumns(), r.successPerTry() * 100);

        d.description = "Three villagers sleep in a little bedroom above a water platform; a zombie in a cell scares them "
                + "during the day, so they call iron golems that are washed into a lava trap. Iron and poppies collect in the chest at the bottom.";
        d.tags("iron", "villagers", "golems", "afk");
        d.startSummary = "pour the water and lava, walk 3 villagers onto the beds, lure a zombie into the cell at night, then wait one night.";
        d.difficulty = "medium";
        d.requires("3 villagers (adults)",
                "1 adult zombie (a husk also works; not a baby, not a zombie villager) - give it a name tag so it never despawns",
                "2 water buckets (for 4 water sources: refill them from a 2x2 pool) and 1 lava bucket",
                "Flat, open ground: nothing within 9 blocks of the farm may stand higher than 4 blocks, or golems can spawn on it",
                "Stay within about 100 blocks while it runs");
        d.start("Build it. If your builder skipped liquids: pour water into the 4 inside corners of the platform (y+7) and one lava bucket into the little pit right under the 2x2 hole (the signs hold it).",
                "Walk up the stone stairs on the right-hand side (seen from the front). The walkway leads to the back, to the bedroom gate, and across over the zombie cell roof.",
                "Villagers: push them up the stairs and along the walkway one at a time (or ride them up in a minecart) and through the gate onto the beds. Close the gate.",
                "Zombie (do this at night, zombies burn in sunlight): let one follow you up the stairs. Walk over the cell roof to its far side, open the trapdoor in the roof, step back: the zombie walks onto the open hatch and drops into the cell. Close the hatch. The little roof above the cell keeps the sun off it from then on.",
                "Wait one night: villagers must sleep before they call golems. Collect from the chest at the bottom (walk in from the front).");
        d.note("Golems only come during the day; at night the villagers sleep.",
                "Do not stand on the platform: golems are washed into lava, and so would you be.");
        d.estimatedOutputPerHour.put("minecraft:iron_ingot", 70);
        d.estimateNote = "about one golem every 3 to 4 minutes over a whole day and night";

        TestSpec t = new TestSpec();
        t.mob("villager", 3 + OX, 13, 9).mob("villager", 4 + OX, 13, 8).mob("villager", 5 + OX, 13, 9);
        t.mob("zombie", 4 + OX, 10, 1);
        t.collect(4 + OX, 1, 5).collect(5 + OX, 1, 5);
        t.warmupTicks = 24000;
        t.ticks = 72000;
        t.countItems.add("minecraft:iron_ingot");
        t.countItems.add("minecraft:poppy");
        t.expect("iron_ingot", 40);
        t.expectEntitiesAtLeast.put("minecraft:villager", 3);
        t.expectEntitiesAtLeast.put("minecraft:zombie", 1);
        t.method = "3 villagers and a zombie spawned in place; one in-game day to let them sleep, then 3 in-game days counted.";
        d.test = t;
        return d;
    }

    /** Wall signs filling the 2x2 at (4..5, y, 5..6), hung on the walls around it. */
    private static void signs2x2(P p, int y) {
        p.set(4, y, 5, st("oak_wall_sign", "facing", "east"));
        p.set(4, y, 6, st("oak_wall_sign", "facing", "east"));
        p.set(5, y, 5, st("oak_wall_sign", "facing", "west"));
        p.set(5, y, 6, st("oak_wall_sign", "facing", "west"));
    }

    /** Farm-coordinate setter (adds the x offset). */
    private static final class P {
        final Kit k;

        P(Kit k) {
            this.k = k;
        }

        void set(int x, int y, int z, String s) {
            k.set(x + OX, y, z, s);
        }

        void air(int x, int y, int z) {
            k.set(x + OX, y, z, "air");
        }
    }
}

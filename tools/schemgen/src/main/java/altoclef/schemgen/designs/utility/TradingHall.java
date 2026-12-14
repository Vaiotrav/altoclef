package altoclef.schemgen.designs.utility;

import altoclef.schemgen.core.BlockRegistry;
import altoclef.schemgen.core.Design;
import altoclef.schemgen.core.Grid;
import altoclef.schemgen.core.TestSpec;
import altoclef.schemgen.designs.Kit;
import altoclef.schemgen.designs.builds.Medieval;

import static altoclef.schemgen.designs.Kit.*;

/**
 * Trading hall: twelve villager stalls, six on each side of a lit walkway. A stone ground storey with buttresses, a
 * timber-framed upper storey that juts out over it on corbels, and a steep spruce roof.
 * <p>
 * Each stall is one block wide with its job block as the counter in front: the villager can reach it, so it takes that
 * job, and you trade over it through the window above. A log beam over the window keeps the villager from climbing out
 * (it would need two free blocks above the counter). The door is a fence gate, which zombies can't open or break;
 * lanterns keep the inside too bright for mobs to spawn.
 * <p>
 * Layout: x = east (the hall runs west to east, gate in the west end), z = south. Stone walls at x 1 and 13, z 2 and
 * 10; the upper storey at z 1 and 11; stalls at x 2, 4 .. 12 in rows z 3 (north) and z 9 (south); counters at z 4 and
 * 8; walkway z 5..7.
 */
public final class TradingHall {
    private TradingHall() {
    }

    private static final int X0 = 1, X1 = 13;       // end walls
    private static final int ZN = 2, ZS = 10;       // stone long walls
    private static final int[] STALL_X = {2, 4, 6, 8, 10, 12};
    /** Job blocks, north row then south row (west to east). */
    private static final String[] NORTH_JOBS = {"lectern", "lectern", "composter", "smithing_table", "grindstone", "brewing_stand"};
    private static final String[] SOUTH_JOBS = {"lectern", "cartography_table", "composter", "blast_furnace", "stonecutter", "fletching_table"};

    public static Design build(BlockRegistry reg) {
        Design d = new Design("trading-hall", "Trading Hall", "utility");
        Grid g = new Grid(reg, 15, 15, 13);
        Kit k = new Kit(g, d.id);

        // ---------------------------------------------------------------- floor
        for (int x = X0; x <= X1; x++) {
            for (int z = ZN; z <= ZS; z++) {
                boolean rim = x == X0 || x == X1 || z == ZN || z == ZS;
                boolean walk = z >= 5 && z <= 7;
                k.set(x, 0, z, rim ? k.footStone(x, 0, z)
                        : walk ? k.pickSalt(x, 0, z, 11, "stone_bricks", 4, "polished_andesite", 3, "andesite", 1, "cracked_stone_bricks", 1)
                        : "spruce_planks");
            }
        }

        // ---------------------------------------------------------------- stone ground storey
        Medieval.stoneWall(k, X0, ZN, X1, ZN, 1, 3);
        Medieval.stoneWall(k, X0, ZS, X1, ZS, 1, 3);
        Medieval.stoneWall(k, X0, ZN + 1, X0, ZS - 1, 1, 3);
        Medieval.stoneWall(k, X1, ZN + 1, X1, ZS - 1, 1, 3);

        // ---------------------------------------------------------------- stalls, counters, windows
        for (int side = 0; side < 2; side++) {
            int zStall = side == 0 ? 3 : 9, zCounter = side == 0 ? 4 : 8;
            String toWalk = side == 0 ? "south" : "north";
            String[] jobs = side == 0 ? NORTH_JOBS : SOUTH_JOBS;
            for (int x = X0 + 1; x < X1; x++) {
                if (x % 2 == 0) {
                    k.set(x, 1, zCounter, jobState(jobs[(x - 2) / 2], toWalk));   // the stall behind it stays empty
                } else {
                    k.set(x, 1, zStall, "spruce_planks");                       // divider between stalls
                    k.set(x, 2, zStall, "spruce_planks");
                    k.set(x, 1, zCounter, "stripped_spruce_log");               // counter between job blocks
                    k.set(x, 2, zCounter, axis("spruce_log", "y"));             // window post
                }
                k.set(x, 3, zStall, "spruce_planks");                           // stall ceiling
                k.set(x, 3, zCounter, axis("spruce_log", "x"));                 // beam over the windows
                double r = k.rnd(x, 4, zStall, 17);                              // the loft over the stalls
                if (r < 0.25) k.set(x, 4, zStall, st("barrel", "facing", "up"));
                else if (r < 0.4) k.set(x, 4, zStall, axis("hay_block", "y"));
            }
        }

        // ---------------------------------------------------------------- upper storey, jutting out on corbels
        for (int x = X0; x <= X1; x++) {
            for (int z : new int[]{1, 11}) {
                String out = z == 1 ? "south" : "north";                       // corbels lean against the wall
                k.set(x, 3, z, stairs("stone_brick_stairs", out, "top"));
                boolean post = (x - X0) % 4 == 0;
                boolean window = (x - X0) % 4 == 2;
                for (int y = 4; y <= 5; y++) {
                    k.set(x, y, z, post ? axis("spruce_log", "y") : window ? "glass_pane" : "birch_planks");
                }
                k.set(x, 6, z, axis("spruce_log", "x"));                       // wall plate
            }
            // floor of the upper storey over the stone wall tops
            k.set(x, 4, ZN, x == X0 || x == X1 ? axis("spruce_log", "y") : "spruce_planks");
            k.set(x, 4, ZS, x == X0 || x == X1 ? axis("spruce_log", "y") : "spruce_planks");
        }
        // end walls of the upper storey (z 1..11 at x 1 and 13), then the gables above a tie beam
        for (int x : new int[]{X0, X1}) {
            for (int z = 2; z <= 10; z++) {
                boolean post = z == 4 || z == 8;
                boolean window = z == 6;
                for (int y = 4; y <= 5; y++) {
                    k.set(x, y, z, post ? axis("spruce_log", "y") : window ? "glass_pane" : "birch_planks");
                }
                k.set(x, 6, z, axis("spruce_log", "z"));
            }
            k.set(x, 3, 1, stairs("stone_brick_stairs", "south", "top"));
            k.set(x, 3, 11, stairs("stone_brick_stairs", "north", "top"));
        }
        Medieval.roofAlongX(k, 0, 14, 0, 12, 6, "spruce");
        k.set(X0, 8, 6, "glass_pane");                                          // small gable windows
        k.set(X1, 8, 6, "glass_pane");
        Medieval.gableTimberX(k, X0, 0, 12, 6, 6);
        Medieval.gableTimberX(k, X1, 0, 12, 6, 6);
        Medieval.vergeX(k, 0, 0, 12, 6, "spruce");
        Medieval.vergeX(k, 14, 0, 12, 6, "spruce");
        for (int xc : new int[]{3, 11}) {                                      // dormers over the upper windows
            Medieval.dormerX(k, xc, 12, 6, 1, "spruce");
            Medieval.dormerX(k, xc, 0, 6, -1, "spruce");
        }
        for (int y = 9; y <= 14; y++) {                                        // chimney through the north slope
            for (int x = 7; x <= 8; x++) k.set(x, y, 4, y == 14 ? "stone_bricks" : Medieval.stone(k, x, y, 4, 9, 14));
        }
        // tie beams across the hall, lanterns hanging over the walkway
        for (int x : new int[]{4, 7, 10}) {
            for (int z = 2; z <= 10; z++) k.set(x, 6, z, axis("spruce_log", "z"));
            k.set(x, 5, 6, lantern(true));
        }

        // ---------------------------------------------------------------- west end: gate; east end: windows
        k.set(X0, 1, 6, st("spruce_fence_gate", "facing", "east"));
        k.set(X0, 2, 6, "air");
        k.set(X0, 3, 6, "chiseled_stone_bricks");
        k.set(X0, 3, 5, stairs("stone_brick_stairs", "north", "top"));
        k.set(X0, 3, 7, stairs("stone_brick_stairs", "south", "top"));
        k.set(0, 0, 5, slab("stone_brick_slab", "bottom"));                    // step up to the gate
        k.set(0, 0, 6, stairs("stone_brick_stairs", "east"));
        k.set(0, 0, 7, slab("stone_brick_slab", "bottom"));
        for (int z : new int[]{4, 8}) {                                        // lanterns either side of the gate
            k.set(0, 0, z, k.footStone(0, 0, z));
            k.set(0, 1, z, "mossy_stone_brick_wall");
            k.set(0, 2, z, lantern(false));
        }
        for (int z = 5; z <= 7; z++) k.set(X1, 2, z, "glass_pane");

        // ---------------------------------------------------------------- buttresses under the upper storey's posts
        for (int x = X0; x <= X1; x += 4) {
            for (int z : new int[]{1, 11}) {
                k.set(x, 0, z, k.footStone(x, 0, z));
                k.set(x, 1, z, Medieval.stone(k, x, 1, z, 0, 3));
                k.set(x, 2, z, Medieval.stone(k, x, 2, z, 0, 3));
                int zo = z == 1 ? 0 : 12;                                       // a sloped foot one further out
                k.set(x, 0, zo, stairs(stairsOf(k.footStone(x, 0, zo)), z == 1 ? "south" : "north"));
            }
        }
        for (int z : new int[]{ZN, ZS}) {                                       // corner buttresses on the ends
            for (int x : new int[]{0, 14}) {
                k.set(x, 0, z, k.footStone(x, 0, z));
                k.set(x, 1, z, Medieval.stone(k, x, 1, z, 0, 3));
                k.set(x, 2, z, stairs("stone_brick_stairs", x == 0 ? "east" : "west"));
            }
        }

        // ---------------------------------------------------------------- overgrown touches
        Medieval.vines(k, 3, 2, 1, 2);
        Medieval.vines(k, 10, 2, 11, 2);
        Medieval.vines(k, 14, 2, 4, 2);
        Medieval.bush(k, 0, 0, 3, false);
        Medieval.bush(k, 14, 0, 9, true);
        Medieval.bush(k, 7, 0, 12, false);
        Medieval.bush(k, 11, 0, 0, false);

        k.finish();
        d.grid = g;
        d.front = "west";                 // the gate end
        d.planCutY = 2;

        d.description = "A long hall with twelve villager stalls, six each side of a lit walkway. Each villager stands behind "
                + "its job block and trades with you over it.";
        d.tags("villagers", "trading", "emeralds", "enchanted books");
        d.startSummary = "bring one villager into each stall; each takes the job block in front of it.";
        d.difficulty = "medium";
        d.requires("12 villagers (bring them in a boat or minecart, or breed them nearby)",
                "Light it at night until it's full (the lanterns are part of the build)");
        d.start("Build it. The job blocks are part of the build: 3 lecterns (librarians), 2 composters (farmers), a smithing "
                        + "table (toolsmith), grindstone (weaponsmith), brewing stand (cleric), cartography table, blast furnace "
                        + "(armorer), stonecutter (mason) and fletching table. Swap any of them for another job block before a "
                        + "villager arrives.",
                "Bring a villager into each stall from the walkway: push it in with a boat or a minecart on a rail, then break "
                        + "the boat or cart. A stall is the one-block gap behind each job block.",
                "The villager takes the job of the block in front of it within a minute. Trade with it over the counter.",
                "Keep the fence gate shut: zombies can't open it, so the villagers are safe.");
        d.note("Librarians buy paper (the sugar cane farm makes plenty) and sell enchanted books; farmers buy pumpkins and melons.",
                "A villager that hasn't traded yet can be given a new job: break its job block and put another one there.");

        TestSpec t = new TestSpec();
        for (int x : STALL_X) {
            t.mob("minecraft:villager", x, 1, 3, 1, true, false);
            t.mob("minecraft:villager", x, 1, 9, 1, true, false);
        }
        t.ticks = 6000;
        t.traceEvery = 1200;
        t.expectEmployed = 12;
        t.expectStayPut = true;
        t.expectEntitiesAtLeast.put("minecraft:villager", 12);
        t.method = "One adult villager put into each stall; after five minutes every villager must have taken a job and "
                + "still be in its stall.";
        d.test = t;
        return d;
    }

    private static String jobState(String job, String toWalk) {
        return switch (job) {
            case "lectern" -> st("lectern", "facing", toWalk);
            case "grindstone" -> st("grindstone", "face", "floor", "facing", toWalk);
            case "blast_furnace", "stonecutter" -> st(job, "facing", toWalk);
            default -> job;
        };
    }
}

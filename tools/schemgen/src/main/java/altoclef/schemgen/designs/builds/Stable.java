package altoclef.schemgen.designs.builds;

import altoclef.schemgen.core.BlockRegistry;
import altoclef.schemgen.core.Design;
import altoclef.schemgen.core.Grid;
import altoclef.schemgen.designs.Kit;

import static altoclef.schemgen.designs.Kit.*;

/**
 * Stables: stone below and timber above, steep spruce roofs. Every stall has a double gate (horses need an opening two
 * blocks wide), walls a horse cannot jump (planks with a fence on top), a feed bin (composter) and a hay bale.
 * <p>
 * Small: a row of two stalls that open to the front, with a hitching rail. Large: a barn with a central aisle, five
 * stalls, a tack room and a hayloft under the roof.
 */
public final class Stable {
    private Stable() {
    }

    /** Stall floor: trodden earth. */
    static String floor(Kit k, int x, int z) {
        return k.pickSalt(x, 0, z, 61, "coarse_dirt", 5, "dirt", 1);
    }

    // ------------------------------------------------------------------ small

    public static Design small(BlockRegistry reg) {
        Design d = new Design("stable-small", "Stable (small)", "build");
        Grid g = new Grid(reg, 11, 8, 10);
        Kit k = new Kit(g, d.id);
        final int zF = 2, zB = 7, plate = 4;

        for (int x = 1; x <= 9; x++) {
            for (int z = zF; z <= zB; z++) {
                boolean wall = x == 1 || x == 9 || z == zF || z == zB;
                k.set(x, 0, z, wall ? k.footStone(x, 0, z) : floor(k, x, z));
            }
            k.set(x, 0, 1, k.pathStone(x, 0, 1));                       // a paved strip under the eave
        }
        // back and end walls: stone below, timber above
        Medieval.stoneWall(k, 1, zB, 9, zB, 1, 2);
        Medieval.stoneWall(k, 1, zF + 1, 1, zB, 1, 2);
        Medieval.stoneWall(k, 9, zF + 1, 9, zB, 1, 2);
        k.set(3, 3, zB, "glass_pane");
        k.set(7, 3, zB, "glass_pane");
        // the open front: posts, a double gate into each stall, knee braces
        for (int x : new int[]{1, 5, 9}) for (int y = 1; y <= 3; y++) k.set(x, y, zF, axis("spruce_log", "y"));
        stallFront(k, 2, 4, zF, "x");
        stallFront(k, 6, 8, zF, "x");
        Medieval.timberX(k, zB, 1, 9, 3, 3, 1, 5, 9);
        Medieval.timberZ(k, 1, zF, zB, 3, 3, zF, zB);
        Medieval.timberZ(k, 9, zF, zB, 3, 3, zF, zB);
        // wall plates, tie beams over the stalls
        for (int x = 1; x <= 9; x++) {
            k.set(x, plate, zF, axis("spruce_log", "x"));
            k.set(x, plate, zB, axis("spruce_log", "x"));
        }
        for (int z = zF + 1; z < zB; z++) {
            k.set(1, plate, z, axis("spruce_log", "z"));
            k.set(9, plate, z, axis("spruce_log", "z"));
            k.set(3, plate, z, axis("spruce_log", "z"));
            k.set(7, plate, z, axis("spruce_log", "z"));
        }
        // the wall between the stalls: too high for a horse to jump
        for (int z = zF + 1; z < zB; z++) {
            k.set(5, 1, z, "spruce_planks");
            k.set(5, 2, z, "spruce_fence");
        }
        // roof, gables, verges
        Medieval.roofAlongX(k, 0, 10, 1, 8, plate, "spruce");
        k.set(1, 5, 4, "glass_pane");
        k.set(9, 5, 5, "glass_pane");
        Medieval.gableTimberX(k, 1, 1, 8, plate + 1, plate, false);
        Medieval.gableTimberX(k, 9, 1, 8, plate + 1, plate, false);
        Medieval.vergeX(k, 0, 1, 8, plate, "spruce");
        Medieval.vergeX(k, 10, 1, 8, plate, "spruce");
        Medieval.dormerX(k, 3, 1, plate, -1, "spruce");
        Medieval.dormerX(k, 7, 1, plate, -1, "spruce");

        // in the stalls: a hay bale and a feed bin each, lanterns from the beams, hay stored up on the beams
        k.set(2, 1, 6, axis("hay_block", "y"));
        k.set(4, 1, 6, "composter");
        k.set(8, 1, 6, axis("hay_block", "y"));
        k.set(6, 1, 6, "composter");
        k.set(3, 3, 5, lantern(true));
        k.set(7, 3, 5, lantern(true));
        for (int z = 4; z <= 5; z++) {
            k.set(3, plate + 1, z, axis("hay_block", "z"));
            k.set(7, plate + 1, z, axis("hay_block", "z"));
        }

        // out front: a hitching rail, sacks and a barrel
        for (int y = 0; y <= 1; y++) {
            k.set(6, y, 0, axis("spruce_log", "y"));
            k.set(9, y, 0, axis("spruce_log", "y"));
        }
        k.set(7, 1, 0, "spruce_fence");
        k.set(8, 1, 0, "spruce_fence");
        k.set(2, 0, 0, st("barrel", "facing", "up"));
        k.set(3, 0, 0, axis("hay_block", "x"));
        k.set(2, 1, 0, axis("hay_block", "y"));
        k.set(5, plate - 1, 1, lantern(true));

        // green
        Medieval.vines(k, 10, 2, 6, 2);
        Medieval.vines(k, 0, 2, 4, 2);
        Medieval.bush(k, 0, 0, 6, true);
        Medieval.bush(k, 10, 0, 3, false);
        flower(k, 0, 2, "poppy");
        flower(k, 10, 7, "oxeye_daisy");

        k.finish();
        d.grid = g;
        d.planCutY = 1;
        d.description = "A small timber stable with two stalls that open to the front, each with a double gate, a hay "
                + "bale and a feed bin. Out front is a rail to tie horses to.";
        d.tags("stable", "horses", "animals", "village", "medieval");
        d.difficulty = "easy";
        d.note("Each stall has a double gate: open both halves to lead a horse in or out.",
                "Tie a horse to the hitching rail with a lead, or leave it in a stall with the gate shut.");
        return d;
    }

    // ------------------------------------------------------------------ large

    public static Design large(BlockRegistry reg) {
        Design d = new Design("stable-large", "Stable (large)", "build");
        Grid g = new Grid(reg, 17, 14, 15);
        Kit k = new Kit(g, d.id);
        final int xW = 1, xE = 15, zF = 1, zB = 13, plate = 5;
        final int[] bays = {2, 6, 10};                   // each bay is z .. z+2; posts at z 5 and 9

        // ground: stone under the walls, earth in the stalls, a cobbled aisle that runs out of both doors
        for (int x = xW; x <= xE; x++) {
            for (int z = zF; z <= zB; z++) {
                boolean wall = x == xW || x == xE || z == zF || z == zB;
                boolean aisle = x >= 7 && x <= 9;
                k.set(x, 0, z, aisle ? k.pathStone(x, 0, z) : wall ? k.footStone(x, 0, z) : floor(k, x, z));
            }
        }
        for (int x = 7; x <= 9; x++) {
            k.set(x, 0, 0, k.pathStone(x, 0, 0));
            k.set(x, 0, 14, k.pathStone(x, 0, 14));
        }

        // outer walls: stone below, timber above (posts in line with the stall walls), windows into each stall
        Medieval.stoneWall(k, xW, zF, xW, zB, 1, 2);
        Medieval.stoneWall(k, xE, zF, xE, zB, 1, 2);
        Medieval.stoneWall(k, xW, zF, xE, zF, 1, 2);
        Medieval.stoneWall(k, xW, zB, xE, zB, 1, 2);
        for (int z : new int[]{3, 7, 11}) {
            k.set(xW, 3, z, "glass_pane");
            k.set(xE, 3, z, "glass_pane");
        }
        for (int x : new int[]{3, 4, 12, 13}) k.set(x, 3, zF, "glass_pane");
        k.set(12, 3, zB, "glass_pane");
        k.set(13, 3, zB, "glass_pane");
        Medieval.timberZ(k, xW, zF, zB, 3, 4, zF, 5, 9, zB);
        Medieval.timberZ(k, xE, zF, zB, 3, 4, zF, 5, 9, zB);
        Medieval.timberX(k, zF, xW, xE, 3, 4, xW, 6, 10, xE);
        Medieval.timberX(k, zB, xW, xE, 3, 4, xW, 6, 10, xE);
        // the doorways front and back: gates across the aisle, open above, a lintel and braces
        for (int zz : new int[]{zF, zB}) {
            for (int x = 7; x <= 9; x++) {
                k.set(x, 1, zz, st("spruce_fence_gate", "facing", "south"));
                k.set(x, 2, zz, "air");
                k.set(x, 3, zz, "air");
                k.set(x, 4, zz, axis("spruce_log", "x"));
            }
            for (int y = 1; y <= 4; y++) {
                k.set(6, y, zz, axis("spruce_log", "y"));
                k.set(10, y, zz, axis("spruce_log", "y"));
            }
            k.set(7, 3, zz, stairs("spruce_stairs", "west", "top"));
            k.set(9, 3, zz, stairs("spruce_stairs", "east", "top"));
        }

        // stall fronts along the aisle: posts, double gates, braces, and a beam that carries the loft
        for (int line : new int[]{6, 10}) {
            for (int z : new int[]{5, 9}) for (int y = 1; y <= 3; y++) k.set(line, y, z, axis("spruce_log", "y"));
            for (int z = zF + 1; z < zB; z++) k.set(line, 4, z, axis("spruce_log", "z"));
            for (int b : bays) {
                if (line == 6 && b == 10) continue;      // the tack room
                stallFront(k, b, b + 2, line, "z");
            }
        }
        // stall walls a horse cannot jump; the tack room gets a full wall
        for (int z : new int[]{5, 9}) {
            for (int x = 2; x <= 5; x++) {
                k.set(x, 1, z, "spruce_planks");
                k.set(x, 2, z, z == 9 ? "spruce_planks" : "spruce_fence");
                if (z == 9) {
                    k.set(x, 3, z, "spruce_planks");
                    k.set(x, 4, z, "spruce_planks");
                }
            }
            for (int x = 11; x <= 14; x++) {
                k.set(x, 1, z, "spruce_planks");
                k.set(x, 2, z, "spruce_fence");
            }
        }
        // in each stall: hay and a feed bin against the outer wall, a lantern
        for (int b : bays) {
            if (b != 10) {
                k.set(2, 1, b, axis("hay_block", "y"));
                k.set(2, 1, b + 2, "composter");
                k.set(4, 4, b + 1, lantern(true));
            }
            k.set(14, 1, b, axis("hay_block", "y"));
            k.set(14, 1, b + 2, "composter");
            k.set(12, 4, b + 1, lantern(true));
            k.set(8, 4, b + 1, lantern(true));
        }
        // tack room: a door from the aisle, a chest and barrels, the ladder to the loft
        Medieval.timberZ(k, 6, 10, 12, 1, 4);
        k.door(6, 1, 11, "spruce_door", "west", "left");
        k.set(5, 1, 12, st("chest", "facing", "north"));
        k.set(2, 1, 10, st("barrel", "facing", "up"));
        k.set(2, 2, 10, st("barrel", "facing", "up"));
        k.set(2, 1, 11, st("barrel", "facing", "east"));
        k.set(5, 1, 10, "crafting_table");

        // the loft floor over everything, the plates, the roof
        for (int x = xW + 1; x < xE; x++) for (int z = zF + 1; z < zB; z++) k.set(x, plate, z, "spruce_planks");
        for (int x = xW; x <= xE; x++) {
            k.set(x, plate, zF, axis("spruce_log", "x"));
            k.set(x, plate, zB, axis("spruce_log", "x"));
        }
        for (int z = zF + 1; z < zB; z++) {
            k.set(xW, plate, z, axis("spruce_log", "z"));
            k.set(xE, plate, z, axis("spruce_log", "z"));
        }
        for (int y = 1; y <= plate; y++) k.set(3, y, 12, facing("ladder", "north"));
        Medieval.roofAlongZ(k, 0, 14, 0, 16, plate, "spruce");
        // front gable: a loft door with a hoist beam over it; back gable: a window
        k.door(8, plate + 1, zF, "spruce_door", "north", "left");
        k.set(8, plate + 4, 0, axis("spruce_log", "z"));
        k.set(8, plate + 3, 0, "iron_chain");
        k.set(8, plate + 2, 0, axis("hay_block", "y"));
        k.set(8, plate + 3, zB, "glass_pane");
        k.set(8, plate + 4, zB, "glass_pane");
        Medieval.gableTimberZ(k, zF, 0, 16, plate + 1, plate, false);
        Medieval.gableTimberZ(k, zB, 0, 16, plate + 1, plate, false);
        for (int zz : new int[]{zF, zB}) {              // a collar beam and studs, so the gables are not bare panels
            for (int x = 0; x <= 16; x++) {
                if (k.id(x, plate + 3, zz).endsWith("birch_planks")) k.set(x, plate + 3, zz, axis("spruce_log", "x"));
                for (int y = plate + 1; y <= plate + 2; y++) {
                    if ((x == 4 || x == 12) && k.id(x, y, zz).endsWith("birch_planks")) k.set(x, y, zz, axis("spruce_log", "y"));
                }
            }
        }
        Medieval.vergeZ(k, 0, 0, 16, plate, "spruce");
        Medieval.vergeZ(k, 14, 0, 16, plate, "spruce");
        for (int zc : new int[]{3, 11}) {
            Medieval.dormerZ(k, zc, 0, plate, -1, "spruce");
            Medieval.dormerZ(k, zc, 16, plate, 1, "spruce");
        }
        // hay stored in the loft
        for (int z : new int[]{3, 4, 7, 10}) {
            k.set(4, plate + 1, z, axis("hay_block", "z"));
            k.set(12, plate + 1, z, axis("hay_block", "z"));
        }
        k.set(4, plate + 2, 4, axis("hay_block", "y"));
        k.set(12, plate + 2, 7, axis("hay_block", "y"));
        k.set(8, plate + 3, 7, lantern(true));

        // outside: a hitching rail along the west wall, sacks by the door, green
        for (int z : new int[]{4, 8}) for (int y = 0; y <= 1; y++) k.set(0, y, z, axis("spruce_log", "y"));
        for (int z = 5; z <= 7; z++) k.set(0, 1, z, "spruce_fence");
        k.set(5, 0, 0, axis("hay_block", "x"));
        k.set(4, 0, 0, axis("hay_block", "x"));
        k.set(5, 1, 0, axis("hay_block", "y"));
        k.set(11, 0, 0, st("barrel", "facing", "up"));
        for (int x : new int[]{6, 10}) {                 // lanterns on brackets either side of the door
            k.set(x, 4, 0, "spruce_fence");
            k.set(x, 3, 0, lantern(true));
        }
        Medieval.vines(k, 0, 2, 2, 2);
        Medieval.vines(k, 0, 2, 11, 2);
        Medieval.vines(k, 16, 2, 6, 2);
        Medieval.bush(k, 0, 0, 12, true);
        Medieval.bush(k, 16, 0, 2, false);
        Medieval.bush(k, 2, 0, 0, false);
        Medieval.bush(k, 14, 0, 14, true);
        flower(k, 0, 1, "poppy");
        flower(k, 13, 0, "cornflower");
        flower(k, 16, 10, "dandelion");

        k.finish();
        d.grid = g;
        d.planCutY = 1;
        d.description = "A big timber stable with a cobbled aisle through the middle, five stalls with double gates, a "
                + "tack room with a chest, and a hayloft under the roof with a hoist over its door.";
        d.tags("stable", "horses", "animals", "barn", "village", "medieval");
        d.difficulty = "medium";
        d.note("Each stall has a double gate: open both halves to lead a horse in or out.",
                "The ladder to the hayloft is in the tack room (the door at the back on the right as you walk in).");
        return d;
    }

    /**
     * A stall front along x (axis "x", in the plane z = line) or along z (axis "z", plane x = line) from a to b: a
     * fence at the first block, a double gate on the other two, and knee braces up under the beam.
     */
    static void stallFront(Kit k, int a, int b, int line, String axis) {
        boolean alongX = axis.equals("x");
        String gateFacing = alongX ? "south" : "east";
        for (int i = a; i <= b; i++) {
            int x = alongX ? i : line, z = alongX ? line : i;
            boolean gate = a < b ? (i > a) : true;
            k.set(x, 1, z, gate ? st("spruce_fence_gate", "facing", gateFacing) : "spruce_fence");
        }
        int xa = alongX ? a : line, za = alongX ? line : a, xb = alongX ? b : line, zb = alongX ? line : b;
        k.set(xa, 3, za, stairs("spruce_stairs", alongX ? "west" : "north", "top"));
        k.set(xb, 3, zb, stairs("spruce_stairs", alongX ? "east" : "south", "top"));
    }

    static void flower(Kit k, int x, int z, String id) {
        if (!k.air(x, 0, z)) return;
        k.set(x, 0, z, "dirt");
        k.set(x, 1, z, id);
    }
}

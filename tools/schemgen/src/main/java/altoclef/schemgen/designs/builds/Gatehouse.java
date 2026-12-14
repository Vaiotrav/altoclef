package altoclef.schemgen.designs.builds;

import altoclef.schemgen.core.BlockRegistry;
import altoclef.schemgen.core.Design;
import altoclef.schemgen.core.Grid;
import altoclef.schemgen.designs.Kit;

import static altoclef.schemgen.designs.Kit.*;

/**
 * Gatehouses: a gate passage under a guard room, a raised portcullis of iron bars in its slot, battlements on corbels.
 * The small one is a single square gate tower; the large one is a gate block between two taller towers, with a
 * walkway over the gate and a machicolated parapet over the arch.
 * <p>
 * Front = north (z = 0). The passage runs front to back, so it can sit in a wall line running left-right.
 */
public final class Gatehouse {
    private Gatehouse() {
    }

    /** Solid layered masonry block (both ends inclusive). */
    static void mass(Kit k, int x0, int x1, int z0, int z1, int y0, int y1, int layerTop) {
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++)
                for (int y = y0; y <= y1; y++) k.set(x, y, z, y == 0 ? k.footStone(x, y, z) : Medieval.stone(k, x, y, z, 0, layerTop));
    }

    static void clear(Kit k, int x0, int x1, int z0, int z1, int y0, int y1) {
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++)
                for (int y = y0; y <= y1; y++) k.set(x, y, z, "air");
    }

    /** Corbels at y around the block x0..x1 / z0..z1 (one out), a parapet floor on them and battlements on top. */
    static void battlements(Kit k, int x0, int x1, int z0, int z1, int y, boolean[] sides) {
        // sides: north, east, south, west
        for (int x = x0 - 1; x <= x1 + 1; x++) {
            for (int z = z0 - 1; z <= z1 + 1; z++) {
                boolean n = z == z0 - 1, s = z == z1 + 1, w = x == x0 - 1, e = x == x1 + 1;
                if (!(n || s || w || e)) continue;
                if (n && !sides[0] || e && !sides[1] || s && !sides[2] || w && !sides[3]) continue;
                String toBody = n ? "south" : s ? "north" : w ? "east" : "west";
                k.set(x, y, z, stairs(stairsOf(k.pickSalt(x, y, z, 41, "stone_bricks", 3, "mossy_stone_bricks", 1)), toBody, "top"));
                k.set(x, y + 1, z, k.pickSalt(x, y + 1, z, 42, "stone_bricks", 4, "polished_andesite", 2, "cracked_stone_bricks", 1));
                boolean merlon = (x + z) % 2 == 0;
                k.set(x, y + 2, z, merlon ? k.pickSalt(x, y + 2, z, 43, "stone_bricks", 4, "polished_andesite", 1)
                        : slab("stone_brick_slab", "bottom"));
            }
        }
    }

    /** A gate passage x0..x1 (3 wide), z0..z1, open up to yTop with a rounded top and a portcullis slot at zSlot. */
    static void passage(Kit k, int x0, int x1, int z0, int z1, int yTop, int zSlot) {
        clear(k, x0, x1, z0, z1, 1, yTop);
        for (int z = z0; z <= z1; z++) {
            k.set(x0, yTop, z, stairs("stone_brick_stairs", "west", "top"));
            k.set(x1, yTop, z, stairs("stone_brick_stairs", "east", "top"));
            for (int x = x0; x <= x1; x++) k.set(x, 0, z, k.pathStone(x, 0, z));
        }
        for (int x = x0; x <= x1; x++) k.set(x, yTop, zSlot, "iron_bars");          // portcullis, raised
        int xm = (x0 + x1) / 2;
        k.set(xm, yTop + 1, z0, "chiseled_stone_bricks");                           // keystones
        k.set(xm, yTop + 1, z1, "chiseled_stone_bricks");
    }

    /** A lantern hanging from a fence bracket that sticks out of the wall face at (x, y, z) toward {@code out}. */
    static void bracketLantern(Kit k, int x, int y, int z, String out) {
        k.set(x + dx(out), y, z + dz(out), "spruce_fence");
        k.set(x + dx(out), y - 1, z + dz(out), lantern(true));
    }

    // ------------------------------------------------------------------------------------------------ small

    public static Design small(BlockRegistry reg) {
        Design d = new Design("gatehouse-small", "Gatehouse (small)", "build");
        Grid g = new Grid(reg, 9, 13, 9);
        Kit k = new Kit(g, d.id);
        // body x 1..7, z 1..7, up to y 9
        mass(k, 1, 7, 1, 7, 0, 9, 11);
        passage(k, 3, 5, 1, 7, 4, 2);
        // guard room over the passage: floor at 5, room 6..8, ceiling at 9
        clear(k, 2, 6, 2, 6, 6, 8);
        for (int x = 2; x <= 6; x++) {
            for (int z = 2; z <= 6; z++) {
                k.set(x, 5, z, "spruce_planks");
                k.set(x, 9, z, "spruce_planks");
            }
        }
        k.set(4, 8, 4, lantern(true));
        // the way up: a door at the back of the right-hand wall, a ladder inside it up to a hatch in the roof
        k.door(6, 1, 7, "spruce_door", "north", "left");
        for (int y = 1; y <= 9; y++) k.set(6, y, 6, st("ladder", "facing", "west"));
        k.set(6, 10, 6, trapdoor("spruce_trapdoor", "north", "top", false));
        // arrow slits
        for (int[] w : new int[][]{{3, 7, 1}, {5, 7, 1}, {4, 7, 7}, {1, 7, 4}, {7, 7, 3}, {1, 2, 4}, {7, 3, 3}}) {
            k.set(w[0], w[1], w[2], "glass_pane");
        }
        // roof deck, then corbels, parapet and battlements all round
        for (int x = 1; x <= 7; x++) for (int z = 1; z <= 7; z++) if (k.air(x, 10, z)) k.set(x, 10, z, k.pickSalt(x, 10, z, 44, "stone_bricks", 3, "andesite", 1));
        battlements(k, 1, 7, 1, 7, 9, new boolean[]{true, true, true, true});
        k.set(0, 12, 0, lantern(false));
        k.set(8, 12, 8, lantern(false));
        // a sloped plinth (not across the gateway)
        for (int x = 0; x <= 8; x++) {
            for (int z = 0; z <= 8; z++) {
                boolean ring = x == 0 || x == 8 || z == 0 || z == 8;
                if (!ring || (x >= 3 && x <= 5)) continue;
                k.set(x, 0, z, k.footStone(x, 0, z));
                String toBody = z == 0 ? "south" : z == 8 ? "north" : x == 0 ? "east" : "west";
                k.set(x, 1, z, stairs(stairsOf(k.footStone(x, 1, z)), toBody));
            }
        }
        for (int x = 3; x <= 5; x++) {
            k.set(x, 0, 0, k.pathStone(x, 0, 0));
            k.set(x, 0, 8, k.pathStone(x, 0, 8));
        }
        bracketLantern(k, 2, 4, 1, "north");
        bracketLantern(k, 6, 4, 1, "north");
        Medieval.vines(k, 0, 8, 3, 4);
        Medieval.vines(k, 8, 8, 5, 3);
        Medieval.vines(k, 6, 7, 8, 2);

        k.finish();
        d.grid = g;
        d.planCutY = 2;
        d.description = "A square stone gate tower with an arched passage, a raised portcullis, a guard room above and "
                + "battlements on the roof. Put it in a wall or at the start of a road.";
        d.tags("gatehouse", "gate", "tower", "castle", "wall", "medieval");
        d.difficulty = "medium";
        d.start("Aim where the middle of the gateway should be: the passage runs away from you.",
                "Build. The door at the back of the right-hand side leads to a ladder up to the guard room and the roof.");
        d.note("The portcullis (iron bars) hangs raised in its slot: carts and horses pass underneath.");
        return d;
    }

    // ------------------------------------------------------------------------------------------------ large

    public static Design large(BlockRegistry reg) {
        Design d = new Design("gatehouse-large", "Gatehouse (large)", "build");
        Grid g = new Grid(reg, 17, 16, 9);
        Kit k = new Kit(g, d.id);
        // towers x 1..5 and 11..15 (z 1..7, up to y 12); gate block x 6..10 (z 2..7, up to y 10)
        mass(k, 1, 5, 1, 7, 0, 12, 14);
        mass(k, 11, 15, 1, 7, 0, 12, 14);
        mass(k, 6, 10, 2, 7, 0, 10, 14);
        passage(k, 7, 9, 2, 7, 5, 3);
        // gate room over the passage (floor 6, room 7..9)
        clear(k, 7, 9, 3, 6, 7, 9);
        for (int x = 7; x <= 9; x++) for (int z = 3; z <= 6; z++) k.set(x, 6, z, "spruce_planks");
        k.set(8, 9, 5, lantern(true));
        // towers: hollow, a floor at 6, a ladder up the inside to a roof hatch, a door at the back
        for (int[] t : new int[][]{{1, 5}, {11, 15}}) {
            int x0 = t[0], x1 = t[1], xl = x0 == 1 ? 2 : 14;           // ladder against the outer wall
            clear(k, x0 + 1, x1 - 1, 2, 6, 1, 11);
            for (int x = x0 + 1; x <= x1 - 1; x++) {
                for (int z = 2; z <= 6; z++) {
                    k.set(x, 6, z, "spruce_planks");
                    k.set(x, 12, z, "spruce_planks");
                }
            }
            for (int y = 1; y <= 12; y++) k.set(xl, y, 5, st("ladder", "facing", x0 == 1 ? "east" : "west"));
            k.set(xl, 13, 5, trapdoor("spruce_trapdoor", "north", "top", false));
            k.door(3 + (x0 == 1 ? 0 : 10), 1, 7, "spruce_door", "north", "left");
            k.set(3 + (x0 == 1 ? 0 : 10), 5, 3, lantern(true));
            k.set(3 + (x0 == 1 ? 0 : 10), 11, 3, lantern(true));
            // arrow slits: front, outer side, and up high
            int xc = x0 + 2;
            for (int[] w : new int[][]{{xc, 3, 1}, {xc, 8, 1}, {xc, 10, 1}, {x0 == 1 ? 1 : 15, 8, 4}, {x0 == 1 ? 1 : 15, 3, 3}}) {
                k.set(w[0], w[1], w[2], "glass_pane");
            }
            // tower roofs: a deck, corbels, battlements
            for (int x = x0; x <= x1; x++) for (int z = 1; z <= 7; z++) if (k.air(x, 13, z)) k.set(x, 13, z, k.pickSalt(x, 13, z, 45, "stone_bricks", 3, "andesite", 1));
            battlements(k, x0, x1, 1, 7, 12, new boolean[]{true, true, true, true});
            k.set(x0 - 1, 15, 0, lantern(false));
        }
        // doorways from the gate room into both towers' upper floors
        clear(k, 5, 6, 4, 4, 7, 8);
        clear(k, 10, 11, 4, 4, 7, 8);
        // gate block roof: a walkway between the towers with battlements at the back, and a machicolated parapet over
        // the arch at the front (corbels at 9, parapet at 10, battlements at 11)
        for (int x = 6; x <= 10; x++) {
            k.set(x, 9, 1, stairs("stone_brick_stairs", "south", "top"));
            k.set(x, 10, 1, k.pickSalt(x, 10, 1, 46, "stone_bricks", 3, "polished_andesite", 1));
            k.set(x, 11, 1, (x % 2 == 0) ? "stone_bricks" : slab("stone_brick_slab", "bottom"));
            k.set(x, 11, 7, (x % 2 == 0) ? "stone_bricks" : slab("stone_brick_slab", "bottom"));
        }
        // a hatch from the gate room up to the walkway
        for (int y = 7; y <= 10; y++) k.set(9, y, 6, st("ladder", "facing", "north"));
        k.set(8, 7, 2, "glass_pane");
        k.set(8, 8, 7, "glass_pane");
        // plinth along the tower feet, path through the gate
        for (int x = 0; x <= 16; x++) {
            for (int z = 0; z <= 8; z++) {
                boolean tower = x <= 6 || x >= 10;
                boolean edge = z == 0 || z == 8 || x == 0 || x == 16;
                if (!tower || !edge || (x >= 6 && x <= 10)) continue;
                k.set(x, 0, z, k.footStone(x, 0, z));
                String toBody = z == 0 ? "south" : z == 8 ? "north" : x == 0 ? "east" : "west";
                k.set(x, 1, z, stairs(stairsOf(k.footStone(x, 1, z)), toBody));
            }
        }
        for (int x = 7; x <= 9; x++) for (int z : new int[]{0, 1, 8}) k.set(x, 0, z, k.pathStone(x, 0, z));
        bracketLantern(k, 6, 5, 2, "north");
        bracketLantern(k, 10, 5, 2, "north");
        Medieval.vines(k, 0, 10, 3, 5);
        Medieval.vines(k, 16, 9, 5, 4);
        Medieval.vines(k, 6, 8, 1, 3);
        Medieval.bush(k, 6, 1, 0, false);
        Medieval.bush(k, 10, 1, 8, true);

        k.finish();
        d.grid = g;
        d.planCutY = 2;
        d.description = "A twin-towered gatehouse: an arched gate with a raised portcullis between two tall square "
                + "towers, a guard room and a walkway over the gate, and battlements on corbels all round.";
        d.tags("gatehouse", "gate", "tower", "castle", "wall", "medieval");
        d.difficulty = "hard";
        d.start("Aim where the middle of the gateway should be: the passage runs away from you.",
                "Build. Each tower has a door at the back and a ladder up to its roof; the guard room over the gate "
                        + "joins the towers' upper floors.");
        d.note("The portcullis (iron bars) hangs raised in its slot: carts and horses pass underneath.",
                "The walkway over the gate is reached by a ladder in the guard room.");
        return d;
    }
}

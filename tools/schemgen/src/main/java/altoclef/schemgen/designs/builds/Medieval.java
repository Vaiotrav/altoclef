package altoclef.schemgen.designs.builds;

import altoclef.schemgen.designs.Kit;

import static altoclef.schemgen.designs.Kit.*;

/**
 * Shared pieces of the library's medieval style: layered stone (rough and mossy low down, cleaner higher up), timber
 * framing with light panels, steep wooden roofs with overhangs, and small overgrown touches.
 * <p>
 * Palette, kept to things a survival player (or AltoClef) can gather: cobblestone, mossy cobblestone, stone bricks and
 * their mossy/cracked forms, andesite; spruce for frames, roofs and trim; birch planks for the light panels.
 */
public final class Medieval {
    private Medieval() {
    }

    /** Stone for a wall block at height y of a wall that runs from y0 to y1 (rough at the bottom, clean at the top). */
    public static String stone(Kit k, int x, int y, int z, int y0, int y1) {
        double t = y1 <= y0 ? 0.5 : (double) (y - y0) / (y1 - y0);
        return y == y0 ? k.footStone(x, y, z) : k.wallStone(x, y, z, 0.1 + t * 0.85);
    }

    /** A straight stone wall (both ends inclusive), layered by height. */
    public static void stoneWall(Kit k, int x0, int z0, int x1, int z1, int y0, int y1) {
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++)
            for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++)
                for (int y = y0; y <= y1; y++) k.set(x, y, z, stone(k, x, y, z, y0, y1));
    }

    /**
     * A gable roof running along x (ridge parallel to x), from x0 to x1, eaves at zN and zS at height yEave. Each step
     * in from an eave goes one block up. Returns the ridge height. The ridge is a slab when the span is even.
     */
    public static int roofAlongX(Kit k, int x0, int x1, int zN, int zS, int yEave, String wood) {
        int y = yEave;
        int a = zN, b = zS;
        while (a < b) {
            for (int x = x0; x <= x1; x++) {
                k.set(x, y, a, stairs(wood + "_stairs", "south"));
                k.set(x, y, b, stairs(wood + "_stairs", "north"));
            }
            a++;
            b--;
            y++;
        }
        if (a == b) {
            for (int x = x0; x <= x1; x++) k.set(x, y, a, slab(wood + "_slab", "bottom"));
            return y;
        }
        return y - 1;
    }

    /** Same, ridge parallel to z (slopes face east and west). */
    public static int roofAlongZ(Kit k, int z0, int z1, int xW, int xE, int yEave, String wood) {
        int y = yEave;
        int a = xW, b = xE;
        while (a < b) {
            for (int z = z0; z <= z1; z++) {
                k.set(a, y, z, stairs(wood + "_stairs", "east"));
                k.set(b, y, z, stairs(wood + "_stairs", "west"));
            }
            a++;
            b--;
            y++;
        }
        if (a == b) {
            for (int z = z0; z <= z1; z++) k.set(a, y, z, slab(wood + "_slab", "bottom"));
            return y;
        }
        return y - 1;
    }

    /**
     * Fills the triangle of a gable end at x (under a roof made by {@link #roofAlongX} with the same zN, zS, yEave),
     * from yBase up to just under the roof, with a timber frame: spruce logs on the edges and the centre line, birch
     * planks between. Blocks already set there (windows, doors) are left as they are.
     */
    public static void gableTimberX(Kit k, int x, int zN, int zS, int yBase, int yEave) {
        gableTimberX(k, x, zN, zS, yBase, yEave, true);
    }

    /**
     * As above; with {@code beam} false the bottom row is not a log beam (for gables that stand on a wall plate, which
     * already is one), so small gables do not turn out all logs.
     */
    public static void gableTimberX(Kit k, int x, int zN, int zS, int yBase, int yEave, boolean beam) {
        int mid2 = zN + zS; // twice the centre
        for (int y = yBase; ; y++) {
            int step = y - yEave + 1;               // the roof at this height covers zN+step-1 .. ; fill inside it
            int a = Math.max(zN + 1, zN + step), b = Math.min(zS - 1, zS - step);
            if (y < yEave) {
                a = zN + 1;
                b = zS - 1;
            }
            if (a > b) break;
            for (int z = a; z <= b; z++) {
                if (!k.air(x, y, z)) continue;
                boolean base = beam && y == yBase;
                boolean edge = z == a || z == b || 2 * z == mid2 || base;
                k.set(x, y, z, edge ? axis("spruce_log", base ? "z" : "y") : "birch_planks");
            }
        }
    }

    /**
     * Thickens the overhanging gable edge (at x) of a roof made by {@link #roofAlongX} with the same zN, zS, yEave:
     * upside-down stairs under each step and a plank under the ridge, so the edge reads as a solid sloping board.
     */
    public static void vergeX(Kit k, int x, int zN, int zS, int yEave, String wood) {
        int a = zN + 1, b = zS - 1, y = yEave + 1;
        while (a < b) {
            k.set(x, y - 1, a, stairs(wood + "_stairs", "north", "top"));
            k.set(x, y - 1, b, stairs(wood + "_stairs", "south", "top"));
            a++;
            b--;
            y++;
        }
        if (a == b) k.set(x, y - 1, a, wood + "_planks");
    }

    /**
     * A small gabled dormer centred on xc, on a roof made by {@link #roofAlongX}: a window in a timber face standing on
     * the wall line one block in from the eave, under its own little roof that runs back into the main slope.
     *
     * @param zEave the eave row of that slope (the roof's zN or zS)
     * @param dir   +1 for the south slope (eave at zS), -1 for the north slope (eave at zN)
     */
    public static void dormerX(Kit k, int xc, int zEave, int yEave, int dir, String wood) {
        int zFace = zEave - dir, y = yEave + 1;
        k.set(xc - 1, y, zFace, axis(wood + "_log", "y"));
        k.set(xc + 1, y, zFace, axis(wood + "_log", "y"));
        k.set(xc, y, zFace, "glass_pane");
        k.set(xc, y + 1, zFace, "birch_planks");
        k.set(xc, y + 1, zFace - dir, "air");                     // a nook behind the window
        for (int z = zEave; z != zFace - 2 * dir; z -= dir) {      // overhang, face, one row into the slope
            k.set(xc - 1, y + 1, z, stairs(wood + "_stairs", "east"));
            k.set(xc + 1, y + 1, z, stairs(wood + "_stairs", "west"));
            k.set(xc, y + 2, z, slab(wood + "_slab", "bottom"));
        }
    }

    /**
     * Same as {@link #dormerX} for a roof made by {@link #roofAlongZ}: a small gabled dormer centred on zc.
     *
     * @param xEave the eave row of that slope (the roof's xW or xE)
     * @param dir   +1 for the east slope (eave at xE), -1 for the west slope (eave at xW)
     */
    public static void dormerZ(Kit k, int zc, int xEave, int yEave, int dir, String wood) {
        int xFace = xEave - dir, y = yEave + 1;
        k.set(xFace, y, zc - 1, axis(wood + "_log", "y"));
        k.set(xFace, y, zc + 1, axis(wood + "_log", "y"));
        k.set(xFace, y, zc, "glass_pane");
        k.set(xFace, y + 1, zc, "birch_planks");
        k.set(xFace - dir, y + 1, zc, "air");
        for (int x = xEave; x != xFace - 2 * dir; x -= dir) {
            k.set(x, y + 1, zc - 1, stairs(wood + "_stairs", "south"));
            k.set(x, y + 1, zc + 1, stairs(wood + "_stairs", "north"));
            k.set(x, y + 2, zc, slab(wood + "_slab", "bottom"));
        }
    }

    /** Same as {@link #gableTimberX} for a roof made by {@link #roofAlongZ}: a timber-framed gable triangle at z. */
    public static void gableTimberZ(Kit k, int z, int xW, int xE, int yBase, int yEave) {
        gableTimberZ(k, z, xW, xE, yBase, yEave, true);
    }

    /** As above; with {@code beam} false the bottom row is not a log beam (see {@link #gableTimberX}). */
    public static void gableTimberZ(Kit k, int z, int xW, int xE, int yBase, int yEave, boolean beam) {
        int mid2 = xW + xE;
        for (int y = yBase; ; y++) {
            int step = y - yEave + 1;
            int a = Math.max(xW + 1, xW + step), b = Math.min(xE - 1, xE - step);
            if (y < yEave) {
                a = xW + 1;
                b = xE - 1;
            }
            if (a > b) break;
            for (int x = a; x <= b; x++) {
                if (!k.air(x, y, z)) continue;
                boolean base = beam && y == yBase;
                boolean edge = x == a || x == b || 2 * x == mid2 || base;
                k.set(x, y, z, edge ? axis("spruce_log", base ? "x" : "y") : "birch_planks");
            }
        }
    }

    /**
     * A timber-framed wall panel in the plane z (x0..x1, y0..y1): spruce posts at the given x, birch planks between.
     * Blocks already set (windows, doors) are left alone.
     */
    public static void timberX(Kit k, int z, int x0, int x1, int y0, int y1, int... posts) {
        for (int x = x0; x <= x1; x++) {
            boolean post = false;
            for (int p : posts) post |= p == x;
            for (int y = y0; y <= y1; y++) if (k.air(x, y, z)) k.set(x, y, z, post ? axis("spruce_log", "y") : "birch_planks");
        }
    }

    /** Same as {@link #timberX} in the plane x (z0..z1). */
    public static void timberZ(Kit k, int x, int z0, int z1, int y0, int y1, int... posts) {
        for (int z = z0; z <= z1; z++) {
            boolean post = false;
            for (int p : posts) post |= p == z;
            for (int y = y0; y <= y1; y++) if (k.air(x, y, z)) k.set(x, y, z, post ? axis("spruce_log", "y") : "birch_planks");
        }
    }

    /**
     * Fills the gable triangle at z (under a roof made by {@link #roofAlongZ} with the same xW, xE, yEave) with layered
     * stone from yBase up, leaving blocks already set (windows) alone. yWall0/yWall1 set the stone layering.
     */
    public static void gableStoneZ(Kit k, int z, int xW, int xE, int yBase, int yEave, int yWall0, int yWall1) {
        for (int y = yBase; ; y++) {
            int step = y - yEave + 1;
            int a = y < yEave ? xW + 1 : Math.max(xW + 1, xW + step), b = y < yEave ? xE - 1 : Math.min(xE - 1, xE - step);
            if (a > b) break;
            for (int x = a; x <= b; x++) if (k.air(x, y, z)) k.set(x, y, z, stone(k, x, y, z, yWall0, yWall1));
        }
    }

    /** Same as {@link #gableStoneZ} for a roof made by {@link #roofAlongX}: a layered stone gable triangle at x. */
    public static void gableStoneX(Kit k, int x, int zN, int zS, int yBase, int yEave, int yWall0, int yWall1) {
        for (int y = yBase; ; y++) {
            int step = y - yEave + 1;
            int a = y < yEave ? zN + 1 : Math.max(zN + 1, zN + step), b = y < yEave ? zS - 1 : Math.min(zS - 1, zS - step);
            if (a > b) break;
            for (int z = a; z <= b; z++) if (k.air(x, y, z)) k.set(x, y, z, stone(k, x, y, z, yWall0, yWall1));
        }
    }

    /** Same as {@link #vergeX} for a roof made by {@link #roofAlongZ}: thickens its gable edge at z. */
    public static void vergeZ(Kit k, int z, int xW, int xE, int yEave, String wood) {
        int a = xW + 1, b = xE - 1, y = yEave + 1;
        while (a < b) {
            k.set(a, y - 1, z, stairs(wood + "_stairs", "west", "top"));
            k.set(b, y - 1, z, stairs(wood + "_stairs", "east", "top"));
            a++;
            b--;
            y++;
        }
        if (a == b) k.set(a, y - 1, z, wood + "_planks");
    }

    /**
     * A stepped buttress against a wall: solid stone from y0 to yTop, then a stair sloping down away from the wall.
     * (x, z) is the buttress column, toWall the direction of the wall it leans on.
     */
    public static void buttress(Kit k, int x, int z, int y0, int yTop, String toWall) {
        for (int y = y0; y <= yTop; y++) k.set(x, y, z, y == y0 ? k.footStone(x, y, z) : stone(k, x, y, z, y0, yTop + 3));
        k.set(x, yTop + 1, z, stairs(stairsOf(stone(k, x, yTop + 1, z, y0, yTop + 3)), toWall));
    }

    /** A strand of vines hanging from (x, y, z) down, on the face of the block behind it. */
    public static void vines(Kit k, int x, int y, int z, int len) {
        k.vineStrand(x, y, z, len);
    }

    /** A small bush of persistent leaves (1 or 2 blocks). */
    public static void bush(Kit k, int x, int y, int z, boolean tall) {
        if (k.air(x, y, z)) k.set(x, y, z, leaves("oak_leaves"));
        if (tall && k.air(x, y + 1, z)) k.set(x, y + 1, z, leaves("oak_leaves"));
    }
}

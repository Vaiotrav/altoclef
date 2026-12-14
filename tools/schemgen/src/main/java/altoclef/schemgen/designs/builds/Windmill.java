package altoclef.schemgen.designs.builds;

import altoclef.schemgen.core.BlockRegistry;
import altoclef.schemgen.core.Design;
import altoclef.schemgen.core.Grid;
import altoclef.schemgen.designs.Kit;

import static altoclef.schemgen.designs.Kit.*;

/**
 * Stage windmill: an eight-sided stone tower on a sloped plinth, a wooden gallery (the "stage") on brackets halfway up,
 * a narrower upper tower, a timber cap with a gable roof, and four cloth sails on an axle out of the cap's front. The
 * stage sits at the height of the sail tips, as on real stage mills, where the miller stands to set the cloth.
 * <p>
 * Inside: a grindstone as the millstone, sacks (hay) and barrels, one ladder from the ground floor through the upper
 * room to the cap, and a door from the upper room out onto the stage.
 * <p>
 * Front = north (z = 0): the sails, then the door. Tower centre x 6, z 7.
 */
public final class Windmill {
    private Windmill() {
    }

    static final int CX = 6, CZ = 7, ARM = 6;
    /** Last layer of the lower tower, the stage floor, last layer of the upper tower, the cap floor, the axle. */
    static final int LOW = 6, STAGE = 7, UP = 13, CAP = 14, HUB_Y = 15;

    /** An octagon of "radius" r: a square of half-width r with its corners cut. */
    static boolean oct(int dx, int dz, int r) {
        int ax = Math.abs(dx), az = Math.abs(dz);
        return Math.max(ax, az) <= r && ax + az <= r + r / 2;
    }

    /** The stage: an octagon reaching two blocks out from the lower tower. */
    static boolean stage(int dx, int dz) {
        int ax = Math.abs(dx), az = Math.abs(dz);
        return Math.max(ax, az) <= 6 && ax + az <= 9;
    }

    public static Design build(BlockRegistry reg) {
        Design d = new Design("windmill", "Windmill", "build");
        Grid g = new Grid(reg, 13, 22, 14);
        Kit k = new Kit(g, d.id);

        for (int x = 0; x < 13; x++) {
            for (int z = 0; z < 14; z++) {
                int dx = x - CX, dz = z - CZ;
                boolean r2 = oct(dx, dz, 2), r3 = oct(dx, dz, 3), r4 = oct(dx, dz, 4);
                // ground floor and the foot of the wall
                if (r4) k.set(x, 0, z, r3 ? "spruce_planks" : k.footStone(x, 0, z));
                // lower tower: one block thick on the flat sides, thicker at the corners
                if (r4 && !r3) for (int y = 1; y <= LOW; y++) k.set(x, y, z, Medieval.stone(k, x, y, z, 0, UP + 1));
                // the stage floor: planks out to the rail, a light stone course on top of the lower wall
                if (stage(dx, dz)) {
                    String f = r2 ? "spruce_planks"
                            : r4 ? k.pickSalt(x, STAGE, z, 51, "stone_bricks", 3, "polished_andesite", 2, "smooth_stone", 1)
                            : "spruce_planks";
                    k.set(x, STAGE, z, f);
                    if (edgeOfStage(dx, dz)) k.set(x, STAGE + 1, z, "spruce_fence");
                }
                // upper tower
                if (r3 && !r2) for (int y = STAGE + 1; y <= UP; y++) k.set(x, y, z, Medieval.stone(k, x, y, z, 0, UP + 1));
            }
        }
        // sloped plinth round the foot, and brackets under the stage
        for (int x = 0; x < 13; x++) {
            for (int z = 0; z < 14; z++) {
                int dx = x - CX, dz = z - CZ;
                if (oct(dx, dz, 4)) continue;
                String toWall = null;
                if (oct(dx, dz + 1, 4) && dz < 0) toWall = "south";
                else if (oct(dx, dz - 1, 4) && dz > 0) toWall = "north";
                else if (oct(dx + 1, dz, 4) && dx < 0) toWall = "east";
                else if (oct(dx - 1, dz, 4) && dx > 0) toWall = "west";
                if (toWall == null) continue;
                k.set(x, 0, z, stairs(stairsOf(k.footStone(x, 0, z)), toWall));
                boolean ns = toWall.equals("south") || toWall.equals("north");
                int along = ns ? dx : dz;
                if (Math.abs(along) <= 2 && along % 2 == 0) k.set(x, LOW, z, stairs("spruce_stairs", toWall, "top"));
            }
        }

        // the cap: a floor of beams on the tower top, and a pointed roof that overhangs it all round
        for (int x = 3; x <= 9; x++) {
            for (int z = 4; z <= 10; z++) {
                boolean rimX = z == 4 || z == 10, rimZ = x == 3 || x == 9;
                k.set(x, CAP, z, rimX ? axis("spruce_log", "x") : rimZ ? axis("spruce_log", "z") : "spruce_planks");
            }
        }
        int top = pyramid(k, CAP, 2, 10, 3, 11, "spruce");
        k.set(CX, top + 1, CZ, "spruce_fence");
        k.set(CX, top + 2, CZ, "lightning_rod");

        // the axle out of the front of the cap, and the sails on it
        for (int z = 0; z <= 5; z++) k.set(CX, HUB_Y, z, axis("stripped_spruce_log", "z"));
        sails(k, 0);

        // door with a carved lintel; windows
        k.door(CX, 1, CZ - 4, "spruce_door", "south", "left");
        k.set(CX, 3, CZ - 4, "chiseled_stone_bricks");
        for (int[] w : new int[][]{{2, 3, 7}, {10, 4, 6}, {7, 3, 11}, {9, 10, 7}, {6, 10, 4}, {3, 11, 7}}) {
            k.set(w[0], w[1], w[2], "glass_pane");
        }
        // one ladder from the ground floor to the cap: against a pillar below, the upper back wall above
        for (int y = 1; y <= LOW; y++) k.set(CX, y, CZ + 3, Medieval.stone(k, CX, y, CZ + 3, 0, UP + 1));
        for (int y = 1; y <= CAP; y++) k.set(CX, y, CZ + 2, facing("ladder", "north"));
        // door from the upper room onto the stage, lanterns
        k.door(CX - 3, STAGE + 1, CZ, "spruce_door", "west", "left");
        k.set(CX, STAGE - 1, CZ, lantern(true));
        k.set(CX, CAP - 1, CZ, lantern(true));
        k.set(0, STAGE + 2, CZ, lantern(false));
        k.set(12, STAGE + 2, CZ, lantern(false));

        // the mill floor: grindstone as the millstone, sacks of grain (hay) and barrels
        k.set(CX, 1, CZ, st("grindstone", "face", "floor", "facing", "north"));
        k.set(4, 1, 6, axis("hay_block", "y"));
        k.set(4, 1, 7, axis("hay_block", "z"));
        k.set(4, 2, 7, axis("hay_block", "y"));
        k.set(8, 1, 8, st("barrel", "facing", "up"));
        k.set(8, 1, 6, st("barrel", "facing", "up"));
        // up in the stage room: more sacks
        k.set(4, STAGE + 1, 8, axis("hay_block", "y"));
        k.set(8, STAGE + 1, 6, st("barrel", "facing", "up"));
        // sacks waiting outside the door
        k.set(8, 0, 1, axis("hay_block", "x"));
        k.set(9, 0, 1, axis("hay_block", "x"));
        k.set(8, 1, 1, axis("hay_block", "y"));
        k.set(3, 0, 1, st("barrel", "facing", "up"));

        // a little green
        Medieval.vines(k, 1, LOW, 6, 3);
        Medieval.vines(k, 11, LOW, 8, 4);
        Medieval.vines(k, 2, UP, 8, 3);
        Medieval.bush(k, 1, 0, 4, false);
        Medieval.bush(k, 11, 0, 10, true);
        Medieval.bush(k, 3, 0, 12, false);
        for (int[] f : new int[][]{{4, 1, 0}, {9, 2, 1}, {1, 10, 2}, {10, 12, 3}}) {
            if (!k.air(f[0], 0, f[1])) continue;
            k.set(f[0], 0, f[1], "dirt");
            k.set(f[0], 1, f[1], switch (f[2]) {
                case 0 -> "poppy";
                case 1 -> "dandelion";
                case 2 -> "azure_bluet";
                default -> "oxeye_daisy";
            });
        }

        k.finish();
        d.grid = g;
        d.planCutY = 2;
        d.description = "A stone windmill with a wooden stage halfway up, a timber cap and four white sails. Inside are a "
                + "millstone, sacks and barrels, and a ladder up to the stage door and into the cap.";
        d.tags("windmill", "mill", "village", "landmark", "medieval");
        d.difficulty = "medium";
        d.start("Aim at the ground where the sails should stand: the windmill goes away from you, sails and door facing you.",
                "Build. The sails are white wool, so AltoClef will shear or hunt a few sheep first.");
        d.note("The sails are made of wool on fence frames: they look the part but do not turn.",
                "Climb the ladder inside: halfway up a door opens onto the stage; at the top you come out in the cap.",
                "The lightning rod on the cap keeps lightning from setting the wood and the wool on fire. It takes three "
                        + "copper ingots.");
        return d;
    }

    /**
     * A pointed roof of stairs over x0..x1, z0..z1 (both spans the same length), one ring smaller per layer, a plank at
     * the top. Returns the height of that plank.
     */
    static int pyramid(Kit k, int y, int x0, int x1, int z0, int z1, String wood) {
        while (x0 < x1) {
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    if (x != x0 && x != x1 && z != z0 && z != z1) continue;
                    String f = z == z0 ? "south" : z == z1 ? "north" : x == x0 ? "east" : "west";
                    k.set(x, y, z, stairs(wood + "_stairs", f));
                }
            }
            x0++;
            x1--;
            z0++;
            z1--;
            y++;
        }
        k.set(x0, y, z0, wood + "_planks");
        return y;
    }

    /** True for stage cells next to the outside (counting corners), where the rail goes. */
    static boolean edgeOfStage(int dx, int dz) {
        for (int ox = -1; ox <= 1; ox++) for (int oz = -1; oz <= 1; oz++) if (!stage(dx + ox, dz + oz)) return true;
        return false;
    }

    /**
     * Four sails on the hub at (CX, HUB_Y, z): a fence spar each, two rows of cloth on the side it turns toward and a
     * fence edge on the outside, so from the front they make a pinwheel.
     */
    static void sails(Kit k, int z) {
        for (int i = 1; i <= ARM; i++) {
            k.set(CX, HUB_Y + i, z, "spruce_fence");          // up
            k.set(CX + i, HUB_Y, z, "spruce_fence");          // left (seen from the front)
            k.set(CX, HUB_Y - i, z, "spruce_fence");          // down
            k.set(CX - i, HUB_Y, z, "spruce_fence");          // right
            if (i < 2) continue;
            for (int w = 1; w <= 2; w++) {
                k.set(CX + w, HUB_Y + i, z, "white_wool");
                k.set(CX + i, HUB_Y - w, z, "white_wool");
                k.set(CX - w, HUB_Y - i, z, "white_wool");
                k.set(CX - i, HUB_Y + w, z, "white_wool");
            }
            k.set(CX + 3, HUB_Y + i, z, "spruce_fence");
            k.set(CX + i, HUB_Y - 3, z, "spruce_fence");
            k.set(CX - 3, HUB_Y - i, z, "spruce_fence");
            k.set(CX - i, HUB_Y + 3, z, "spruce_fence");
        }
        k.set(CX, HUB_Y, z, axis("spruce_log", "z"));
    }
}

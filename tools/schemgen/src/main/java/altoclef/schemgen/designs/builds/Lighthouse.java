package altoclef.schemgen.designs.builds;

import altoclef.schemgen.core.BlockRegistry;
import altoclef.schemgen.core.Design;
import altoclef.schemgen.core.Grid;
import altoclef.schemgen.designs.Kit;

import static altoclef.schemgen.designs.Kit.*;

/**
 * Lighthouse: an eight-sided stone tower on a rocky, sloped base, with bands of stone at its two floors, a gallery
 * with a stone parapet on corbels, and a glass lantern room under an eight-sided roof. A ladder inside runs from the
 * door to a hatch in the gallery floor. Front = north (z = 0), door in the middle of it.
 */
public final class Lighthouse {
    private Lighthouse() {
    }

    private static final int C = 4;            // centre column
    private static final int SHAFT_TOP = 18;   // last layer of the tower's stone shaft
    private static final int GALLERY = SHAFT_TOP + 1;

    /** Inside an eight-sided shape of radius r around the centre. */
    static boolean oct(int dx, int dz, int r) {
        int ax = Math.abs(dx), az = Math.abs(dz);
        return Math.max(ax, az) <= r && ax + az <= r + r / 2;
    }

    /** The way a cell at (dx, dz) from the centre looks toward the centre. */
    static String toCentre(int dx, int dz) {
        if (Math.abs(dz) >= Math.abs(dx)) return dz < 0 ? "south" : "north";
        return dx < 0 ? "east" : "west";
    }

    public static Design build(BlockRegistry reg) {
        Design d = new Design("lighthouse", "Lighthouse", "build");
        Grid g = new Grid(reg, 9, 27, 9);
        Kit k = new Kit(g, d.id);

        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                int x = C + dx, z = C + dz;
                if (!oct(dx, dz, 4)) continue;
                // rocky base and a sloped skirt around the tower
                k.set(x, 0, z, oct(dx, dz, 2) ? "spruce_planks" : k.footStone(x, 0, z));
                if (!oct(dx, dz, 3)) k.set(x, 1, z, stairs(stairsOf(k.footStone(x, 1, z)), toCentre(dx, dz)));
                // the shaft
                if (oct(dx, dz, 3) && !oct(dx, dz, 2)) {
                    for (int y = 1; y <= SHAFT_TOP; y++) k.set(x, y, z, Medieval.stone(k, x, y, z, 0, SHAFT_TOP + 2));
                }
                // light stone bands at the two floors, corbels under the gallery
                if (oct(dx, dz, 3) && !oct(dx, dz, 2)) {
                    for (int y : new int[]{8, 14}) {
                        k.set(x, y, z, k.pickSalt(x, y, z, 11, "smooth_stone", 5, "polished_andesite", 1));
                    }
                }
                if (!oct(dx, dz, 3)) {
                    k.set(x, SHAFT_TOP, z, stairs(stairsOf(k.wallStone(x, SHAFT_TOP, z, 1)), toCentre(dx, dz), "top"));
                }
                // floors inside
                if (oct(dx, dz, 2)) {
                    k.set(x, 8, z, "spruce_planks");
                    k.set(x, 14, z, "spruce_planks");
                }
                // gallery floor and parapet
                k.set(x, GALLERY, z, oct(dx, dz, 2) ? "spruce_planks" : k.pickSalt(x, GALLERY, z, 5, "stone_bricks", 3,
                        "polished_andesite", 2, "cracked_stone_bricks", 1));
                if (!oct(dx, dz, 3)) k.set(x, GALLERY + 1, z, "stone_brick_wall");
                // lantern room walls: glass all round
                if (oct(dx, dz, 2) && Math.max(Math.abs(dx), Math.abs(dz)) == 2) {
                    for (int y = GALLERY + 1; y <= GALLERY + 3; y++) k.set(x, y, z, "glass_pane");
                }
                // roof: an eaves ring, then smaller rings
                int ry = GALLERY + 4;
                if (oct(dx, dz, 3) && !oct(dx, dz, 2)) k.set(x, ry, z, stairs("spruce_stairs", toCentre(dx, dz)));
                if (oct(dx, dz, 2)) k.set(x, ry, z, "spruce_planks");
                if (oct(dx, dz, 2) && Math.max(Math.abs(dx), Math.abs(dz)) == 2) k.set(x, ry + 1, z, stairs("spruce_stairs", toCentre(dx, dz)));
                if (Math.max(Math.abs(dx), Math.abs(dz)) <= 1) {
                    k.set(x, ry + 1, z, "spruce_planks");
                    k.set(x, ry + 2, z, dx == 0 && dz == 0 ? "spruce_planks" : stairs("spruce_stairs", toCentre(dx, dz)));
                }
            }
        }
        k.set(C, GALLERY + 7, C, "spruce_fence");

        // door with a step, windows up the tower
        k.set(C, 1, 0, "air");
        k.set(C, 0, 0, k.pathStone(C, 0, 0));
        k.door(C, 1, 1, "spruce_door", "south", "left");
        k.set(C, 3, 1, "chiseled_stone_bricks");
        k.set(C, 5, 1, "glass_pane");
        k.set(7, 6, C, "glass_pane");
        k.set(1, 11, C, "glass_pane");
        k.set(C, 12, 1, "glass_pane");
        k.set(7, 16, C, "glass_pane");
        k.set(1, 17, C, "glass_pane");
        // ladder up the back wall, through both floors, to a hatch in the gallery floor
        for (int y = 1; y <= SHAFT_TOP; y++) k.set(C, y, 6, facing("ladder", "north"));
        k.set(C, GALLERY, 6, trapdoor("spruce_trapdoor", "north", "top", false));
        k.set(C, GALLERY + 1, 6, "air");                       // way in from the hatch
        k.set(C, GALLERY + 2, 6, "air");
        // the light: a lantern on a post in the middle and four hanging from the ceiling
        k.set(C, GALLERY + 1, C, axis("stripped_spruce_log", "y"));
        k.set(C, GALLERY + 2, C, lantern(false));
        for (int dx : new int[]{-1, 1}) for (int dz : new int[]{-1, 1}) k.set(C + dx, GALLERY + 3, C + dz, lantern(true));
        // lanterns inside the tower at each floor
        k.set(C, 7, C, lantern(true));
        k.set(C, 13, C, lantern(true));

        // overgrown base
        Medieval.vines(k, 1, 5, 2, 3);
        Medieval.vines(k, 7, 4, 6, 2);
        Medieval.vines(k, 2, 3, 7, 2);
        for (int[] b : new int[][]{{0, 0}, {8, 1}, {1, 8}}) {
            if (k.air(b[0], 0, b[1])) k.set(b[0], 0, b[1], "dirt");
            if (k.air(b[0], 1, b[1])) k.set(b[0], 1, b[1], leaves("oak_leaves"));
        }

        k.finish();
        d.grid = g;
        d.planCutY = 2;
        d.description = "A tall stone lighthouse with a glass lantern room and a gallery to walk around. A ladder inside "
                + "climbs past two floors to a hatch in the gallery floor.";
        d.tags("lighthouse", "tower", "coast", "light", "medieval");
        d.difficulty = "medium";
        d.note("Build it on a headland or at the end of the dock; the lanterns show from far away at night.",
                "Climb the ladder inside and open the hatch above you to get onto the gallery.");
        return d;
    }
}

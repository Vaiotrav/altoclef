package altoclef.schemgen.designs.builds;

import altoclef.schemgen.core.BlockRegistry;
import altoclef.schemgen.core.Design;
import altoclef.schemgen.core.Grid;
import altoclef.schemgen.designs.Kit;

import static altoclef.schemgen.designs.Kit.*;

/**
 * Small chapel: a stone nave with buttresses between tall windows, a steep spruce roof, a cross-shaped window in the
 * front gable and a little bell cote on top of it (with a lantern; hang a bell there if you have one). Inside: pews
 * on both sides of an aisle, an altar with a lantern, tie beams with hanging lanterns.
 * <p>
 * Front = north (z = 0). Walls at x 1 and 7, z 1 (front) and 11 (back); nave x 2..6, z 2..10.
 */
public final class Chapel {
    private Chapel() {
    }

    private static final int WALL_TOP = 5, EAVE = 6;

    public static Design build(BlockRegistry reg) {
        Design d = new Design("chapel", "Small Chapel", "build");
        Grid g = new Grid(reg, 9, 14, 13);
        Kit k = new Kit(g, d.id);

        // floor: stone bricks with an andesite aisle down the middle
        for (int x = 1; x <= 7; x++) {
            for (int z = 1; z <= 11; z++) {
                boolean wall = x == 1 || x == 7 || z == 1 || z == 11;
                k.set(x, 0, z, wall ? k.footStone(x, 0, z) : x == 4 ? "polished_andesite"
                        : k.pickSalt(x, 0, z, 3, "stone_bricks", 4, "cracked_stone_bricks", 1, "mossy_stone_bricks", 1));
            }
        }
        // the walls, layered from rough to clean
        Medieval.stoneWall(k, 1, 1, 7, 1, 1, WALL_TOP);
        Medieval.stoneWall(k, 1, 11, 7, 11, 1, WALL_TOP);
        Medieval.stoneWall(k, 1, 2, 1, 10, 1, WALL_TOP);
        Medieval.stoneWall(k, 7, 2, 7, 10, 1, WALL_TOP);
        // tall windows in the side bays, one in the back wall
        for (int z : new int[]{5, 9}) {
            for (int y = 2; y <= 4; y++) {
                k.set(1, y, z, "glass_pane");
                k.set(7, y, z, "glass_pane");
            }
        }
        for (int y = 2; y <= 4; y++) k.set(4, y, 11, "glass_pane");

        // front: an arched doorway with the door set back one block
        for (int x = 3; x <= 5; x++) for (int y = 1; y <= 2; y++) k.set(x, y, 1, "air");
        k.set(4, 3, 1, "air");
        k.set(3, 3, 1, stairs("stone_brick_stairs", "east", "top"));
        k.set(5, 3, 1, stairs("stone_brick_stairs", "west", "top"));
        k.set(4, 4, 1, "chiseled_stone_bricks");
        for (int y = 1; y <= 2; y++) {
            k.set(3, y, 2, Medieval.stone(k, 3, y, 2, 0, WALL_TOP));
            k.set(5, y, 2, Medieval.stone(k, 5, y, 2, 0, WALL_TOP));
        }
        for (int x = 3; x <= 5; x++) k.set(x, 3, 2, Medieval.stone(k, x, 3, 2, 0, WALL_TOP));
        k.door(4, 1, 2, "spruce_door", "south", "left");
        for (int x = 3; x <= 5; x++) k.set(x, 0, 0, k.pathStone(x, 0, 0));
        k.set(4, 0, 1, "polished_andesite");

        // wall plates, tie beams, roof and gables
        for (int z = 1; z <= 11; z++) {
            k.set(1, EAVE, z, axis("spruce_log", "z"));
            k.set(7, EAVE, z, axis("spruce_log", "z"));
        }
        for (int z : new int[]{3, 7}) {
            for (int x = 2; x <= 6; x++) k.set(x, EAVE, z, axis("spruce_log", "x"));
            k.set(4, EAVE - 1, z, lantern(true));
        }
        // cross-shaped window in the front gable (set before the gable is filled so it stays)
        k.set(4, 7, 1, "glass_pane");
        k.set(3, 7, 1, "glass_pane");
        k.set(5, 7, 1, "glass_pane");
        k.set(4, 6, 1, "glass_pane");
        k.set(4, 8, 1, "glass_pane");
        Medieval.roofAlongZ(k, 0, 12, 0, 8, EAVE, "spruce");
        Medieval.gableStoneZ(k, 1, 0, 8, EAVE, EAVE, 0, 10);
        Medieval.gableStoneZ(k, 11, 0, 8, EAVE, EAVE, 0, 10);
        Medieval.vergeZ(k, 0, 0, 8, EAVE, "spruce");
        Medieval.vergeZ(k, 12, 0, 8, EAVE, "spruce");

        // bell cote on the front gable
        k.set(4, 10, 1, "stone_bricks");
        for (int y = 10; y <= 11; y++) {
            k.set(3, y, 1, Medieval.stone(k, 3, y, 1, 0, 11));
            k.set(5, y, 1, Medieval.stone(k, 5, y, 1, 0, 11));
        }
        k.set(3, 12, 1, stairs("stone_brick_stairs", "east"));
        k.set(5, 12, 1, stairs("stone_brick_stairs", "west"));
        k.set(4, 12, 1, "stone_bricks");
        k.set(4, 13, 1, "stone_brick_wall");
        k.set(4, 11, 1, lantern(true));

        // buttresses: two on each long side between the windows, and on the four corners
        for (int z : new int[]{3, 7}) {
            Medieval.buttress(k, 0, z, 0, 3, "east");
            Medieval.buttress(k, 8, z, 0, 3, "west");
        }
        for (int x : new int[]{1, 7}) {
            Medieval.buttress(k, x, 0, 0, 3, "south");
            Medieval.buttress(k, x, 12, 0, 3, "north");
        }

        // inside: pews facing the altar, an altar with a lantern, a lectern
        for (int z : new int[]{4, 5, 7, 8}) {
            for (int x : new int[]{2, 3, 5, 6}) k.set(x, 1, z, stairs("spruce_stairs", "north"));
        }
        k.set(3, 1, 10, "polished_andesite");
        k.set(4, 1, 10, "chiseled_stone_bricks");
        k.set(5, 1, 10, "polished_andesite");
        k.set(4, 2, 10, lantern(false));
        k.set(4, 1, 9, st("lectern", "facing", "north"));

        // overgrown touches
        Medieval.vines(k, 0, 5, 1, 3);
        Medieval.vines(k, 8, 4, 10, 3);
        Medieval.vines(k, 2, 5, 12, 2);
        Medieval.bush(k, 0, 0, 5, true);
        Medieval.bush(k, 8, 0, 9, false);
        for (int[] f : new int[][]{{2, 0, 0}, {6, 0, 1}, {0, 10, 2}, {8, 2, 3}}) {
            if (!k.air(f[0], 0, f[1])) continue;
            k.set(f[0], 0, f[1], "dirt");
            k.set(f[0], 1, f[1], switch (f[2]) {
                case 0 -> "poppy";
                case 1 -> "oxeye_daisy";
                case 2 -> "cornflower";
                default -> "dandelion";
            });
        }

        k.finish();
        d.grid = g;
        d.planCutY = 2;
        d.description = "A small stone chapel with buttresses, tall windows, a steep roof and a bell cote. Inside are "
                + "pews on both sides of an aisle and an altar lit by lanterns.";
        d.tags("chapel", "church", "village", "medieval");
        d.difficulty = "medium";
        d.note("The bell cote holds a lantern. If you find a bell in a village, hang it there instead.");
        return d;
    }
}

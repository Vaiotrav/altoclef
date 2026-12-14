package altoclef.schemgen.designs.utility;

import altoclef.schemgen.core.BlockRegistry;
import altoclef.schemgen.core.Design;
import altoclef.schemgen.core.Grid;
import altoclef.schemgen.designs.Kit;
import altoclef.schemgen.designs.builds.Medieval;

import static altoclef.schemgen.designs.Kit.*;

/**
 * Storage halls for AltoClef's depot: bays of double chests, two high, each bay with a sign on top, in a stone hall
 * with a timber-framed gable roof. Every chest is within 8 blocks of the middle of the floor, so {@code @depot set}
 * (radius 8) standing there finds them all.
 * <p>
 * The signs stand exactly where {@code @depot sort} puts its labels: on the top chest of each stack, above the half
 * that names the double chest (the game's "left" half). Blank signs count as the depot's own, so the sort writes the
 * section names on them. Bays are kept apart by log posts, because two loose chests next to each other can join the
 * wrong neighbour while they are being placed.
 * <p>
 * Front = north (z = 0): the double door is in the front wall.
 */
public final class StorageHall {
    private StorageHall() {
    }

    /** Sign rotation that faces the given way (0 = south, 4 = west, 8 = north, 12 = east). */
    static String rotationFacing(String dir) {
        return switch (dir) {
            case "south" -> "0";
            case "west" -> "4";
            case "north" -> "8";
            default -> "12";
        };
    }

    /**
     * One bay: a double chest two high whose fronts face {@code facing}, with a blank sign on top. (x0, z0) is the bay's
     * first cell (lowest x for chests facing north/south, lowest z for east/west).
     */
    static void bay(Kit k, int x0, int z0, String facing) {
        boolean alongX = facing.equals("north") || facing.equals("south");
        int x1 = alongX ? x0 + 1 : x0, z1 = alongX ? z0 : z0 + 1;
        // the "left" half is the one whose partner lies clockwise of the way the chest faces
        boolean firstIsLeft = facing.equals("north") || facing.equals("east");
        int lx = firstIsLeft ? x0 : x1, lz = firstIsLeft ? z0 : z1;
        int rx = firstIsLeft ? x1 : x0, rz = firstIsLeft ? z1 : z0;
        for (int y = 1; y <= 2; y++) {
            k.set(lx, y, lz, st("chest", "facing", facing, "type", "left"));
            k.set(rx, y, rz, st("chest", "facing", facing, "type", "right"));
        }
        k.set(lx, 3, lz, st("spruce_sign", "rotation", rotationFacing(facing)));
    }

    static void post(Kit k, int x, int z, int yTop) {
        for (int y = 1; y <= yTop; y++) k.set(x, y, z, axis("spruce_log", "y"));
    }

    /** Floor, walls, top plates, roof and gables of a hall with walls at x0/x1 and z0/z1. Returns the ridge height. */
    static void shell(Kit k, int x0, int x1, int z0, int z1, int wallTop, int doorX) {
        // floor: spruce planks inside, a stone foot under the walls
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                boolean wall = x == x0 || x == x1 || z == z0 || z == z1;
                k.set(x, 0, z, wall ? k.footStone(x, 0, z) : "spruce_planks");
            }
        }
        Medieval.stoneWall(k, x0, z0, x1, z0, 1, wallTop);
        Medieval.stoneWall(k, x0, z1, x1, z1, 1, wallTop);
        Medieval.stoneWall(k, x0, z0 + 1, x0, z1 - 1, 1, wallTop);
        Medieval.stoneWall(k, x1, z0 + 1, x1, z1 - 1, 1, wallTop);
        // log plates on top of the walls
        int yp = wallTop + 1;
        for (int x = x0; x <= x1; x++) {
            k.set(x, yp, z0, axis("spruce_log", "x"));
            k.set(x, yp, z1, axis("spruce_log", "x"));
        }
        for (int z = z0 + 1; z < z1; z++) {
            k.set(x0, yp, z, axis("spruce_log", "z"));
            k.set(x1, yp, z, axis("spruce_log", "z"));
        }
        // roof along x with an overhang all round, timber gables at the ends
        Medieval.roofAlongX(k, x0 - 1, x1 + 1, z0 - 1, z1 + 1, yp, "spruce");
        Medieval.gableStoneX(k, x0, z0 - 1, z1 + 1, yp + 1, yp, 1, yp + 4);
        Medieval.gableStoneX(k, x1, z0 - 1, z1 + 1, yp + 1, yp, 1, yp + 4);
        Medieval.vergeX(k, x0 - 1, z0 - 1, z1 + 1, yp, "spruce");
        Medieval.vergeX(k, x1 + 1, z0 - 1, z1 + 1, yp, "spruce");
        // double door with a little hood on brackets
        k.door(doorX, 1, z0, "spruce_door", "south", "right");
        k.door(doorX + 1, 1, z0, "spruce_door", "south", "left");
        k.set(doorX, 3, z0, "chiseled_stone_bricks");
        k.set(doorX + 1, 3, z0, "chiseled_stone_bricks");
        for (int x = doorX - 1; x <= doorX + 2; x++) k.set(x, 4, z0 - 1, stairs("spruce_stairs", "south"));
        k.set(doorX - 1, 3, z0 - 1, stairs("spruce_stairs", "south", "top"));
        k.set(doorX + 2, 3, z0 - 1, stairs("spruce_stairs", "south", "top"));
    }

    // ------------------------------------------------------------------------------------------------ small

    public static Design small(BlockRegistry reg) {
        Design d = new Design("storage-hall-small", "Storage Hall (small)", "utility");
        Grid g = new Grid(reg, 12, 10, 9);
        Kit k = new Kit(g, d.id);
        // walls x 1..10, z 1..7; inside x 2..9, z 2..6
        shell(k, 1, 10, 1, 7, 4, 5);

        // back wall: three bays facing the door, posts between them
        bay(k, 2, 6, "north");
        bay(k, 5, 6, "north");
        bay(k, 8, 6, "north");
        post(k, 4, 6, 4);
        post(k, 7, 6, 4);
        // one bay on each side wall, a post where it meets the back row
        bay(k, 2, 3, "east");
        bay(k, 9, 3, "west");
        post(k, 2, 5, 4);
        post(k, 9, 5, 4);
        // a crafting corner by the door
        k.set(2, 1, 2, "crafting_table");
        k.set(9, 1, 2, st("furnace", "facing", "west", "lit", "false"));

        // a beam across the middle with lanterns, high windows, gable windows
        for (int x = 2; x <= 9; x++) k.set(x, 5, 4, axis("spruce_log", "x"));
        k.set(3, 4, 4, lantern(true));
        k.set(8, 4, 4, lantern(true));
        for (int x : new int[]{3, 8}) {
            k.set(x, 3, 1, "glass_pane");
            k.set(x, 2, 0, stairs("stone_brick_stairs", "south", "top"));      // sill
        }
        k.set(1, 7, 4, "glass_pane");
        k.set(10, 7, 4, "glass_pane");
        Medieval.dormerX(k, 3, 0, 5, -1, "spruce");
        Medieval.dormerX(k, 8, 0, 5, -1, "spruce");

        // outside: buttresses at the corners of the gable ends, a cobbled step, a little green
        Medieval.buttress(k, 0, 2, 0, 2, "east");
        Medieval.buttress(k, 0, 6, 0, 2, "east");
        Medieval.buttress(k, 11, 2, 0, 2, "west");
        Medieval.buttress(k, 11, 6, 0, 2, "west");
        for (int x = 3; x <= 8; x++) if (x >= 4 && x <= 7 || k.rnd(x, 0, 0, 4) < 0.6) k.set(x, 0, 0, k.pathStone(x, 0, 0));
        k.set(2, 0, 0, "dirt");
        k.set(2, 1, 0, "poppy");
        k.set(9, 0, 0, "dirt");
        Medieval.bush(k, 9, 1, 0, false);
        Medieval.vines(k, 10, 4, 0, 2);
        Medieval.vines(k, 0, 4, 4, 3);

        k.finish();
        d.grid = g;
        d.planCutY = 2;
        d.description = "A small stone storehouse for AltoClef's depot: 10 double chests in five bays, each bay with a "
                + "sign on top, plus a crafting table and a furnace by the door.";
        d.tags("storage", "depot", "chests", "warehouse", "medieval");
        d.difficulty = "easy";
        start(d);
        return d;
    }

    // ------------------------------------------------------------------------------------------------ large

    public static Design large(BlockRegistry reg) {
        Design d = new Design("storage-hall-large", "Storage Hall (large)", "utility");
        Grid g = new Grid(reg, 18, 13, 13);
        Kit k = new Kit(g, d.id);
        // walls x 1..16, z 1..11; inside x 2..15, z 2..10
        shell(k, 1, 16, 1, 11, 5, 8);

        // back wall: five bays
        for (int x : new int[]{2, 5, 8, 11, 14}) bay(k, x, 10, "north");
        for (int x : new int[]{4, 7, 10, 13}) post(k, x, 10, 5);
        // a free-standing double row down the middle, back to back
        for (int x : new int[]{5, 8, 11}) {
            bay(k, x, 6, "north");
            bay(k, x, 7, "south");
        }
        for (int x : new int[]{7, 10}) {
            post(k, x, 6, 3);
            post(k, x, 7, 3);
            k.set(x, 4, x == 7 ? 6 : 7, lantern(false));
        }
        // a bay on each side wall near the door
        bay(k, 2, 3, "east");
        bay(k, 15, 3, "west");
        post(k, 2, 5, 5);
        post(k, 15, 5, 5);
        k.set(2, 1, 2, "crafting_table");
        k.set(15, 1, 2, st("furnace", "facing", "west", "lit", "false"));

        // two beams front to back carry lanterns over the aisles
        for (int x : new int[]{6, 11}) {
            for (int z = 2; z <= 10; z++) k.set(x, 6, z, axis("spruce_log", "z"));
            k.set(x, 5, 4, lantern(true));
            k.set(x, 5, 9, lantern(true));
        }
        // tall windows either side of the door, small ones high in the back wall
        for (int x : new int[]{5, 6, 11, 12}) {
            k.set(x, 3, 1, "glass_pane");
            k.set(x, 4, 1, "glass_pane");
            k.set(x, 2, 0, stairs("stone_brick_stairs", "south", "top"));      // sill
        }
        k.set(1, 9, 6, "glass_pane");
        k.set(16, 9, 6, "glass_pane");
        // dormers on the front slope
        Medieval.dormerX(k, 5, 0, 6, -1, "spruce");
        Medieval.dormerX(k, 12, 0, 6, -1, "spruce");

        // buttresses along the long walls
        for (int x : new int[]{3, 14}) {
            Medieval.buttress(k, x, 0, 0, 3, "south");
            Medieval.buttress(k, x, 12, 0, 3, "north");
        }
        for (int x = 6; x <= 11; x++) if (x >= 7 && x <= 10 || k.rnd(x, 0, 0, 4) < 0.6) k.set(x, 0, 0, k.pathStone(x, 0, 0));
        k.set(4, 0, 0, "dirt");
        k.set(4, 1, 0, "cornflower");
        k.set(13, 0, 0, "dirt");
        k.set(13, 1, 0, "poppy");
        Medieval.bush(k, 0, 1, 2, false);
        Medieval.bush(k, 17, 1, 10, true);
        k.set(0, 0, 2, "dirt");
        k.set(17, 0, 10, "dirt");
        Medieval.vines(k, 2, 5, 0, 3);
        Medieval.vines(k, 15, 5, 12, 3);
        Medieval.vines(k, 17, 5, 5, 2);

        k.finish();
        d.grid = g;
        d.planCutY = 2;
        d.description = "A large stone storehouse for AltoClef's depot: 26 double chests in 13 bays along the back wall, "
                + "the sides and a double row down the middle, each bay with a sign on top.";
        d.tags("storage", "depot", "chests", "warehouse", "medieval");
        d.difficulty = "medium";
        start(d);
        return d;
    }

    private static void start(Design d) {
        d.start("Build it where you want your depot, away from other chests.",
                "Step just inside the door and say @depot set. It takes every chest within 8 blocks of you: all the chests in the hall.",
                "Say @depot sort. AltoClef gives each bay a kind of item, moves everything there and writes what each bay "
                        + "holds on its sign.");
        d.note("The signs start blank. The depot writes on blank signs, but never on a sign you wrote yourself.",
                "Any other chest or barrel within 8 blocks of where you stand joins the depot too.");
    }
}

package altoclef.schemgen.designs.farms;

import altoclef.schemgen.core.Grid;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Re-does, on the design grid, the search the game (26.4) makes when villagers summon an iron golem:
 * 10 tries at a random column within 8 blocks (x/z) of the villager, scanning down from 5 blocks above
 * the villager to 7 below for the first "solid" block with air or liquid above it (glass, leaves, ice and
 * a few others never count), then the golem spawns there only if it can stand on that block's full top
 * face and the 3 blocks it fills are free (water allowed at its feet).
 * <p>
 * Every spot where a golem could appear must be one the farm wants (on the platform); anything else
 * (on a roof, on a wall top, outside) fails the build. The ground under the design (y &lt; 0) counts
 * as solid stone, so it is checked too.
 */
public final class GolemSpawnCheck {
    private GolemSpawnCheck() {
    }

    public record Result(int goodColumns, int wastedColumns, double successPerTry, List<String> bad) {
    }

    public static Result check(Grid g, List<int[]> villagerBlocks, Predicate<int[]> wanted) {
        Set<String> good = new HashSet<>(), wasted = new HashSet<>(), bad = new HashSet<>();
        long tries = 0, hits = 0;
        for (int[] v : villagerBlocks) {
            for (int dx = -8; dx <= 8; dx++) {
                for (int dz = -8; dz <= 8; dz++) {
                    tries++;
                    int x = v[0] + dx, z = v[2] + dz;
                    String above = state(g, x, v[1] + 6, z);
                    for (int y = v[1] + 5; y >= v[1] - 7; y--) {
                        String s = state(g, x, y, z);
                        if (canSpawnOn(s, above)) {
                            int fy = y + 1;
                            String key = x + "," + fy + "," + z;
                            boolean ok = standOn(s) && feetFree(state(g, x, fy, z)) && bodyFree(state(g, x, fy + 1, z))
                                    && bodyFree(state(g, x, fy + 2, z));
                            if (!ok) {
                                wasted.add(x + "," + z);
                            } else if (wanted.test(new int[]{x, fy, z})) {
                                good.add(key);
                                hits++;
                            } else {
                                bad.add(key + " on " + s);
                            }
                            break;
                        }
                        above = s;
                    }
                }
            }
        }
        List<String> badList = new ArrayList<>(bad);
        badList.sort(null);
        return new Result(good.size(), wasted.size(), tries == 0 ? 0 : (double) hits / tries, badList);
    }

    private static String state(Grid g, int x, int y, int z) {
        if (y < 0) return "minecraft:stone";
        if (!g.inside(x, y, z)) return "minecraft:air";
        return g.get(x, y, z);
    }

    private static String id(String s) {
        int b = s.indexOf('[');
        return (b < 0 ? s : s.substring(0, b)).replace("minecraft:", "");
    }

    private static boolean prop(String s, String kv) {
        return s.contains(kv);
    }

    static boolean airOrLiquid(String s) {
        String p = id(s);
        return p.equals("air") || p.equals("cave_air") || p.equals("void_air") || p.equals("water") || p.equals("lava")
                || p.equals("bubble_column");
    }

    private static boolean excluded(String p) {
        return p.equals("cobweb") || p.equals("cactus") || p.equals("glass_pane") || p.endsWith("stained_glass_pane")
                || p.endsWith("stained_glass") || p.endsWith("_leaves") || p.equals("conduit") || p.equals("ice")
                || p.equals("tnt") || p.equals("glowstone") || p.equals("beacon") || p.equals("sea_lantern")
                || p.equals("frosted_ice") || p.equals("tinted_glass") || p.equals("glass");
    }

    /** BlockState.isSolid() for the blocks the library uses (collision box big enough, or 1 high, or a sign). */
    static boolean solid(String s) {
        String p = id(s);
        if (p.equals("air") || p.equals("cave_air") || p.equals("water") || p.equals("lava")) return false;
        if (p.endsWith("torch") || p.endsWith("lantern") || p.equals("redstone_wire") || p.equals("repeater")
                || p.equals("comparator") || p.endsWith("carpet") || p.endsWith("rail") || p.endsWith("_button")
                || p.endsWith("pressure_plate") || p.equals("sugar_cane") || p.equals("bamboo") || p.startsWith("kelp")
                || p.endsWith("_stem") || p.equals("wheat") || p.equals("carrots") || p.equals("potatoes") || p.equals("beetroots")
                || p.equals("vine") || p.endsWith("sapling") || p.endsWith("flower") || p.equals("flower_pot") || p.startsWith("potted_")
                || p.endsWith("candle") || p.endsWith("_head") || p.endsWith("_skull") || p.equals("lightning_rod") || p.equals("end_rod")
                || p.endsWith("chain") || p.equals("lever") || p.equals("tripwire") || p.equals("tripwire_hook") || p.equals("snow")
                || p.equals("short_grass") || p.equals("tall_grass") || p.equals("fern") || p.equals("seagrass") || p.equals("lily_pad")
                || p.equals("dandelion") || p.equals("poppy") || p.endsWith("_tulip") || p.equals("fire")) {
            return false;
        }
        if (p.endsWith("fence_gate") && prop(s, "open=true")) return false;
        if (p.endsWith("_door") && prop(s, "open=true")) return true; // still 1 high
        return true;
    }

    /** Full top face (entityCanStandOn). */
    static boolean standOn(String s) {
        String p = id(s);
        if (!solid(s)) return false;
        if (p.endsWith("_slab")) return prop(s, "type=top") || prop(s, "type=double");
        if (p.endsWith("_stairs")) return prop(s, "half=top");
        if (p.endsWith("_trapdoor")) return prop(s, "half=top") && prop(s, "open=false");
        if (p.endsWith("_fence") || p.endsWith("_wall") || p.endsWith("fence_gate") || p.endsWith("_bed") || p.endsWith("chest")
                || p.equals("hopper") || p.endsWith("sign") || p.equals("ladder") || p.endsWith("_door") || p.endsWith("_pane")
                || p.endsWith("_bars") || p.equals("farmland") || p.equals("dirt_path") || p.equals("soul_sand") || p.equals("mud")
                || p.equals("cauldron") || p.equals("composter") || p.equals("anvil") || p.equals("lectern") || p.equals("scaffolding")
                || p.equals("honey_block") || p.equals("cactus") || p.equals("piston_head") || p.equals("moving_piston")
                || p.equals("enchanting_table") || p.equals("stonecutter") || p.equals("grindstone") || p.equals("bell")
                || p.equals("brewing_stand") || p.endsWith("campfire") || p.equals("daylight_detector") || p.equals("decorated_pot")) {
            return false;
        }
        if ((p.equals("piston") || p.equals("sticky_piston")) && prop(s, "extended=true")) return false;
        return true;
    }

    private static boolean fullCollision(String s) {
        String p = id(s);
        if (p.endsWith("_slab")) return prop(s, "type=double");
        if (p.endsWith("_stairs") || p.endsWith("_trapdoor")) return false;
        if (p.equals("glass") || p.endsWith("stained_glass") || p.endsWith("_leaves") || p.equals("ice")) return true;
        return standOn(s);
    }

    private static boolean signalOrDanger(String s) {
        String p = id(s);
        return p.equals("redstone_wire") || p.equals("redstone_torch") || p.equals("redstone_wall_torch") || p.equals("repeater")
                || p.equals("comparator") || p.equals("lever") || p.endsWith("_button") || p.endsWith("pressure_plate")
                || p.equals("observer") || p.equals("daylight_detector") || p.equals("redstone_block") || p.equals("target")
                || p.equals("tripwire_hook") || p.equals("trapped_chest") || p.endsWith("rail") || p.equals("lava") || p.equals("fire")
                || p.equals("magma_block") || p.endsWith("campfire") || p.equals("wither_rose") || p.equals("sweet_berry_bush")
                || p.equals("cactus") || p.equals("powder_snow");
    }

    /** The block the golem's feet are in: water there is fine. */
    static boolean feetFree(String s) {
        return !fullCollision(s) && !signalOrDanger(s);
    }

    static boolean bodyFree(String s) {
        String p = id(s);
        return !fullCollision(s) && !signalOrDanger(s) && !p.equals("water") && !prop(s, "waterlogged=true") && !p.equals("bubble_column");
    }

    static boolean canSpawnOn(String s, String above) {
        String p = id(s);
        if (excluded(p)) return false;
        return airOrLiquid(above) && (solid(s) || p.equals("powder_snow"));
    }
}

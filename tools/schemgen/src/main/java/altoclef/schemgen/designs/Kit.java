package altoclef.schemgen.designs;

import altoclef.schemgen.core.BlockStateString;
import altoclef.schemgen.core.Grid;

import java.util.List;

/**
 * Small toolbox shared by the design generators: block-state builders, deterministic "random"
 * choices (the same design always comes out the same), the layered medieval stone palette,
 * doors/beds/tall plants, and a finishing pass that sets fence/wall/pane connections and stair
 * corner shapes the way the game would after placement.
 */
public final class Kit {
    public final Grid g;
    private final long seed;

    public Kit(Grid g, String seedName) {
        this.g = g;
        this.seed = mix(seedName.hashCode() * 0x9E3779B97F4A7C15L + 0x632BE59BD9B4E019L);
    }

    // ------------------------------------------------------------------ deterministic noise

    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    /** Uniform value in [0,1) fixed for this design and position. */
    public double rnd(int x, int y, int z) {
        return rnd(x, y, z, 0);
    }

    public double rnd(int x, int y, int z, int salt) {
        long h = seed ^ (x * 0x632BE59BD9B4E019L) ^ (y * 0x8CB92BA72F3D8DD7L) ^ (z * 0x9E3779B97F4A7C15L) ^ (salt * 0xD6E8FEB86659FD93L);
        return (mix(h) >>> 11) * 0x1.0p-53;
    }

    /** Weighted choice: pick(x,y,z, "a", 3, "b", 1) gives a 75%, b 25%. */
    public String pick(int x, int y, int z, Object... weighted) {
        return pickSalt(x, y, z, 0, weighted);
    }

    public String pickSalt(int x, int y, int z, int salt, Object... weighted) {
        double total = 0;
        for (int i = 1; i < weighted.length; i += 2) total += ((Number) weighted[i]).doubleValue();
        double r = rnd(x, y, z, salt + 17) * total;
        for (int i = 0; i < weighted.length; i += 2) {
            r -= ((Number) weighted[i + 1]).doubleValue();
            if (r < 0) return (String) weighted[i];
        }
        return (String) weighted[weighted.length - 2];
    }

    // ------------------------------------------------------------------ grid shortcuts

    public Kit set(int x, int y, int z, String state) {
        g.set(x, y, z, state);
        return this;
    }

    public Kit setSafe(int x, int y, int z, String state) {
        g.setSafe(x, y, z, state);
        return this;
    }

    public Kit fill(int x1, int y1, int z1, int x2, int y2, int z2, String state) {
        g.fill(x1, y1, z1, x2, y2, z2, state);
        return this;
    }

    public boolean air(int x, int y, int z) {
        return g.isAir(x, y, z);
    }

    public String id(int x, int y, int z) {
        return g.id(x, y, z);
    }

    // ------------------------------------------------------------------ block-state builders

    /** "id[k=v,...]" with the namespace added. */
    public static String st(String id, String... kv) {
        StringBuilder b = new StringBuilder(id.contains(":") ? id : "minecraft:" + id);
        if (kv.length > 0) {
            b.append('[');
            for (int i = 0; i < kv.length; i += 2) {
                if (i > 0) b.append(',');
                b.append(kv[i]).append('=').append(kv[i + 1]);
            }
            b.append(']');
        }
        return b.toString();
    }

    public static String stairs(String id, String facing, String half) {
        return st(id, "facing", facing, "half", half);
    }

    public static String stairs(String id, String facing) {
        return stairs(id, facing, "bottom");
    }

    public static String slab(String id, String type) {
        return st(id, "type", type);
    }

    public static String axis(String id, String axis) {
        return st(id, "axis", axis);
    }

    public static String facing(String id, String facing) {
        return st(id, "facing", facing);
    }

    public static String trapdoor(String id, String facing, String half, boolean open) {
        return st(id, "facing", facing, "half", half, "open", String.valueOf(open));
    }

    public static String lantern(boolean hanging) {
        return st("lantern", "hanging", String.valueOf(hanging));
    }

    public static String leaves(String id) {
        return st(id, "persistent", "true");
    }

    public static String opposite(String dir) {
        return switch (dir) {
            case "north" -> "south";
            case "south" -> "north";
            case "east" -> "west";
            case "west" -> "east";
            case "up" -> "down";
            default -> "up";
        };
    }

    /** Clockwise seen from above: north -> east -> south -> west. */
    public static String cw(String dir) {
        return switch (dir) {
            case "north" -> "east";
            case "east" -> "south";
            case "south" -> "west";
            default -> "north";
        };
    }

    public static String ccw(String dir) {
        return opposite(cw(dir));
    }

    public static int dx(String dir) {
        return dir.equals("east") ? 1 : dir.equals("west") ? -1 : 0;
    }

    public static int dz(String dir) {
        return dir.equals("south") ? 1 : dir.equals("north") ? -1 : 0;
    }

    public static int dy(String dir) {
        return dir.equals("up") ? 1 : dir.equals("down") ? -1 : 0;
    }

    public static final List<String> HORIZONTAL = List.of("north", "east", "south", "west");

    // ------------------------------------------------------------------ two-block things

    /** Door: lower half at y, upper at y+1. facing = the way a player walking in through it looks. */
    public Kit door(int x, int y, int z, String id, String facing, String hinge) {
        set(x, y, z, st(id, "facing", facing, "half", "lower", "hinge", hinge, "open", "false"));
        set(x, y + 1, z, st(id, "facing", facing, "half", "upper", "hinge", hinge, "open", "false"));
        return this;
    }

    /** Bed: foot at (x,y,z), head one block towards facing. */
    public Kit bed(int x, int y, int z, String id, String facing) {
        set(x, y, z, st(id, "facing", facing, "part", "foot"));
        set(x + dx(facing), y, z + dz(facing), st(id, "facing", facing, "part", "head"));
        return this;
    }

    /** Two-block plant (tall grass, large fern, lilac, rose bush, peony, sunflower). */
    public Kit tall(int x, int y, int z, String id) {
        set(x, y, z, st(id, "half", "lower"));
        set(x, y + 1, z, st(id, "half", "upper"));
        return this;
    }

    /** Vine hanging on whichever side walls are solid; does nothing if there is none. */
    public Kit vine(int x, int y, int z) {
        if (!air(x, y, z)) return this;
        StringBuilder kv = new StringBuilder();
        boolean any = false;
        for (String d : HORIZONTAL) {
            boolean s = fullCube(x + dx(d), y, z + dz(d));
            if (s) any = true;
            if (kv.length() > 0) kv.append(',');
            kv.append(d).append('=').append(s);
        }
        if (!any) return this;
        set(x, y, z, "minecraft:vine[" + kv + ",up=false]");
        return this;
    }

    /** Hang a vine strand of up to len blocks down from (x,y,z) while a wall stays beside it. */
    public Kit vineStrand(int x, int y, int z, int len) {
        for (int i = 0; i < len && y - i >= 0; i++) {
            if (!air(x, y - i, z)) break;
            int before = g.countNonAir();
            vine(x, y - i, z);
            if (g.countNonAir() == before) break;
        }
        return this;
    }

    // ------------------------------------------------------------------ medieval stone

    /**
     * Layered wall stone: t is 0 at the foot of the wall and 1 at its top. Dirty and mossy near the
     * ground, plain and cracked bricks in the middle, lighter (polished andesite / smooth stone)
     * near the top. Band edges are jittered so they never read as straight lines.
     */
    public String wallStone(int x, int y, int z, double t) {
        double tt = t + (rnd(x, y, z, 5) - 0.5) * 0.22;
        if (tt < 0.12) {
            return pickSalt(x, y, z, 1, "mossy_cobblestone", 4, "cobblestone", 3, "mossy_stone_bricks", 3, "andesite", 1);
        } else if (tt < 0.38) {
            return pickSalt(x, y, z, 2, "stone_bricks", 5, "mossy_stone_bricks", 3, "cracked_stone_bricks", 2, "cobblestone", 1);
        } else if (tt < 0.78) {
            return pickSalt(x, y, z, 3, "stone_bricks", 7, "cracked_stone_bricks", 2, "mossy_stone_bricks", 1, "polished_andesite", 1);
        } else {
            return pickSalt(x, y, z, 4, "stone_bricks", 5, "polished_andesite", 3, "smooth_stone", 1, "cracked_stone_bricks", 1);
        }
    }

    /** Foundation / plinth stone: always rough. */
    public String footStone(int x, int y, int z) {
        return pickSalt(x, y, z, 6, "cobblestone", 4, "mossy_cobblestone", 3, "andesite", 1, "stone", 1);
    }

    /**
     * Stone path / floor: mixed cobbles with a few patches of coarse dirt. (No gravel: it falls when the ground under a
     * path is missing, and the builder would have to chase it.)
     */
    public String pathStone(int x, int y, int z) {
        String s = pickSalt(x, y, z, 7, "cobblestone", 3, "stone_bricks", 2, "andesite", 2, "polished_andesite", 1, "mossy_cobblestone", 1, "gravel", 1);
        return s.endsWith("gravel") ? "coarse_dirt" : s;   // same picks as before for everything else
    }

    /** Matching stairs block for a full stone block (mossy cobble -> mossy cobble stairs ...). */
    public static String stairsOf(String full) {
        String p = full.replace("minecraft:", "");
        return "minecraft:" + switch (p) {
            case "stone_bricks" -> "stone_brick_stairs";
            case "mossy_stone_bricks" -> "mossy_stone_brick_stairs";
            case "cracked_stone_bricks", "chiseled_stone_bricks" -> "stone_brick_stairs";
            case "smooth_stone" -> "stone_stairs";
            case "oak_planks" -> "oak_stairs";
            case "spruce_planks" -> "spruce_stairs";
            case "dark_oak_planks" -> "dark_oak_stairs";
            case "birch_planks" -> "birch_stairs";
            case "bricks" -> "brick_stairs";
            case "deepslate_bricks" -> "deepslate_brick_stairs";
            case "deepslate_tiles" -> "deepslate_tile_stairs";
            default -> p + "_stairs";
        };
    }

    public static String slabOf(String full) {
        String s = stairsOf(full).replace("_stairs", "_slab");
        if (full.endsWith("smooth_stone")) return "minecraft:smooth_stone_slab";
        return s;
    }

    // ------------------------------------------------------------------ connections & shapes

    private static final List<String> NOT_FULL_SUFFIX = List.of("_slab", "_stairs", "_fence", "_wall", "_pane", "_door", "_trapdoor",
            "torch", "lantern", "_sign", "banner", "_bed", "chest", "carpet", "_button", "pressure_plate", "rail", "_sapling",
            "_flower", "_tulip", "_leaves", "_head", "_skull", "candle", "_fence_gate", "_shelf", "_pot", "_stem", "_bars",
            "_chain", "_rod", "_coral", "_fan", "petals", "_mushroom", "_roots", "_grass", "_fern", "_bush", "_statue");
    private static final List<String> NOT_FULL = List.of("air", "cave_air", "water", "lava", "ladder", "vine", "lever", "hopper",
            "cauldron", "water_cauldron", "anvil", "campfire", "lectern", "grindstone", "brewing_stand", "bell", "chain", "end_rod",
            "scaffolding", "snow", "farmland", "dirt_path", "composter", "flower_pot", "cake", "daylight_detector", "stonecutter",
            "enchanting_table", "decorated_pot", "sugar_cane", "cactus", "bamboo", "kelp", "kelp_plant", "wheat", "carrots",
            "potatoes", "beetroots", "redstone_wire", "repeater", "comparator", "tripwire", "tripwire_hook", "cobweb", "iron_bars",
            "dandelion", "poppy", "lily_pad", "short_grass", "tall_grass", "fern", "large_fern", "seagrass", "tall_seagrass",
            "sweet_berry_bush", "dead_bush", "glow_lichen", "pointed_dripstone", "conduit", "barrier", "light", "moss_carpet",
            "pumpkin", "carved_pumpkin", "jack_o_lantern", "melon", "glass", "tinted_glass", "honey_block", "slime_block",
            "piston_head", "moving_piston", "bubble_column", "nether_portal", "fire", "soul_fire", "turtle_egg", "sniffer_egg",
            "lily_of_the_valley", "cornflower", "allium", "azure_bluet", "oxeye_daisy", "blue_orchid", "wildflowers", "leaf_litter");

    /** Rough "has a full sturdy side" test used for fence/wall/pane connections and vine support. */
    public boolean fullCube(int x, int y, int z) {
        if (!g.inside(x, y, z)) return false;
        String full = g.get(x, y, z);
        String p = g.id(x, y, z).replace("minecraft:", "");
        if (p.endsWith("_slab")) return full.contains("type=double");
        if (p.endsWith("stained_glass") || p.endsWith("_glass")) return false;
        for (String s : NOT_FULL_SUFFIX) if (p.endsWith(s)) return false;
        return !NOT_FULL.contains(p) && !p.endsWith("_stairs");
    }

    private boolean isFence(String p) {
        return p.endsWith("_fence") && !p.endsWith("_gate");
    }

    private boolean isWall(String p) {
        return p.endsWith("_wall") && !p.contains("sign") && !p.contains("banner") && !p.contains("torch") && !p.contains("head")
                && !p.contains("skull") && !p.contains("fan");
    }

    private boolean isPane(String p) {
        return p.endsWith("_pane") || p.equals("iron_bars") || p.endsWith("_bars");
    }

    /** True if the block at (x,y,z) shows a full face towards direction `towards` (seen from the asking block). */
    private boolean sturdyFace(int x, int y, int z, String towards) {
        if (fullCube(x, y, z)) return true;
        String p = g.id(x, y, z).replace("minecraft:", "");
        if (p.endsWith("_stairs")) {
            BlockStateString s = BlockStateString.parse(g.get(x, y, z));
            // a stair's back (its facing side) is a full face
            return s.get("facing").equals(opposite(towards)) && s.get("shape", "straight").equals("straight");
        }
        return false;
    }

    private static boolean gateInLine(BlockStateString gate, String dir) {
        String f = gate.get("facing");
        boolean gateNS = f.equals("north") || f.equals("south");
        boolean dirNS = dir.equals("north") || dir.equals("south");
        return gateNS != dirNS; // gate faces across the line of the fence
    }

    /** Sets fence/wall/pane connections and stair shapes for the whole grid, as the game would. */
    public void finish() {
        // stairs first (fence/wall checks look at stair backs)
        for (int y = 0; y < g.h; y++)
            for (int z = 0; z < g.l; z++)
                for (int x = 0; x < g.w; x++) {
                    String p = g.id(x, y, z);
                    if (p.endsWith("_stairs")) {
                        BlockStateString s = BlockStateString.parse(g.get(x, y, z));
                        g.set(x, y, z, s.with("shape", stairShape(x, y, z, s)).toString());
                    }
                }
        for (int y = 0; y < g.h; y++)
            for (int z = 0; z < g.l; z++)
                for (int x = 0; x < g.w; x++) {
                    String p = g.id(x, y, z).replace("minecraft:", "");
                    if (isFence(p)) connectFence(x, y, z, p);
                    else if (isPane(p)) connectPane(x, y, z);
                }
        // redstone dust: sides as the game sets them when the dust is placed (after its neighbours)
        for (int y = 0; y < g.h; y++)
            for (int z = 0; z < g.l; z++)
                for (int x = 0; x < g.w; x++) {
                    if (g.id(x, y, z).equals("minecraft:redstone_wire")) connectWire(x, y, z);
                }
        // walls last: their post depends on what is above
        for (int y = g.h - 1; y >= 0; y--)
            for (int z = 0; z < g.l; z++)
                for (int x = 0; x < g.w; x++) {
                    String p = g.id(x, y, z).replace("minecraft:", "");
                    if (isWall(p)) connectWall(x, y, z);
                }
    }

    private boolean isStairsAt(int x, int y, int z) {
        return g.id(x, y, z).endsWith("_stairs");
    }

    private String stairShape(int x, int y, int z, BlockStateString s) {
        String facing = s.get("facing");
        String half = s.get("half");
        int fx = x + dx(facing), fz = z + dz(facing);
        if (isStairsAt(fx, y, fz)) {
            BlockStateString f = BlockStateString.parse(g.get(fx, y, fz));
            if (f.get("half").equals(half)) {
                String ff = f.get("facing");
                if (axisOf(ff) != axisOf(facing) && canTakeShape(x, y, z, s, opposite(ff))) {
                    return ff.equals(ccw(facing)) ? "outer_left" : "outer_right";
                }
            }
        }
        int bx = x - dx(facing), bz = z - dz(facing);
        if (isStairsAt(bx, y, bz)) {
            BlockStateString b = BlockStateString.parse(g.get(bx, y, bz));
            if (b.get("half").equals(half)) {
                String bf = b.get("facing");
                if (axisOf(bf) != axisOf(facing) && canTakeShape(x, y, z, s, bf)) {
                    return bf.equals(ccw(facing)) ? "inner_left" : "inner_right";
                }
            }
        }
        return "straight";
    }

    private boolean canTakeShape(int x, int y, int z, BlockStateString s, String dir) {
        int nx = x + dx(dir), nz = z + dz(dir);
        if (!isStairsAt(nx, y, nz)) return true;
        BlockStateString n = BlockStateString.parse(g.get(nx, y, nz));
        return !n.get("facing").equals(s.get("facing")) || !n.get("half").equals(s.get("half"));
    }

    private static char axisOf(String d) {
        return d.equals("north") || d.equals("south") ? 'z' : 'x';
    }

    private void connectFence(int x, int y, int z, String self) {
        BlockStateString s = BlockStateString.parse(g.get(x, y, z));
        boolean nether = self.startsWith("nether_brick");
        for (String d : HORIZONTAL) {
            int nx = x + dx(d), nz = z + dz(d);
            String np = g.id(nx, y, nz).replace("minecraft:", "");
            boolean c;
            if (isFence(np)) c = np.startsWith("nether_brick") == nether;
            else if (np.endsWith("_fence_gate")) c = gateInLine(BlockStateString.parse(g.get(nx, y, nz)), d);
            else c = !exception(np) && sturdyFace(nx, y, nz, d);
            s = s.with(d, String.valueOf(c));
        }
        g.set(x, y, z, s.toString());
    }

    private static boolean exception(String p) {
        return p.endsWith("_leaves") || p.equals("barrier") || p.equals("carved_pumpkin") || p.equals("jack_o_lantern")
                || p.equals("melon") || p.equals("pumpkin") || p.endsWith("shulker_box");
    }

    private void connectPane(int x, int y, int z) {
        BlockStateString s = BlockStateString.parse(g.get(x, y, z));
        for (String d : HORIZONTAL) {
            int nx = x + dx(d), nz = z + dz(d);
            String np = g.id(nx, y, nz).replace("minecraft:", "");
            boolean c = isPane(np) || isWall(np) || (!exception(np) && (sturdyFace(nx, y, nz, d) || np.endsWith("glass")));
            s = s.with(d, String.valueOf(c));
        }
        g.set(x, y, z, s.toString());
    }

    private void connectWall(int x, int y, int z) {
        BlockStateString s = BlockStateString.parse(g.get(x, y, z));
        String above = g.id(x, y + 1, z).replace("minecraft:", "");
        boolean aboveFull = fullCube(x, y + 1, z);
        String[] side = new String[4];
        int i = 0;
        for (String d : HORIZONTAL) {
            int nx = x + dx(d), nz = z + dz(d);
            String np = g.id(nx, y, nz).replace("minecraft:", "");
            boolean c = isWall(np) || isPane(np)
                    || (np.endsWith("_fence_gate") && gateInLine(BlockStateString.parse(g.get(nx, y, nz)), d))
                    || (!exception(np) && sturdyFace(nx, y, nz, d));
            String v = !c ? "none" : (aboveFull || (isWall(above) && connectedAbove(x, y + 1, z, d))) ? "tall" : "low";
            side[i++] = v;
            s = s.with(d, v);
        }
        boolean n = !side[0].equals("none"), e = !side[1].equals("none"), so = !side[2].equals("none"), w = !side[3].equals("none");
        boolean abovePost = isWall(above) && g.get(x, y + 1, z).contains("up=true");
        boolean corner = (!n && !so && !w && !e) || n != so || w != e;
        boolean highWall = (side[0].equals("tall") && side[2].equals("tall")) || (side[1].equals("tall") && side[3].equals("tall"));
        boolean post;
        if (abovePost || corner) post = true;
        else if (highWall) post = false;
        else post = above.endsWith("torch") || above.endsWith("lantern") || above.endsWith("_sign") || above.endsWith("banner")
                    || above.endsWith("pressure_plate") || above.endsWith("_wall") || aboveFull || above.endsWith("campfire")
                    || above.endsWith("_head") || above.endsWith("_skull") || above.equals("flower_pot") || above.startsWith("potted_");
        s = s.with("up", String.valueOf(post));
        g.set(x, y, z, s.toString());
    }

    // ------------------------------------------------------------------ redstone dust

    private static boolean signalSource(String p) {
        return p.equals("redstone_wire") || p.equals("repeater") || p.equals("comparator") || p.equals("observer")
                || p.equals("redstone_torch") || p.equals("redstone_wall_torch") || p.equals("lever") || p.endsWith("_button")
                || p.endsWith("pressure_plate") || p.equals("redstone_block") || p.equals("daylight_detector") || p.equals("target")
                || p.equals("trapped_chest") || p.equals("tripwire_hook") || p.equals("lectern") || p.endsWith("sculk_sensor");
    }

    /** Full-collision blocks conduct redstone, except the ones the game exempts. */
    private boolean conductor(int x, int y, int z) {
        String p = g.id(x, y, z).replace("minecraft:", "");
        if (p.equals("observer") || p.equals("piston") || p.equals("sticky_piston") || p.endsWith("glass") || p.endsWith("_leaves")
                || p.equals("redstone_block") || p.equals("target") || p.equals("hopper") || p.equals("ice") || p.equals("glowstone")
                || p.equals("sea_lantern") || p.equals("beacon") || p.equals("barrier")) {
            return false;
        }
        return fullCube(x, y, z);
    }

    /** Full top face (what dust may stand on), plus hoppers. */
    private boolean dustCanStandOn(int x, int y, int z) {
        String full = g.get(x, y, z);
        String p = g.id(x, y, z).replace("minecraft:", "");
        if (p.equals("hopper")) return true;
        if (p.endsWith("_slab")) return !full.contains("type=bottom");
        if (p.endsWith("_stairs")) return full.contains("half=top");
        if (p.endsWith("_trapdoor")) return full.contains("half=top") && full.contains("open=false");
        if (p.equals("piston") || p.equals("sticky_piston")) return !full.contains("extended=true");
        if (p.equals("observer") || p.endsWith("glass")) return true;
        return fullCube(x, y, z);
    }

    private boolean dustConnectsTo(int x, int y, int z, String dir) {
        String full = g.get(x, y, z);
        String p = g.id(x, y, z).replace("minecraft:", "");
        if (p.equals("redstone_wire")) return true;
        if (p.equals("repeater")) {
            String f = BlockStateString.parse(full).get("facing");
            return dir != null && (f.equals(dir) || f.equals(opposite(dir)));
        }
        if (p.equals("observer")) return dir != null && BlockStateString.parse(full).get("facing").equals(dir);
        return dir != null && signalSource(p);
    }

    private String wireSide(int x, int y, int z, String d, boolean canUp) {
        int nx = x + dx(d), nz = z + dz(d);
        String np = g.id(nx, y, nz).replace("minecraft:", "");
        if (canUp && (np.endsWith("_trapdoor") || dustCanStandOn(nx, y, nz)) && g.id(nx, y + 1, nz).equals("minecraft:redstone_wire")) {
            return fullCube(nx, y, nz) ? "up" : "side";
        }
        if (dustConnectsTo(nx, y, nz, d)) return "side";
        if (!conductor(nx, y, nz) && g.id(nx, y - 1, nz).equals("minecraft:redstone_wire")) return "side";
        return "none";
    }

    private void connectWire(int x, int y, int z) {
        BlockStateString s = BlockStateString.parse(g.get(x, y, z));
        boolean canUp = !conductor(x, y + 1, z);
        String n = wireSide(x, y, z, "north", canUp), e = wireSide(x, y, z, "east", canUp);
        String so = wireSide(x, y, z, "south", canUp), w = wireSide(x, y, z, "west", canUp);
        boolean nsEmpty = n.equals("none") && so.equals("none"), ewEmpty = e.equals("none") && w.equals("none");
        if (w.equals("none") && nsEmpty) w = "side";
        if (e.equals("none") && nsEmpty) e = "side";
        if (n.equals("none") && ewEmpty) n = "side";
        if (so.equals("none") && ewEmpty) so = "side";
        g.set(x, y, z, s.with("north", n).with("east", e).with("south", so).with("west", w).toString());
    }

    private boolean connectedAbove(int x, int y, int z, String d) {
        String v = BlockStateString.parse(g.get(x, y, z)).get(d, "none");
        return !v.equals("none") && !v.equals("false");
    }
}

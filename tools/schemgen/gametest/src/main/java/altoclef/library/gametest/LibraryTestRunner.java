package altoclef.library.gametest;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.TreeMap;

/**
 * Runs one library design in the game:
 * <ol>
 *   <li>places it block by block like a builder would (solid blocks bottom-up, then water/lava, then
 *       plants, torches, redstone and other blocks that hang on something), with normal block updates;</li>
 *   <li>loads dispensers etc. and spawns the mobs the farm needs (as the player would bring them);</li>
 *   <li>farms: runs for the given number of ticks and counts what arrived in the collection containers;
 *       builds: runs a short while and checks every block is still what the design says.</li>
 * </ol>
 * The result is written to library/verification/&lt;id&gt;.json.
 */
public final class LibraryTestRunner {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().serializeNulls().create();

    private LibraryTestRunner() {
    }

    private static JsonObject loadSpec(String id) {
        String path = "/data/altoclef_library/specs/" + id + ".json";
        try (InputStream in = LibraryTestRunner.class.getResourceAsStream(path)) {
            if (in == null) throw new IllegalStateException("missing spec " + path);
            return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    // ------------------------------------------------------------------ block states

    static BlockState parseState(String s) {
        int b = s.indexOf('[');
        String id = b < 0 ? s : s.substring(0, b);
        Block block = BuiltInRegistries.BLOCK.getValue(Identifier.parse(id));
        BlockState state = block.defaultBlockState();
        if (b >= 0) {
            String inner = s.substring(b + 1, s.length() - 1);
            if (!inner.isEmpty()) {
                for (String kv : inner.split(",")) {
                    int eq = kv.indexOf('=');
                    Property<?> p = block.getStateDefinition().getProperty(kv.substring(0, eq));
                    if (p == null) throw new IllegalArgumentException("no property " + kv + " on " + id);
                    state = with(state, p, kv.substring(eq + 1));
                }
            }
        }
        return state;
    }

    private static <T extends Comparable<T>> BlockState with(BlockState s, Property<T> p, String v) {
        Optional<T> val = p.getValue(v);
        if (val.isEmpty()) throw new IllegalArgumentException("bad value " + v + " for " + p.getName());
        return s.setValue(p, val.get());
    }

    static String id(String state) {
        int b = state.indexOf('[');
        return b < 0 ? state : state.substring(0, b);
    }

    /** Blocks placed after the solids: they hang on, stand on or grow from something. */
    static boolean dependent(String state) {
        String p = id(state).substring("minecraft:".length());
        if (plant(state)) return true;
        if (p.endsWith("torch") || p.endsWith("sign") || p.endsWith("banner") || p.endsWith("button") || p.endsWith("pressure_plate")
                || p.endsWith("carpet") || p.endsWith("rail") || p.endsWith("_door") || p.endsWith("_bed")
                || p.endsWith("flower") || p.endsWith("_tulip") || p.endsWith("mushroom") || p.endsWith("_coral")
                || p.endsWith("_fan") || p.endsWith("petals") || p.endsWith("_head") || p.endsWith("_skull") || p.endsWith("lantern") && state.contains("hanging=true")) {
            return true;
        }
        return switch (p) {
            case "ladder", "vine", "lever", "tripwire_hook", "tripwire", "redstone_wire", "repeater", "comparator", "wheat",
                 "carrots", "potatoes", "beetroots", "sugar_cane", "cactus", "bamboo", "bamboo_sapling", "kelp", "kelp_plant",
                 "seagrass", "tall_seagrass", "short_grass", "tall_grass", "fern", "large_fern", "dandelion", "poppy",
                 "blue_orchid", "allium", "azure_bluet", "oxeye_daisy", "cornflower", "lily_of_the_valley", "lily_pad",
                 "sweet_berry_bush", "cocoa", "nether_wart", "snow", "bell", "lilac", "rose_bush", "peony", "sunflower",
                 "dead_bush", "glow_lichen", "hanging_roots", "spore_blossom", "pointed_dripstone", "scaffolding", "flower_pot",
                 "moss_carpet", "pale_moss_carpet", "leaf_litter", "wildflowers", "bush", "firefly_bush", "short_dry_grass",
                 "tall_dry_grass", "small_dripleaf", "big_dripleaf", "big_dripleaf_stem", "cave_vines", "cave_vines_plant",
                 "candle", "sea_pickle", "turtle_egg", "frogspawn", "item_frame" -> true;
            default -> p.startsWith("potted_") || p.endsWith("_candle");
        };
    }

    /** Plants: they go in after the water and lava, as a player plants them (sugar cane cannot even be planted before the
     *  water next to it is there). */
    static boolean plant(String state) {
        String p = id(state).substring("minecraft:".length());
        if (p.endsWith("sapling") || p.endsWith("_coral") || p.endsWith("_coral_fan") || p.endsWith("_coral_wall_fan")) return true;
        return switch (p) {
            case "wheat", "carrots", "potatoes", "beetroots", "torchflower_crop", "pitcher_crop", "pumpkin_stem", "melon_stem",
                 "attached_pumpkin_stem", "attached_melon_stem", "sugar_cane", "cactus", "bamboo", "bamboo_sapling", "kelp",
                 "kelp_plant", "seagrass", "tall_seagrass", "lily_pad", "sweet_berry_bush", "cocoa", "nether_wart", "sea_pickle",
                 "turtle_egg", "frogspawn", "small_dripleaf", "big_dripleaf", "big_dripleaf_stem" -> true;
            default -> false;
        };
    }

    static boolean fluid(String state) {
        String id = id(state);
        return id.equals("minecraft:water") || id.equals("minecraft:lava");
    }

    /** Properties that are allowed to change after placement without the build being "broken". */
    private static final List<String> LIVE_PROPS = List.of("powered", "distance", "persistent", "occupied", "age", "lit",
            "triggered", "stage", "moisture", "honey_level", "level", "power", "enabled", "extended", "has_book",
            "signal_fire", "shape", "north", "south", "east", "west", "up", "down", "attached", "disarmed", "in_wall",
            "open", "hatch", "eggs", "bites", "has_bottle_0", "has_bottle_1", "has_bottle_2", "snowy", "drag",
            "ominous", "tip", "thickness", "segment_amount", "flower_amount", "slot_0_occupied", "facing_side");

    private static String stripLive(BlockState s) {
        StringBuilder b = new StringBuilder(BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString());
        for (Property<?> p : s.getProperties()) {
            if (LIVE_PROPS.contains(p.getName())) continue;
            b.append(',').append(p.getName()).append('=').append(valueName(s, p));
        }
        return b.toString();
    }

    private static <T extends Comparable<T>> String valueName(BlockState s, Property<T> p) {
        return p.getName(s.getValue(p));
    }

    // ------------------------------------------------------------------ main entry

    public static void run(GameTestHelper h, String designId) {
        String only = System.getProperty("altoclef.library.only");
        if (only != null && !List.of(only.split(",")).contains(designId)) {
            h.succeed(); // not selected in this run (-Ponly=...): leaves its last result alone
            return;
        }
        JsonObject spec = loadSpec(designId);
        int m = spec.get("margin").getAsInt();
        JsonArray paletteJson = spec.getAsJsonArray("palette");
        List<String> palette = new ArrayList<>();
        for (JsonElement e : paletteJson) palette.add(e.getAsString());
        List<int[]> blocks = new ArrayList<>();
        for (JsonElement e : spec.getAsJsonArray("blocks")) {
            JsonArray a = e.getAsJsonArray();
            blocks.add(new int[]{a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt(), a.get(3).getAsInt()});
        }

        // 1) build in a player's order: solids bottom-up, then what hangs on or stands on them (signs, torches, doors,
        //    redstone), then the water and lava (signs hold liquids, so they must be there first), and once the water
        //    has spread, the plants
        List<int[]> solids = new ArrayList<>(), attached = new ArrayList<>(), fluids = new ArrayList<>(), plants = new ArrayList<>();
        for (int[] b : blocks) {
            String st = palette.get(b[3]);
            if (fluid(st)) fluids.add(b);
            else if (plant(st)) plants.add(b);
            else if (dependent(st)) attached.add(b);
            else solids.add(b);
        }
        for (List<int[]> phase : List.of(solids, attached, fluids)) {
            for (int[] b : phase) h.setBlock(new BlockPos(b[0] + m, b[1] + m, b[2] + m), parseState(palette.get(b[3])));
        }
        // (everything is scheduled now: the test framework cannot take new schedules from inside a scheduled step)
        h.runAtTickTime(SETTLE, () -> {
            for (int[] b : plants) h.setBlock(new BlockPos(b[0] + m, b[1] + m, b[2] + m), parseState(palette.get(b[3])));
        });
        JsonElement testEl = spec.get("test");
        if (testEl == null || testEl.isJsonNull()) {
            runBuildCheck(h, designId, spec, palette, blocks, m, SETTLE);
        } else {
            runFarm(h, designId, spec, testEl.getAsJsonObject(), palette, blocks, m, SETTLE + 1);
        }
    }

    /** Ticks between pouring the liquids and planting (water spreads 1 block per 5 ticks). */
    static final int SETTLE = 100;

    /**
     * An entity's block position in test coordinates. (GameTestHelper.relativePos gives wrong numbers for entity
     * positions in this version; relativeVec is right.)
     */
    private static BlockPos relOf(GameTestHelper h, Entity e) {
        return BlockPos.containing(h.relativeVec(e.position()));
    }

    private static BlockPos rel(JsonArray a, int m) {
        return new BlockPos(a.get(0).getAsInt() + m, a.get(1).getAsInt() + m, a.get(2).getAsInt() + m);
    }

    /** Blocks that are no longer as designed, and items lying around (popped torches, broken plants). */
    private static List<String> placementProblems(GameTestHelper h, List<String> palette, List<int[]> blocks, int m) {
        List<String> problems = new ArrayList<>();
        for (int[] b : blocks) {
            BlockPos p = new BlockPos(b[0] + m, b[1] + m, b[2] + m);
            BlockState want = parseState(palette.get(b[3]));
            BlockState got = h.getBlockState(p);
            if (!stripLive(want).equals(stripLive(got))) {
                if (problems.size() < 30) {
                    problems.add("(" + b[0] + "," + b[1] + "," + b[2] + ") want " + palette.get(b[3]) + " got " + got);
                } else if (problems.size() == 30) {
                    problems.add("...");
                }
            }
        }
        AABB box = h.getBounds();
        List<ItemEntity> dropped = h.getLevel().getEntitiesOfClass(ItemEntity.class, box);
        for (ItemEntity ie : dropped) {
            if (problems.size() < 40) problems.add("dropped item " + ie.getItem() + " at " + relOf(h, ie));
        }
        return problems;
    }

    private static void runBuildCheck(GameTestHelper h, String designId, JsonObject spec, List<String> palette, List<int[]> blocks, int m,
                                      int base) {
        int ticks = spec.get("checkTicks").getAsInt();
        h.runAtTickTime(base + ticks, () -> {
            List<String> problems = placementProblems(h, palette, blocks, m);
            Map<String, Object> result = baseResult(designId, spec);
            result.put("kind", "placement");
            result.put("ticks", ticks);
            result.put("passed", problems.isEmpty());
            result.put("problems", problems);
            result.put("summary", problems.isEmpty()
                    ? "Placed block by block with normal updates; after " + ticks + " ticks every block is still as designed."
                    : problems.size() + " block(s) changed after placement");
            writeResult(designId, result);
            if (problems.isEmpty()) h.succeed();
            else h.fail("design changed after placement: " + problems.get(0));
        });
    }

    private static Map<String, Object> baseResult(String id, JsonObject spec) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("id", id);
        r.put("hash", spec.get("hash").getAsString());
        r.put("minecraft", "26.4");
        r.put("date", Instant.now().toString().substring(0, 10));
        return r;
    }

    private static void runFarm(GameTestHelper h, String designId, JsonObject spec, JsonObject t, List<String> palette,
                                List<int[]> blocks, int m, int base) {
        ServerLevel level = h.getLevel();
        List<Entity> spawned = new ArrayList<>();
        List<BlockPos> spawnedAt = new ArrayList<>();
        h.runAtTickTime(base, () -> {
            // items the player puts in (shears in dispensers, fuel...)
            for (JsonElement e : t.getAsJsonArray("loads")) {
                JsonObject o = e.getAsJsonObject();
                BlockPos p = rel(o.getAsJsonArray("pos"), m);
                BlockEntity be = level.getBlockEntity(h.absolutePos(p));
                if (!(be instanceof Container c)) {
                    h.fail("no container to load at " + p);
                    return;
                }
                Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(o.get("item").getAsString()));
                int count = o.get("count").getAsInt();
                for (int slot = 0; slot < c.getContainerSize() && count > 0; slot++) {
                    if (c.getItem(slot).isEmpty()) {
                        int n = Math.min(count, item.getDefaultMaxStackSize());
                        c.setItem(slot, new ItemStack(item, n));
                        count -= n;
                    }
                }
            }
            // mobs the player brings
            for (JsonElement e : t.getAsJsonArray("mobs")) {
                JsonObject o = e.getAsJsonObject();
                EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(o.get("type").getAsString()));
                BlockPos p = rel(o.getAsJsonArray("pos"), m);
                int count = o.get("count").getAsInt();
                for (int i = 0; i < count; i++) {
                    Entity ent = h.spawn(type, Vec3.atBottomCenterOf(p));
                    if (ent instanceof Mob mob) {
                        if (o.get("persistent").getAsBoolean()) mob.setPersistenceRequired();
                        if (o.get("baby").getAsBoolean()) mob.setBaby(true);
                    }
                    spawned.add(ent);
                    spawnedAt.add(p);
                }
            }
            // plants the player bonemeals at the start: grown fully, as repeated bone meal would
            JsonElement bm = t.get("bonemeal");
            if (bm != null && bm.isJsonArray()) {
                for (JsonElement e : bm.getAsJsonArray()) {
                    BlockPos p = rel(e.getAsJsonArray(), m);
                    BlockState s = h.getBlockState(p);
                    for (Property<?> prop : s.getProperties()) {
                        if (prop.getName().equals("age") && prop instanceof IntegerProperty ip) {
                            int max = ip.getPossibleValues().stream().mapToInt(Integer::intValue).max().orElse(0);
                            h.setBlock(p, s.setValue(ip, max));
                        }
                    }
                }
            }
            JsonElement player = t.get("playerAt");
            if (player != null && !player.isJsonNull()) {
                var mock = h.makeMockServerPlayerInLevel();
                Vec3 at = h.absoluteVec(Vec3.atBottomCenterOf(rel(player.getAsJsonArray(), m)));
                mock.teleportTo(at.x, at.y, at.z);
            }
        });

        int warm = t.get("warmupTicks").getAsInt();
        int ticks = t.get("ticks").getAsInt();
        List<BlockPos> collect = new ArrayList<>();
        for (JsonElement e : t.getAsJsonArray("collect")) collect.add(rel(e.getAsJsonArray(), m));
        Map<String, Integer> atWarm = new HashMap<>();
        // progress trace (also printed to the server log) and where new mobs first appeared
        List<String> trace = new ArrayList<>();
        List<String> newMobs = new ArrayList<>();
        Set<UUID> known = new HashSet<>();
        for (Entity e : spawned) known.add(e.getUUID());
        int every = t.has("traceEvery") ? t.get("traceEvery").getAsInt() : 0;
        if (every > 0) {
            for (int tick = every; tick < warm + ticks; tick += every) {
                final int at = tick;
                h.runAtTickTime(base + at, () -> {
                    String line = "t=" + at + " " + snapshot(h, collect, m);
                    trace.add(line);
                    System.out.println("[library-trace] " + designId + " " + line);
                });
            }
        }
        List<String> lostMobs = new ArrayList<>();
        Set<UUID> lost = new HashSet<>();
        Map<String, Integer> appeared = new TreeMap<>();
        int[] villagerSamples = new int[2];
        h.onEachTick(() -> {
            if (h.getTick() % 10 != 0) return;
            long now = h.getTick() - base;
            // mobs the farm needs that died or vanished, and how
            for (Entity e : spawned) {
                if (e.isRemoved() && lost.add(e.getUUID())) {
                    BlockPos r = relOf(h, e);
                    String how = String.valueOf(e.getRemovalReason());
                    if (e instanceof LivingEntity le && le.getLastDamageSource() != null) {
                        how += ", last hurt by " + le.getLastDamageSource().getMsgId();
                    }
                    String line = "t=" + now + " " + BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath() + " gone (" + how
                            + ") at " + (r.getX() - m) + "," + (r.getY() - m) + "," + (r.getZ() - m);
                    lostMobs.add(line);
                    System.out.println("[library-trace] " + designId + " " + line);
                }
            }
            for (Entity e : level.getEntitiesOfClass(LivingEntity.class, h.getBounds())) {
                if (known.add(e.getUUID()) && !(e instanceof net.minecraft.world.entity.player.Player)) {
                    String type = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath();
                    if (now > 0) appeared.merge(type, 1, Integer::sum);
                    if (newMobs.size() < 40) {
                        BlockPos r = relOf(h, e);
                        newMobs.add("t=" + now + " " + type + " at " + (r.getX() - m) + "," + (r.getY() - m) + "," + (r.getZ() - m));
                    }
                }
            }
            // villagers: how often at least one is awake, and how often one of those is scared (scared villagers call golems)
            if (now > warm && now <= warm + ticks) {
                int awake = 0, scared = 0;
                for (net.minecraft.world.entity.npc.villager.Villager v
                        : level.getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class, h.getBounds())) {
                    if (!v.isSleeping()) awake++;
                    if (v.getBrain().isActive(Activity.PANIC)) scared++;
                }
                if (awake > 0) villagerSamples[0]++;
                if (scared > 0) villagerSamples[1]++;
            }
        });
        if (warm > 0) {
            h.runAtTickTime(base + warm, () -> atWarm.putAll(count(h, collect)));
        }
        h.runAtTickTime(base + warm + ticks, () -> {
            Map<String, Integer> end = count(h, collect);
            Map<String, Integer> made = new TreeMap<>();
            for (Map.Entry<String, Integer> e : end.entrySet()) {
                int n = e.getValue() - atWarm.getOrDefault(e.getKey(), 0);
                if (n > 0) made.put(e.getKey(), n);
            }
            List<String> countOnly = new ArrayList<>();
            for (JsonElement e : t.getAsJsonArray("countItems")) countOnly.add(e.getAsString());
            Map<String, Integer> perHour = new LinkedHashMap<>();
            made.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).forEach(e -> {
                if (countOnly.isEmpty() || countOnly.contains(e.getKey())) {
                    perHour.put(e.getKey(), (int) Math.round(e.getValue() * 72000.0 / ticks));
                }
            });
            List<String> failures = new ArrayList<>();
            for (Map.Entry<String, JsonElement> e : t.getAsJsonObject("expectAtLeast").entrySet()) {
                int got = made.getOrDefault(e.getKey(), 0);
                if (got < e.getValue().getAsInt()) failures.add(e.getKey() + ": " + got + " < " + e.getValue().getAsInt());
            }
            Map<String, Integer> alive = new TreeMap<>();
            AABB box = h.getBounds();
            for (Entity ent : level.getEntitiesOfClass(Entity.class, box, x -> !(x instanceof ItemEntity))) {
                String key = BuiltInRegistries.ENTITY_TYPE.getKey(ent.getType()).toString();
                if (!key.equals("minecraft:player")) alive.merge(key, 1, Integer::sum);
            }
            for (Map.Entry<String, JsonElement> e : t.getAsJsonObject("expectEntitiesAtLeast").entrySet()) {
                int got = alive.getOrDefault(e.getKey(), 0);
                if (got < e.getValue().getAsInt()) failures.add(e.getKey() + " alive: " + got + " < " + e.getValue().getAsInt());
            }
            // villagers: which jobs they took, and whether they stayed where they were put (trading stalls)
            Map<String, Integer> jobs = new TreeMap<>();
            List<String> moved = new ArrayList<>();
            boolean villagerChecks = t.has("expectEmployed") || t.has("expectStayPut");
            if (villagerChecks) {
                int employed = 0;
                for (net.minecraft.world.entity.npc.villager.Villager v
                        : level.getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class, box)) {
                    String job = String.valueOf(BuiltInRegistries.VILLAGER_PROFESSION.getKey(v.getVillagerData().profession().value()));
                    job = job.replace("minecraft:", "");
                    jobs.merge(job, 1, Integer::sum);
                    if (!job.equals("none") && !job.equals("nitwit")) employed++;
                }
                int want = t.has("expectEmployed") ? t.get("expectEmployed").getAsInt() : 0;
                if (employed < want) failures.add("villagers with a job: " + employed + " < " + want);
                for (int i = 0; i < spawned.size(); i++) {
                    Entity e = spawned.get(i);
                    if (!(e instanceof net.minecraft.world.entity.npc.villager.Villager)) continue;
                    BlockPos r0 = spawnedAt.get(i);                 // relative, as spawned
                    BlockPos r1 = relOf(h, e);
                    if (e.isRemoved() || r0.getX() != r1.getX() || r0.getZ() != r1.getZ()) {
                        moved.add("villager put at " + (r0.getX() - m) + "," + (r0.getY() - m) + "," + (r0.getZ() - m)
                                + (e.isRemoved() ? " is gone" : " is now at " + (r1.getX() - m) + "," + (r1.getY() - m) + "," + (r1.getZ() - m)));
                    }
                }
                if (t.has("expectStayPut") && !moved.isEmpty()) failures.add("villagers left their place: " + moved.get(0));
            }
            // builds with a working part (the blacksmith's smelter): the building itself must also still be as designed
            List<String> placement = t.has("checkPlacement") ? placementProblems(h, palette, blocks, m) : List.of();
            if (!placement.isEmpty()) failures.add("changed after placement: " + placement.get(0)
                    + (placement.size() > 1 ? " (and " + (placement.size() - 1) + " more)" : ""));
            Map<String, Integer> loose = new TreeMap<>();
            for (ItemEntity ie : level.getEntitiesOfClass(ItemEntity.class, box)) {
                loose.merge(BuiltInRegistries.ITEM.getKey(ie.getItem().getItem()).toString(), ie.getItem().getCount(), Integer::sum);
            }
            Map<String, Object> result = baseResult(designId, spec);
            result.put("kind", "farm");
            result.put("ticks", ticks);
            result.put("warmupTicks", warm);
            result.put("passed", failures.isEmpty());
            result.put("collected", made);
            result.put("outputPerHour", perHour);
            result.put("entitiesAtEnd", alive);
            result.put("itemsLyingAround", loose);
            result.put("failures", failures);
            if (t.has("checkPlacement")) result.put("placementProblems", placement);
            result.put("mobsAppeared", appeared);
            if (villagerSamples[0] > 0) {
                Map<String, Object> vs = new LinkedHashMap<>();
                vs.put("samplesWithAVillagerAwake", villagerSamples[0]);
                vs.put("samplesWithAVillagerScared", villagerSamples[1]);
                result.put("villagers", vs);
            }
            if (villagerChecks) {
                result.put("villagerJobs", jobs);
                result.put("villagersMoved", moved);
            }
            result.put("newMobs", newMobs);
            result.put("lostMobs", lostMobs);
            result.put("trace", trace);
            result.put("summary", "Ran " + ticks + " ticks (" + String.format("%.0f", ticks / 1200.0) + " minutes of play, "
                    + String.format("%.1f", ticks / 24000.0) + " in-game days)"
                    + (warm > 0 ? " after " + warm + " warm-up ticks" : "") + "; collected " + made);
            writeResult(designId, result);
            if (failures.isEmpty()) h.succeed();
            else h.fail("farm output too low: " + String.join("; ", failures));
        });
    }

    /** One progress line: container contents, living mobs, sleeping/panicking villagers, loose items. */
    private static String snapshot(GameTestHelper h, List<BlockPos> collect, int m) {
        Map<String, Integer> mobs = new TreeMap<>();
        int sleeping = 0, panic = 0;
        for (LivingEntity e : h.getLevel().getEntitiesOfClass(LivingEntity.class, h.getBounds())) {
            if (e instanceof net.minecraft.world.entity.player.Player) continue;
            mobs.merge(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath(), 1, Integer::sum);
            if (e.isSleeping()) sleeping++;
            if (e.getBrain().isActive(Activity.PANIC)) panic++;
        }
        int loose = 0;
        StringBuilder where = new StringBuilder();
        for (ItemEntity ie : h.getLevel().getEntitiesOfClass(ItemEntity.class, h.getBounds())) {
            loose += ie.getItem().getCount();
            if (where.length() < 200) {
                Vec3 r = h.relativeVec(ie.position()).subtract(m, m, m);
                where.append(String.format(" %s@%.2f,%.2f,%.2f(age %d)", BuiltInRegistries.ITEM.getKey(ie.getItem().getItem()).getPath(),
                        r.x, r.y, r.z, ie.getAge()));
            }
        }
        return "stored=" + count(h, collect) + " mobs=" + mobs + " sleeping=" + sleeping + " panicking=" + panic
                + " looseItems=" + loose + (where.length() > 0 ? " [" + where.toString().trim() + "]" : "")
                + " dayTime=" + (h.getLevel().getDefaultClockTime() % 24000) + " at=" + positions(h, m);
    }

    /** Where the first few mobs are (design coordinates); villagers also show whether they know of a hostile mob and,
     *  for each hostile in the test, the squared distance and whether they can see it. */
    private static String positions(GameTestHelper h, int m) {
        List<LivingEntity> all = h.getLevel().getEntitiesOfClass(LivingEntity.class, h.getBounds(),
                e -> !(e instanceof net.minecraft.world.entity.player.Player));
        List<LivingEntity> hostiles = all.stream().filter(e -> e instanceof net.minecraft.world.entity.monster.Enemy).toList();
        StringBuilder b = new StringBuilder("[");
        int n = 0;
        for (LivingEntity e : all) {
            if (n++ >= 8) { b.append(" ..."); break; }
            Vec3 r = h.relativeVec(e.position()).subtract(m, m, m);
            b.append(String.format(" %s@%.1f,%.2f,%.1f", BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath(), r.x, r.y, r.z));
            if (e instanceof net.minecraft.world.entity.npc.villager.Villager v) {
                b.append(v.getBrain().hasMemoryValue(net.minecraft.world.entity.ai.memory.MemoryModuleType.NEAREST_HOSTILE) ? "+H" : "-H");
                for (LivingEntity z : hostiles) {
                    b.append(String.format("/d2=%.0f,%s", z.distanceToSqr(v), v.hasLineOfSight(z) ? "LOS" : "blocked"));
                }
            }
        }
        return b.append(" ]").toString();
    }

    private static Map<String, Integer> count(GameTestHelper h, List<BlockPos> containers) {
        Map<String, Integer> out = new TreeMap<>();
        for (BlockPos p : containers) {
            BlockEntity be = h.getLevel().getBlockEntity(h.absolutePos(p));
            if (be instanceof Container c) {
                for (int i = 0; i < c.getContainerSize(); i++) {
                    ItemStack s = c.getItem(i);
                    if (!s.isEmpty()) out.merge(BuiltInRegistries.ITEM.getKey(s.getItem()).toString(), s.getCount(), Integer::sum);
                }
            }
        }
        return out;
    }

    private static void writeResult(String id, Map<String, Object> result) {
        String dir = System.getProperty("altoclef.library.results");
        if (dir == null) return;
        try {
            Path p = Path.of(dir).resolve(id + ".json");
            Files.createDirectories(p.getParent());
            Files.writeString(p, GSON.toJson(result) + "\n");
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}

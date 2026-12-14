package altoclef.schemgen.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the game test does with a farm: which mobs to bring in, which items to load into
 * dispensers, how long to run, where the collection chests are and what must arrive there.
 * Positions are relative to the design's own origin.
 */
public final class TestSpec {
    /** Mob to spawn: entity id, block position, and options. */
    public record Mob(String type, int x, int y, int z, int count, boolean persistent, boolean baby, String note) {
    }

    /** Item stack to put into a container (dispenser shears, bottles, fuel...). */
    public record Load(int x, int y, int z, String item, int count) {
    }

    public final List<Mob> mobs = new ArrayList<>();
    public final List<Load> loads = new ArrayList<>();
    /** Containers whose contents count as output (chests, barrels, hoppers). */
    public final List<int[]> collect = new ArrayList<>();
    /** Item id -> minimum count needed for the test to pass. */
    public final Map<String, Integer> expectAtLeast = new LinkedHashMap<>();
    /** Items counted for output per hour (subset of what arrives); empty = all. */
    public final List<String> countItems = new ArrayList<>();
    /** Game ticks to run after setup (72000 = one in-game hour). */
    public int ticks = 72000;
    /** Ticks before counting starts (output collected during warm-up is discarded). */
    public int warmupTicks = 0;
    /** Air margin around the farm inside the test area (blocks). */
    public int margin = 4;
    /** Spawn a mock player at this relative position (needed for natural spawning). */
    public int[] playerAt;
    /** Free text for the README / results file. */
    public String method;
    /** Also count iron golems/villagers etc. alive at the end ("minecraft:villager" -> min count). */
    public final Map<String, Integer> expectEntitiesAtLeast = new LinkedHashMap<>();
    /** Plants the player bonemeals until fully grown at the start (stems, crops), like a player would. */
    public final List<int[]> bonemeal = new ArrayList<>();
    /** Villagers that must have taken a job (profession other than none/nitwit) by the end (0 = not checked). */
    public int expectEmployed = 0;
    /** Every villager spawned for the test must still stand on the block column it was put in. */
    public boolean expectStayPut = false;
    /** Also check, at the end, that every block is still as designed and nothing was dropped (builds with a test). */
    public boolean checkPlacement = false;
    /** Write a progress line to the results file every this many ticks (0 = never). */
    public int traceEvery = 6000;

    /** Every position turned a quarter turn clockwise, for a design of z-length l (see {@link Rotation}). */
    public void rotateCW(int l) {
        List<Mob> m = new ArrayList<>(mobs);
        mobs.clear();
        for (Mob o : m) {
            int[] p = Rotation.cw(o.x(), o.y(), o.z(), l);
            mobs.add(new Mob(o.type(), p[0], p[1], p[2], o.count(), o.persistent(), o.baby(), o.note()));
        }
        List<Load> ld = new ArrayList<>(loads);
        loads.clear();
        for (Load o : ld) {
            int[] p = Rotation.cw(o.x(), o.y(), o.z(), l);
            loads.add(new Load(p[0], p[1], p[2], o.item(), o.count()));
        }
        collect.replaceAll(c -> Rotation.cw(c[0], c[1], c[2], l));
        bonemeal.replaceAll(c -> Rotation.cw(c[0], c[1], c[2], l));
        if (playerAt != null) playerAt = Rotation.cw(playerAt[0], playerAt[1], playerAt[2], l);
    }

    public TestSpec mob(String type, int x, int y, int z) {
        mobs.add(new Mob(BlockRegistry.ns(type), x, y, z, 1, true, false, null));
        return this;
    }

    public TestSpec mob(String type, int x, int y, int z, int count, boolean persistent, boolean baby) {
        mobs.add(new Mob(BlockRegistry.ns(type), x, y, z, count, persistent, baby, null));
        return this;
    }

    public TestSpec load(int x, int y, int z, String item, int count) {
        loads.add(new Load(x, y, z, BlockRegistry.ns(item), count));
        return this;
    }

    public TestSpec collect(int x, int y, int z) {
        collect.add(new int[]{x, y, z});
        return this;
    }

    public TestSpec bonemeal(int x, int y, int z) {
        bonemeal.add(new int[]{x, y, z});
        return this;
    }

    public TestSpec expect(String item, int min) {
        expectAtLeast.put(BlockRegistry.ns(item), min);
        return this;
    }
}

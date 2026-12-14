package altoclef.schemgen.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** One library entry: metadata + blocks + (for farms) how to test it. */
public final class Design {
    public final String id;
    public String name;
    public String category; // farm | build | decoration | utility
    public final List<String> tags = new ArrayList<>();
    public String description;
    /** One plain sentence on how to start it; added to the index description as "To start: ...". */
    public String startSummary;
    public final List<String> requirements = new ArrayList<>();
    public String difficulty = "easy";
    /** Plain-language start steps for the README. */
    public final List<String> howToStart = new ArrayList<>();
    /** Extra notes for the README (what it does, tips). */
    public final List<String> notes = new ArrayList<>();
    /** Estimated output per hour when no game test covers this farm. */
    public final Map<String, Integer> estimatedOutputPerHour = new LinkedHashMap<>();
    /** How the estimate was made (README). */
    public String estimateNote;
    /** If set, the farm cannot be game-tested; reason goes to README/DECISIONS. */
    public String designOnlyReason;
    public Grid grid;
    /** Block entity data keyed by "x,y,z" (sign text, container contents shown in the schematic). */
    public final Map<String, Map<String, Object>> blockEntities = new LinkedHashMap<>();
    public TestSpec test;
    /** Group id for size variants ("well" for well-small/well-large). */
    public String family;
    public String sizeLabel;

    public Design(String id, String name, String category) {
        this.id = id;
        this.name = name;
        this.category = category;
    }

    public Design tags(String... t) {
        tags.addAll(List.of(t));
        return this;
    }

    public Design requires(String... r) {
        requirements.addAll(List.of(r));
        return this;
    }

    public Design start(String... steps) {
        howToStart.addAll(List.of(steps));
        return this;
    }

    public Design note(String... n) {
        notes.addAll(List.of(n));
        return this;
    }

    public static String key(int x, int y, int z) {
        return x + "," + y + "," + z;
    }

    public int[] size() {
        return new int[]{grid.w, grid.h, grid.l};
    }
}

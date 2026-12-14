package altoclef.schemgen.core;

import altoclef.schemgen.util.Json;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Every block and item of Minecraft 26.4, read from the game's own data-generator reports
 * ({@code blocks.json}, {@code registries.json}). Used to validate every block state a design
 * writes and to complete partial states with the game's defaults.
 */
public final class BlockRegistry {
    /** block id -> (property -> allowed values), in the game's property order. */
    private final Map<String, LinkedHashMap<String, List<String>>> properties = new HashMap<>();
    /** block id -> default property values. */
    private final Map<String, Map<String, String>> defaults = new HashMap<>();
    private final Set<String> items = new HashSet<>();
    private final Set<String> entities = new HashSet<>();
    private final Map<String, String> canonicalCache = new HashMap<>();

    public static BlockRegistry load(Path reportsDir) throws IOException {
        BlockRegistry r = new BlockRegistry();
        Map<String, Object> blocks = Json.obj(Json.parse(Files.readString(reportsDir.resolve("blocks.json"))));
        for (Map.Entry<String, Object> e : blocks.entrySet()) {
            Map<String, Object> def = Json.obj(e.getValue());
            LinkedHashMap<String, List<String>> props = new LinkedHashMap<>();
            Object p = def.get("properties");
            if (p != null) {
                for (Map.Entry<String, Object> pe : Json.obj(p).entrySet()) {
                    @SuppressWarnings("unchecked")
                    List<String> vals = (List<String>) (List<?>) Json.arr(pe.getValue());
                    props.put(pe.getKey(), vals);
                }
            }
            r.properties.put(e.getKey(), props);
            Map<String, String> dflt = new HashMap<>();
            for (Object st : Json.arr(def.get("states"))) {
                Map<String, Object> state = Json.obj(st);
                if (Boolean.TRUE.equals(state.get("default"))) {
                    Object sp = state.get("properties");
                    if (sp != null) {
                        for (Map.Entry<String, Object> pe : Json.obj(sp).entrySet()) {
                            dflt.put(pe.getKey(), (String) pe.getValue());
                        }
                    }
                }
            }
            r.defaults.put(e.getKey(), dflt);
        }
        Map<String, Object> regs = Json.obj(Json.parse(Files.readString(reportsDir.resolve("registries.json"))));
        for (String key : Json.obj(Json.obj(regs.get("minecraft:item")).get("entries")).keySet()) {
            r.items.add(key);
        }
        for (String key : Json.obj(Json.obj(regs.get("minecraft:entity_type")).get("entries")).keySet()) {
            r.entities.add(key);
        }
        return r;
    }

    public boolean isBlock(String id) {
        return properties.containsKey(ns(id));
    }

    public boolean isItem(String id) {
        return items.contains(ns(id));
    }

    public boolean isEntity(String id) {
        return entities.contains(ns(id));
    }

    public Map<String, List<String>> propertiesOf(String id) {
        return properties.get(ns(id));
    }

    public static String ns(String id) {
        return id.indexOf(':') >= 0 ? id : "minecraft:" + id;
    }

    /**
     * Returns the full canonical state string ("minecraft:id[a=1,b=2]", every property present,
     * game property order). Throws if the block or any property/value does not exist in 26.4.
     */
    public String canonical(String state) {
        String cached = canonicalCache.get(state);
        if (cached != null) return cached;
        BlockStateString p = BlockStateString.parse(state);
        String id = ns(p.id());
        LinkedHashMap<String, List<String>> props = properties.get(id);
        if (props == null) {
            throw new IllegalArgumentException("Unknown block in 26.4: " + id + " (from '" + state + "')");
        }
        for (Map.Entry<String, String> e : p.props().entrySet()) {
            List<String> allowed = props.get(e.getKey());
            if (allowed == null) {
                throw new IllegalArgumentException("Block " + id + " has no property '" + e.getKey() + "' (from '" + state + "'); has " + props.keySet());
            }
            if (!allowed.contains(e.getValue())) {
                throw new IllegalArgumentException("Block " + id + " property " + e.getKey() + " has no value '" + e.getValue() + "' (allowed " + allowed + ")");
            }
        }
        StringBuilder b = new StringBuilder(id);
        if (!props.isEmpty()) {
            b.append('[');
            boolean first = true;
            Map<String, String> dflt = defaults.get(id);
            for (String k : props.keySet()) {
                if (!first) b.append(',');
                first = false;
                String v = p.props().getOrDefault(k, dflt.get(k));
                b.append(k).append('=').append(v);
            }
            b.append(']');
        }
        String out = b.toString();
        canonicalCache.put(state, out);
        return out;
    }
}

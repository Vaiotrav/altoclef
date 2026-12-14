package altoclef.schemgen.core;

import java.util.LinkedHashMap;
import java.util.Map;

/** A parsed block state string: {@code minecraft:oak_stairs[facing=north,half=bottom]}. */
public record BlockStateString(String id, LinkedHashMap<String, String> props) {
    public static BlockStateString parse(String s) {
        s = s.trim();
        int b = s.indexOf('[');
        LinkedHashMap<String, String> props = new LinkedHashMap<>();
        if (b < 0) {
            return new BlockStateString(BlockRegistry.ns(s), props);
        }
        if (!s.endsWith("]")) throw new IllegalArgumentException("Bad block state: " + s);
        String inner = s.substring(b + 1, s.length() - 1).trim();
        if (!inner.isEmpty()) {
            for (String kv : inner.split(",")) {
                int eq = kv.indexOf('=');
                if (eq < 0) throw new IllegalArgumentException("Bad property '" + kv + "' in " + s);
                props.put(kv.substring(0, eq).trim(), kv.substring(eq + 1).trim());
            }
        }
        return new BlockStateString(BlockRegistry.ns(s.substring(0, b)), props);
    }

    public String get(String key) {
        return props.get(key);
    }

    public String get(String key, String dflt) {
        return props.getOrDefault(key, dflt);
    }

    public String path() {
        return id.substring(id.indexOf(':') + 1);
    }

    public BlockStateString with(String key, String value) {
        LinkedHashMap<String, String> p = new LinkedHashMap<>(props);
        p.put(key, value);
        return new BlockStateString(id, p);
    }

    @Override
    public String toString() {
        if (props.isEmpty()) return id;
        StringBuilder b = new StringBuilder(id).append('[');
        boolean first = true;
        for (Map.Entry<String, String> e : props.entrySet()) {
            if (!first) b.append(',');
            first = false;
            b.append(e.getKey()).append('=').append(e.getValue());
        }
        return b.append(']').toString();
    }
}

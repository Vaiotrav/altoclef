package altoclef.schemgen.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Bill of materials: which items a player/bot must have to place every block of a design.
 * Rules:
 * <ul>
 *   <li>two-block things (doors, beds, tall flowers) count once; double slabs count twice;</li>
 *   <li>wall variants map to their item (wall_torch -> torch, oak_wall_sign -> oak_sign ...);</li>
 *   <li>crops map to what you plant (wheat -> wheat_seeds, melon_stem -> melon_seeds ...);</li>
 *   <li>farmland and dirt paths need dirt (till it with a hoe / flatten it with a shovel);</li>
 *   <li>water: 1 bucket per design (2 if it has 2+ sources: enough for an infinite source to
 *       refill from); lava: one bucket per lava source (lava does not renew);</li>
 *   <li>blocks that cannot be obtained in survival are rejected.</li>
 * </ul>
 */
public final class Materials {
    private Materials() {
    }

    public record Result(Map<String, Integer> items, int waterSources, int lavaSources, List<String> tools) {
    }

    private static final List<String> UNOBTAINABLE = List.of("spawner", "trial_spawner", "vault", "budding_amethyst",
            "reinforced_deepslate", "bedrock", "barrier", "light", "command_block", "chain_command_block",
            "repeating_command_block", "structure_block", "structure_void", "jigsaw", "end_portal", "end_gateway",
            "nether_portal", "end_portal_frame", "petrified_oak_slab", "infested_stone", "test_block", "test_instance_block",
            "moving_piston", "piston_head", "frosted_ice", "farmland_unused");

    public static Result compute(Grid g) {
        Map<String, Integer> items = new TreeMap<>();
        int water = 0, lava = 0;
        List<String> tools = new ArrayList<>();
        for (int y = 0; y < g.h; y++) {
            for (int z = 0; z < g.l; z++) {
                for (int x = 0; x < g.w; x++) {
                    String st = g.get(x, y, z);
                    if (st.equals(Grid.AIR) || st.equals("minecraft:cave_air")) continue;
                    BlockStateString s = BlockStateString.parse(st);
                    String p = s.path();
                    if ("true".equals(s.get("waterlogged"))) water++;
                    if (p.equals("water")) {
                        if ("0".equals(s.get("level"))) water++;
                        continue;
                    }
                    if (p.equals("lava")) {
                        if ("0".equals(s.get("level"))) lava++;
                        continue;
                    }
                    if (p.equals("piston_head") || p.equals("moving_piston")) continue;
                    if (UNOBTAINABLE.contains(p)) {
                        throw new IllegalArgumentException("Block cannot be obtained in survival: " + st + " at " + x + "," + y + "," + z);
                    }
                    if (p.equals("kelp") || p.equals("kelp_plant") || p.equals("seagrass") || p.equals("tall_seagrass")
                            || p.equals("bubble_column")) {
                        water++; // these only exist inside water source blocks
                        if (p.equals("bubble_column")) continue;
                    }
                    for (Map.Entry<String, Integer> e : itemsFor(s).entrySet()) {
                        items.merge(e.getKey(), e.getValue(), Integer::sum);
                    }
                    if (p.equals("farmland") && !tools.contains("a hoe")) tools.add("a hoe");
                    if (p.equals("dirt_path") && !tools.contains("a shovel")) tools.add("a shovel");
                }
            }
        }
        if (water > 0) items.merge("minecraft:water_bucket", water >= 2 ? 2 : 1, Integer::sum);
        if (lava > 0) items.merge("minecraft:lava_bucket", lava, Integer::sum);
        Map<String, Integer> sorted = new LinkedHashMap<>();
        items.entrySet().stream()
                .sorted((a, b) -> b.getValue() != a.getValue().intValue() ? b.getValue() - a.getValue() : a.getKey().compareTo(b.getKey()))
                .forEach(e -> sorted.put(e.getKey(), e.getValue()));
        return new Result(sorted, water, lava, tools);
    }

    private static Map<String, Integer> one(String item) {
        return Map.of(BlockRegistry.ns(item), 1);
    }

    private static final Map<String, Integer> NONE = Map.of();

    /** Items needed to place this one block state. */
    public static Map<String, Integer> itemsFor(BlockStateString s) {
        String p = s.path();
        // halves / parts that come with their other half
        if (s.props().containsKey("half") && (p.endsWith("_door") || isTallPlant(p))) {
            return "lower".equals(s.get("half")) ? one(p) : NONE;
        }
        if (p.endsWith("_bed")) return "foot".equals(s.get("part")) ? one(p) : NONE;
        if (p.equals("tall_seagrass")) return "lower".equals(s.get("half")) ? one("seagrass") : NONE;
        if (p.endsWith("_slab") && "double".equals(s.get("type"))) return Map.of(BlockRegistry.ns(p), 2);
        if (s.props().containsKey("candles")) return Map.of(BlockRegistry.ns(p), Integer.parseInt(s.get("candles")));
        if (p.equals("sea_pickle")) return Map.of("minecraft:sea_pickle", Integer.parseInt(s.get("pickles")));
        if (p.equals("turtle_egg")) return Map.of("minecraft:turtle_egg", Integer.parseInt(s.get("eggs")));
        if (p.equals("snow")) return Map.of("minecraft:snow", Integer.parseInt(s.get("layers")));
        if (p.endsWith("petals") || p.equals("wildflowers") || p.equals("leaf_litter")) {
            String amount = s.get("flower_amount", s.get("segment_amount", "1"));
            return Map.of(BlockRegistry.ns(p), Integer.parseInt(amount));
        }
        // wall-mounted variants
        if (p.equals("wall_torch")) return one("torch");
        if (p.equals("soul_wall_torch")) return one("soul_torch");
        if (p.equals("copper_wall_torch")) return one("copper_torch");
        if (p.equals("redstone_wall_torch")) return one("redstone_torch");
        if (p.endsWith("_wall_hanging_sign")) return one(p.replace("_wall_hanging_sign", "_hanging_sign"));
        if (p.endsWith("_wall_sign")) return one(p.replace("_wall_sign", "_sign"));
        if (p.endsWith("_wall_banner")) return one(p.replace("_wall_banner", "_banner"));
        if (p.endsWith("_wall_head")) return one(p.replace("_wall_head", "_head"));
        if (p.endsWith("_wall_skull")) return one(p.replace("_wall_skull", "_skull"));
        if (p.endsWith("_wall_fan")) return one(p.replace("_wall_fan", "_fan"));
        // plants and crops: what you plant
        switch (p) {
            case "wheat": return one("wheat_seeds");
            case "carrots": return one("carrot");
            case "potatoes": return one("potato");
            case "beetroots": return one("beetroot_seeds");
            case "melon_stem": case "attached_melon_stem": return one("melon_seeds");
            case "pumpkin_stem": case "attached_pumpkin_stem": return one("pumpkin_seeds");
            case "torchflower_crop": return one("torchflower_seeds");
            case "pitcher_crop": return "lower".equals(s.get("half")) ? one("pitcher_pod") : NONE;
            case "sweet_berry_bush": return one("sweet_berries");
            case "cocoa": return one("cocoa_beans");
            case "bamboo_sapling": return one("bamboo");
            case "kelp": case "kelp_plant": return one("kelp");
            case "cave_vines": case "cave_vines_plant": return one("glow_berries");
            case "twisting_vines_plant": return one("twisting_vines");
            case "weeping_vines_plant": return one("weeping_vines");
            case "big_dripleaf_stem": return one("big_dripleaf");
            case "redstone_wire": return one("redstone");
            case "tripwire": return one("string");
            case "farmland": case "dirt_path": return one("dirt");
            case "water_cauldron": case "lava_cauldron": case "powder_snow_cauldron": return one("cauldron");
            case "fire": case "soul_fire": return one("flint_and_steel");
            case "bubble_column": return NONE;
            default: break;
        }
        if (p.startsWith("potted_")) {
            String plant = p.substring("potted_".length());
            if (plant.equals("azalea_bush")) plant = "azalea";
            if (plant.equals("flowering_azalea_bush")) plant = "flowering_azalea";
            Map<String, Integer> m = new LinkedHashMap<>();
            m.put("minecraft:flower_pot", 1);
            m.put(BlockRegistry.ns(plant), 1);
            return m;
        }
        return one(p);
    }

    private static boolean isTallPlant(String p) {
        return switch (p) {
            case "tall_grass", "large_fern", "sunflower", "lilac", "rose_bush", "peony", "pitcher_plant", "small_dripleaf", "tall_dry_grass" -> true;
            default -> false;
        };
    }
}

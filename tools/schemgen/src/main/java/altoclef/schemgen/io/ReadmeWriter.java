package altoclef.schemgen.io;

import altoclef.schemgen.core.Design;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * library/README.md: the catalogue in plain words for players, written from the same designs, index entries and test
 * results as index.json, so the two always agree.
 */
public final class ReadmeWriter {
    private ReadmeWriter() {
    }

    /** One design with its index entry and its (current) game-test result, or null when it has none. */
    public record Item(Design design, Map<String, Object> entry, Map<String, Object> result) {
    }

    private static final String[][] SECTIONS = {
            {"farm", "Farms", "They run by themselves while you are near (within about 100 blocks) and collect into a chest.", "farm"},
            {"utility", "Useful buildings", "Buildings that do a job.", "useful building"},
            {"build", "Buildings", "Original medieval buildings: rough, mossy stone low down, cleaner stone higher up, "
                    + "timber framing and steep wooden roofs.", "building"},
            {"decoration", "Decorations", "Small pieces for paths, yards and streets.", "decoration"}};

    public static String write(List<Item> items) {
        StringBuilder b = new StringBuilder();
        b.append("# AltoClef schematic library\n\n");
        b.append("Farms, buildings and decorations for **Minecraft Java 26.4** that AltoClef can build for you, hands-free. ")
                .append("Every design here was made for this library (nothing is copied from anyone) and is free to use ")
                .append("for anything (CC0).\n\n");
        b.append("## How to get one built\n\n");
        b.append("**With the Autopilot screen:** open the Catalog, pick a design and press **Get it**. A yellow outline shows ")
                .append("where it will go, with its front facing you. Move or turn it if you like, then press **Build here**. ")
                .append("AltoClef gathers what is missing and builds it.\n\n");
        b.append("**With chat commands:**\n\n");
        b.append("1. Download the design's `.litematic` file (the link is in its entry below) into the `schematics` folder ")
                .append("of your Minecraft folder.\n");
        b.append("2. Look at the spot where it should go and type `@schem place <file name>`. Its front faces you.\n");
        b.append("3. Type `@schem confirm`, then `@schem build`.\n\n");
        b.append("The **front** of every design is the side you walk up to: the door, the gate or the collection chest. ")
                .append("The front picture shows that side; the top picture of a building shows its floor plan.\n\n");
        b.append("**Tested** means a game test on a real 26.4 server built the design block by block and checked it: ")
                .append("farms ran for an hour of play and had to fill their chest, buildings had to stay standing with ")
                .append("nothing falling off. Numbers marked *measured* come from those tests.\n\n");

        b.append("## Everything at a glance\n\n");
        b.append("| Name | Kind | Size (wide × high × deep) | Tested | Makes per hour |\n");
        b.append("|---|---|---|---|---|\n");
        for (String[] s : SECTIONS) {
            for (Item it : items) {
                if (!it.design().category.equals(s[0])) continue;
                Design d = it.design();
                b.append("| [").append(d.name).append("](#").append(anchor(d.name)).append(") | ").append(s[3])
                        .append(" | ").append(size(it.entry())).append(" | ").append(testedShort(it.entry()))
                        .append(" | ").append(outputShort(it.entry())).append(" |\n");
            }
        }
        b.append('\n');

        for (String[] s : SECTIONS) {
            List<Item> in = new ArrayList<>();
            for (Item it : items) if (it.design().category.equals(s[0])) in.add(it);
            if (in.isEmpty()) continue;
            b.append("## ").append(s[1]).append("\n\n").append(s[2]).append("\n\n");
            for (Item it : in) entry(b, it);
        }
        b.append("---\n\nMade with the generator in `tools/schemgen` (one small Java program per design). ")
                .append("Why things are the way they are: [DECISIONS.md](DECISIONS.md).\n");
        return b.toString();
    }

    private static void entry(StringBuilder b, Item it) {
        Design d = it.design();
        Map<String, Object> e = it.entry();
        String id = d.id;
        b.append("### ").append(d.name).append("\n\n");
        b.append("<img src=\"previews/").append(id).append("-iso.png\" width=\"340\" alt=\"").append(d.name)
                .append(" seen from above its front corner\"> ");
        b.append("<img src=\"previews/").append(id).append("-front.png\" width=\"220\" alt=\"").append(d.name)
                .append(" from the front\"> ");
        b.append("<img src=\"previews/").append(id).append("-top.png\" width=\"220\" alt=\"").append(d.name)
                .append(d.planCutY >= 0 ? " floor plan" : " from above").append("\">\n\n");
        b.append(d.description).append("\n\n");

        b.append("| | |\n|---|---|\n");
        b.append("| **Size** | ").append(size(e)).append(" |\n");
        if (e.containsKey("outputPerHour")) b.append("| **Makes** | ").append(output(d, e)).append(" |\n");
        List<String> req = strings(e.get("requirements"));
        if (!req.isEmpty()) b.append("| **You also need** | ").append(String.join("<br>", req)).append(" |\n");
        b.append("| **Difficulty** | ").append(e.get("difficulty")).append(" |\n");
        b.append("| **Tested** | ").append(tested(d, e, it.result())).append(" |\n");
        Map<String, Object> files = map(e.get("files"));
        b.append("| **Files** | [").append(id).append(".litematic](").append(files.get("litematic")).append(") · [")
                .append(id).append(".schem](").append(files.get("schem")).append(") |\n\n");

        if (!d.howToStart.isEmpty()) {
            b.append("**How to start**\n\n");
            int n = 1;
            for (String s : d.howToStart) b.append(n++).append(". ").append(s).append('\n');
            b.append('\n');
        }
        if (!d.notes.isEmpty()) {
            b.append("**Good to know**\n\n");
            for (String s : d.notes) b.append("- ").append(s).append('\n');
            b.append('\n');
        }
        Map<String, Object> mats = map(e.get("materials"));
        int total = 0;
        for (Object v : mats.values()) total += ((Number) v).intValue();
        b.append("<details><summary>Materials: ").append(total).append(" items of ").append(mats.size())
                .append(" kinds</summary>\n\n");
        for (Map.Entry<String, Object> m : mats.entrySet()) {
            b.append("- ").append(m.getValue()).append(" × ").append(itemName(m.getKey())).append('\n');
        }
        b.append("\n</details>\n\n");
    }

    // ------------------------------------------------------------------ pieces

    private static String size(Map<String, Object> e) {
        List<?> s = (List<?>) e.get("size");
        return s.get(0) + " × " + s.get(1) + " × " + s.get(2);
    }

    private static String testedShort(Map<String, Object> e) {
        return switch (String.valueOf(e.get("verified"))) {
            case "gametest" -> "yes";
            case "design-only" -> "can't be (see entry)";
            default -> "not yet";
        };
    }

    private static String outputShort(Map<String, Object> e) {
        if (!e.containsKey("outputPerHour")) return "";
        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, Object> o : map(e.get("outputPerHour")).entrySet()) {
            int n = ((Number) o.getValue()).intValue();
            parts.add(n + " " + plural(itemName(o.getKey()), n));
        }
        return String.join(", ", parts) + ("gametest".equals(e.get("outputSource")) ? "" : " (estimate)");
    }

    private static String output(Design d, Map<String, Object> e) {
        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, Object> o : map(e.get("outputPerHour")).entrySet()) {
            int n = ((Number) o.getValue()).intValue();
            String s = n + " " + plural(itemName(o.getKey()), n);
            parts.add(parts.isEmpty() ? "**" + s + "**" : s);
        }
        String what = "about " + join(parts) + " an hour";
        if ("gametest".equals(e.get("outputSource"))) return what + " (*measured* in the game test)";
        return what + " (worked out, not measured" + (d.estimateNote != null ? ": " + d.estimateNote : "") + ")";
    }

    private static String tested(Design d, Map<String, Object> e, Map<String, Object> r) {
        String v = String.valueOf(e.get("verified"));
        if (v.equals("gametest")) {
            String method = d.test != null && d.test.method != null ? d.test.method : null;
            if (d.category.equals("farm") && r != null) {
                int ticks = ((Number) r.getOrDefault("ticks", 0)).intValue();
                int warm = ((Number) r.getOrDefault("warmupTicks", 0)).intValue();
                String how = method != null ? method : "Built block by block in a test world and run for " + duration(ticks)
                        + (warm > 0 ? ", after " + duration(warm) + " to get going" : "") + ".";
                List<String> got = new ArrayList<>();
                Object c = r.get("collected");
                if (c instanceof Map<?, ?> m) {
                    for (Map.Entry<?, ?> x : m.entrySet()) {
                        int n = ((Number) x.getValue()).intValue();
                        got.add(n + " " + plural(itemName(String.valueOf(x.getKey())), n));
                    }
                }
                return "**Yes.** " + how + (got.isEmpty() ? "" : " In that time " + join(got) + " reached the chest.");
            }
            if (method != null) return "**Yes.** " + method + " It passed.";
            return "**Yes.** Built block by block in a test world; 30 seconds later every block was still in place and "
                    + "nothing had fallen off.";
        }
        if (v.equals("design-only")) return "Can't be tested automatically: " + d.designOnlyReason;
        return "Not tested yet.";
    }

    /** Game ticks as play time: 72000 -> "an hour of play", 6000 -> "5 minutes of play". */
    static String duration(int ticks) {
        int min = Math.round(ticks / 1200f);
        if (min % 60 == 0 && min > 0) return min == 60 ? "an hour of play" : (min / 60) + " hours of play";
        return min + " minutes of play";
    }

    private static final Set<String> UNCOUNTABLE = Set.of("sugar cane", "kelp", "cobblestone", "stone", "dirt", "sand",
            "gravel", "glass", "andesite", "diorite", "granite", "mossy cobblestone", "oak leaves", "spruce leaves",
            "redstone", "bamboo");

    static String plural(String name, int n) {
        if (n == 1 || UNCOUNTABLE.contains(name) || name.endsWith("s")) return name;
        if (name.endsWith("y") && !name.endsWith("ey")) return name.substring(0, name.length() - 1) + "ies";
        if (name.endsWith("ch") || name.endsWith("sh") || name.endsWith("x")) return name + "es";
        return name + "s";
    }

    static String itemName(String id) {
        String s = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        return s.replace('_', ' ');
    }

    private static String join(List<String> parts) {
        if (parts.size() <= 1) return parts.isEmpty() ? "" : parts.get(0);
        return String.join(", ", parts.subList(0, parts.size() - 1)) + " and " + parts.get(parts.size() - 1);
    }

    /** GitHub's heading anchor: lower case, spaces to dashes, most punctuation dropped. */
    static String anchor(String heading) {
        StringBuilder a = new StringBuilder();
        for (char c : heading.toLowerCase().toCharArray()) {
            if (Character.isLetterOrDigit(c) || c == '-' || c == '_') a.append(c);
            else if (c == ' ') a.append('-');
        }
        return a.toString();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object o) {
        return (Map<String, Object>) o;
    }

    private static List<String> strings(Object o) {
        List<String> out = new ArrayList<>();
        if (o instanceof List<?> l) for (Object x : l) out.add(String.valueOf(x));
        return out;
    }
}

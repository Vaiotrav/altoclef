package altoclef.schemgen.io;

import altoclef.schemgen.core.Design;
import altoclef.schemgen.core.Materials;
import altoclef.schemgen.util.Json;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * library/index.json in the format shared with the autopilot Catalog (format 1). Key order and
 * field set follow the agreed example exactly; non-farm entries leave out the farm-only
 * fields outputPerHour and outputSource.
 */
public final class IndexWriter {
    private IndexWriter() {
    }

    /** Verification result for one design (from library/verification/<id>.json), or null. */
    public record Verification(boolean passed, Map<String, Integer> outputPerHour, String summary) {
    }

    public static String folderFor(String category) {
        return switch (category) {
            case "farm" -> "farms";
            case "build" -> "builds";
            case "decoration" -> "decorations";
            default -> "utility";
        };
    }

    public static Map<String, Object> entry(Design d, Materials.Result mats, Verification v) {
        Map<String, Object> e = new LinkedHashMap<>();
        String folder = folderFor(d.category);
        e.put("id", d.id);
        e.put("name", d.name);
        e.put("category", d.category);
        e.put("tags", new ArrayList<>(d.tags));
        e.put("description", d.startSummary == null ? d.description : d.description + " To start: " + d.startSummary);
        Map<String, Object> files = new LinkedHashMap<>();
        files.put("litematic", folder + "/" + d.id + ".litematic");
        files.put("schem", folder + "/" + d.id + ".schem");
        e.put("files", files);
        e.put("size", List.of(d.grid.w, d.grid.h, d.grid.l));
        e.put("materials", new LinkedHashMap<>(mats.items()));
        List<String> req = new ArrayList<>(d.requirements);
        for (String tool : mats.tools()) {
            String r = "Bring " + tool;
            if (req.stream().noneMatch(x -> x.toLowerCase().contains(tool.substring(2)))) req.add(r);
        }
        e.put("requirements", req);
        boolean farm = d.category.equals("farm");
        boolean tested = v != null && v.passed();
        if (farm) {
            Map<String, Integer> out;
            String source;
            if (tested && v.outputPerHour() != null && !v.outputPerHour().isEmpty()) {
                out = v.outputPerHour();
                source = "gametest";
            } else {
                out = d.estimatedOutputPerHour;
                source = "estimate";
            }
            e.put("outputPerHour", new LinkedHashMap<>(out));
            e.put("outputSource", source);
        }
        e.put("difficulty", d.difficulty);
        String verified;
        if (tested) verified = "gametest";
        else if (d.designOnlyReason != null) verified = "design-only";
        else verified = "untested";
        e.put("verified", verified);
        Map<String, Object> previews = new LinkedHashMap<>();
        previews.put("front", "previews/" + d.id + "-front.png");
        previews.put("top", "previews/" + d.id + "-top.png");
        previews.put("iso", "previews/" + d.id + "-iso.png");
        e.put("previews", previews);
        e.put("author", SchematicWriters.AUTHOR);
        e.put("license", "CC0-1.0");
        e.put("minecraft", "26.4");
        e.put("sourceUrl", null);
        return e;
    }

    public static String write(List<Map<String, Object>> entries) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("format", 1);
        root.put("entries", entries);
        return Json.write(root);
    }
}

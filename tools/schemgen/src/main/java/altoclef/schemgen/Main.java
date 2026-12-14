package altoclef.schemgen;

import altoclef.schemgen.core.BlockRegistry;
import altoclef.schemgen.core.Design;
import altoclef.schemgen.core.Materials;
import altoclef.schemgen.core.TestSpec;
import altoclef.schemgen.designs.Library;
import altoclef.schemgen.io.GameTestExport;
import altoclef.schemgen.io.IndexWriter;
import altoclef.schemgen.io.ReadmeWriter;
import altoclef.schemgen.io.SchematicWriters;
import altoclef.schemgen.render.ModelBank;
import altoclef.schemgen.render.Renderer;
import altoclef.schemgen.util.Json;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipFile;

/** Builds the whole library: schematics, previews, game-test data and index.json. */
public final class Main {
    public static void main(String[] args) throws Exception {
        Map<String, String> a = new LinkedHashMap<>();
        Set<String> flags = new HashSet<>();
        for (int i = 0; i < args.length; i++) {
            if (args[i].startsWith("--") && i + 1 < args.length && !args[i + 1].startsWith("--")) {
                a.put(args[i].substring(2), args[++i]);
            } else if (args[i].startsWith("--")) {
                flags.add(args[i].substring(2));
            }
        }
        Path library = Path.of(a.get("library"));
        Path gtData = Path.of(a.get("gametest-data"));
        Path gtSrc = Path.of(a.get("gametest-src"));
        BlockRegistry reg = BlockRegistry.load(Path.of(a.get("reports")));
        Set<String> only = a.containsKey("only") ? Set.of(a.get("only").split(",")) : null;
        boolean previews = !flags.contains("no-previews");

        List<Design> designs = Library.all(reg);
        Set<String> ids = new HashSet<>();
        for (Design d : designs) {
            if (!ids.add(d.id)) throw new IllegalStateException("duplicate id " + d.id);
        }
        if (only != null) {
            for (String o : only) if (!ids.contains(o)) throw new IllegalArgumentException("unknown design " + o);
        }

        try (ZipFile jar = new ZipFile(new File(a.get("client-jar")))) {
            Renderer renderer = new Renderer(new ModelBank(jar));
            for (Design d : designs) {
                Materials.Result mats = validate(reg, d);
                if (only != null && !only.contains(d.id)) continue;
                long t0 = System.currentTimeMillis();
                String folder = IndexWriter.folderFor(d.category);
                Files.createDirectories(library.resolve(folder));
                Files.createDirectories(library.resolve("previews"));
                int[] lmPreview = null;
                if (previews) {
                    BufferedImage[] imgs = renderer.renderAll(d.grid, 900, d.planCutY);
                    String[] names = {"front", "top", "iso"};
                    for (int k = 0; k < 3; k++) {
                        ImageIO.write(imgs[k], "png", library.resolve("previews").resolve(d.id + "-" + names[k] + ".png").toFile());
                    }
                    lmPreview = Renderer.litematicaPreview(imgs[2]);
                }
                Files.write(library.resolve(folder).resolve(d.id + ".litematic"), SchematicWriters.litematic(d, lmPreview));
                Files.write(library.resolve(folder).resolve(d.id + ".schem"), SchematicWriters.sponge(d));
                GameTestExport.write(d, gtData);
                System.out.printf("  %-28s %3dx%3dx%3d  %5d blocks  %d ms%n", d.id, d.grid.w, d.grid.h, d.grid.l,
                        d.grid.countNonAir(), System.currentTimeMillis() - t0);
                if (mats.waterSources() > 0 || mats.lavaSources() > 0) {
                    System.out.printf("      water sources %d, lava sources %d%n", mats.waterSources(), mats.lavaSources());
                }
            }
        }
        GameTestExport.writeTestClass(designs, gtSrc);

        // index.json for every design, with game-test results where they match the current design
        List<Map<String, Object>> entries = new ArrayList<>();
        List<ReadmeWriter.Item> readme = new ArrayList<>();
        for (Design d : designs) {
            Map<String, Object> e = IndexWriter.entry(d, Materials.compute(d.grid), verification(library, d));
            entries.add(e);
            readme.add(new ReadmeWriter.Item(d, e, currentResult(library, d)));
        }
        Files.writeString(library.resolve("index.json"), IndexWriter.write(entries));
        Files.writeString(library.resolve("README.md"), ReadmeWriter.write(readme));
        System.out.println("Wrote " + entries.size() + " entries to " + library.resolve("index.json") + " and README.md");
    }

    /** The design's game-test result file, if it was made for the design as it is now; else null. */
    private static Map<String, Object> currentResult(Path library, Design d) throws Exception {
        Path f = library.resolve("verification").resolve(d.id + ".json");
        if (!Files.exists(f)) return null;
        Map<String, Object> r = Json.obj(Json.parse(Files.readString(f)));
        return GameTestExport.hash(d).equals(r.get("hash")) ? r : null;
    }

    private static IndexWriter.Verification verification(Path library, Design d) throws Exception {
        Path f = library.resolve("verification").resolve(d.id + ".json");
        if (!Files.exists(f)) return null;
        Map<String, Object> r = Json.obj(Json.parse(Files.readString(f)));
        if (!GameTestExport.hash(d).equals(r.get("hash"))) {
            System.out.println("  (stale game-test result for " + d.id + ": design changed since the test ran)");
            return null;
        }
        Map<String, Integer> perHour = new LinkedHashMap<>();
        Object ph = r.get("outputPerHour");
        if (ph != null) {
            for (Map.Entry<String, Object> e : Json.obj(ph).entrySet()) perHour.put(e.getKey(), ((Number) e.getValue()).intValue());
        }
        return new IndexWriter.Verification(Boolean.TRUE.equals(r.get("passed")), perHour, (String) r.get("summary"));
    }

    /** Fails loudly on anything a player could not build or the index could not describe. */
    private static Materials.Result validate(BlockRegistry reg, Design d) {
        if (d.name == null || d.description == null || d.category == null) throw new IllegalStateException(d.id + ": missing metadata");
        if (!List.of("farm", "build", "decoration", "utility").contains(d.category)) throw new IllegalStateException(d.id + ": bad category");
        if (!List.of("easy", "medium", "hard").contains(d.difficulty)) throw new IllegalStateException(d.id + ": bad difficulty");
        if (!d.id.matches("[a-z0-9-]+")) throw new IllegalStateException("bad id " + d.id);
        Materials.Result mats = Materials.compute(d.grid);
        for (String item : mats.items().keySet()) {
            if (!reg.isItem(item)) throw new IllegalStateException(d.id + ": material is not an item in 26.4: " + item);
        }
        for (String item : d.estimatedOutputPerHour.keySet()) {
            if (!reg.isItem(item)) throw new IllegalStateException(d.id + ": output is not an item: " + item);
        }
        TestSpec t = d.test;
        if (t != null) {
            for (TestSpec.Mob m : t.mobs) {
                if (!reg.isEntity(m.type())) throw new IllegalStateException(d.id + ": unknown entity " + m.type());
                if (!d.grid.inside(m.x(), m.y(), m.z())) throw new IllegalStateException(d.id + ": mob outside the design " + m);
                if (!d.grid.isAir(m.x(), m.y(), m.z()) && !d.grid.id(m.x(), m.y(), m.z()).equals("minecraft:water")
                        && !d.grid.id(m.x(), m.y(), m.z()).endsWith("_bed") && !d.grid.id(m.x(), m.y(), m.z()).endsWith("carpet")) {
                    throw new IllegalStateException(d.id + ": mob spawns inside a block " + m + " = " + d.grid.get(m.x(), m.y(), m.z()));
                }
            }
            for (TestSpec.Load l : t.loads) {
                if (!reg.isItem(l.item())) throw new IllegalStateException(d.id + ": unknown item " + l.item());
            }
            for (int[] c : t.collect) {
                String id = d.grid.id(c[0], c[1], c[2]);
                if (!(id.endsWith("chest") || id.endsWith("barrel") || id.endsWith("hopper") || id.endsWith("shulker_box"))) {
                    throw new IllegalStateException(d.id + ": collect position is not a container: " + id);
                }
            }
            for (String item : t.expectAtLeast.keySet()) {
                if (!reg.isItem(item)) throw new IllegalStateException(d.id + ": unknown expected item " + item);
            }
        }
        return mats;
    }
}

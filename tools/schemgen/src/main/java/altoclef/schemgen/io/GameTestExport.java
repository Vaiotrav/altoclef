package altoclef.schemgen.io;

import altoclef.schemgen.core.Design;
import altoclef.schemgen.core.Grid;
import altoclef.schemgen.core.TestSpec;
import altoclef.schemgen.util.Json;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Writes what the game-test mod needs: an (empty) structure per design that only sets the test
 * area, a JSON spec with every block, the mobs and items to add and what to count, and the Java
 * source of one @GameTest method per design.
 */
public final class GameTestExport {
    private GameTestExport() {
    }

    /** Ticks used by the placement check of builds and decorations. */
    public static final int BUILD_CHECK_TICKS = 600;

    /** Version of the test procedure in the game-test mod (placement order, what is measured). Raising it marks every
     *  stored result as stale, so all designs are tested again. 2: signs, torches and redstone go in before the liquids. */
    public static final int PROCEDURE = 2;

    public static String hash(Design d) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            Grid g = d.grid;
            md.update(("procedure " + PROCEDURE + ";").getBytes(StandardCharsets.UTF_8));
            md.update((g.w + "x" + g.h + "x" + g.l).getBytes(StandardCharsets.UTF_8));
            for (int y = 0; y < g.h; y++)
                for (int z = 0; z < g.l; z++)
                    for (int x = 0; x < g.w; x++)
                        md.update((g.get(x, y, z) + ";").getBytes(StandardCharsets.UTF_8));
            if (d.test != null) md.update(Json.write(testJson(d.test)).getBytes(StandardCharsets.UTF_8));
            byte[] h = md.digest();
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 8; i++) b.append(String.format("%02x", h[i]));
            return b.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Map<String, Object> testJson(TestSpec t) {
        Map<String, Object> m = new LinkedHashMap<>();
        List<Object> mobs = new ArrayList<>();
        for (TestSpec.Mob mob : t.mobs) {
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("type", mob.type());
            o.put("pos", List.of(mob.x(), mob.y(), mob.z()));
            o.put("count", mob.count());
            o.put("persistent", mob.persistent());
            o.put("baby", mob.baby());
            mobs.add(o);
        }
        m.put("mobs", mobs);
        List<Object> loads = new ArrayList<>();
        for (TestSpec.Load l : t.loads) {
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("pos", List.of(l.x(), l.y(), l.z()));
            o.put("item", l.item());
            o.put("count", l.count());
            loads.add(o);
        }
        m.put("loads", loads);
        List<Object> collect = new ArrayList<>();
        for (int[] c : t.collect) collect.add(List.of(c[0], c[1], c[2]));
        m.put("collect", collect);
        m.put("expectAtLeast", new LinkedHashMap<>(t.expectAtLeast));
        m.put("expectEntitiesAtLeast", new LinkedHashMap<>(t.expectEntitiesAtLeast));
        m.put("countItems", new ArrayList<>(t.countItems));
        m.put("ticks", t.ticks);
        m.put("warmupTicks", t.warmupTicks);
        m.put("playerAt", t.playerAt == null ? null : List.of(t.playerAt[0], t.playerAt[1], t.playerAt[2]));
        List<Object> bm = new ArrayList<>();
        for (int[] b : t.bonemeal) bm.add(List.of(b[0], b[1], b[2]));
        m.put("bonemeal", bm);
        m.put("traceEvery", t.traceEvery);
        // only when used, so adding these checks did not change the hash (and staleness) of older tests
        if (t.expectEmployed > 0) m.put("expectEmployed", t.expectEmployed);
        if (t.expectStayPut) m.put("expectStayPut", true);
        if (t.checkPlacement) m.put("checkPlacement", true);
        return m;
    }

    public static int margin(Design d) {
        return d.test != null ? d.test.margin : 2;
    }

    public static int maxTicks(Design d) {
        return d.test != null ? d.test.ticks + d.test.warmupTicks + 400 : BUILD_CHECK_TICKS + 200;
    }

    public static void write(Design d, Path outDir) throws IOException {
        int m = margin(d);
        Grid g = d.grid;
        Path structure = outDir.resolve("structure").resolve(d.id + ".nbt");
        Files.createDirectories(structure.getParent());
        Files.write(structure, SchematicWriters.emptyStructure(g.w + 2 * m, g.h + 2 * m, g.l + 2 * m));

        Map<String, Object> spec = new LinkedHashMap<>();
        spec.put("id", d.id);
        spec.put("category", d.category);
        spec.put("hash", hash(d));
        spec.put("margin", m);
        spec.put("size", List.of(g.w, g.h, g.l));
        int[] remap = new int[g.paletteSize()];
        List<String> palette = g.usedPalette(remap);
        spec.put("palette", palette);
        List<Object> blocks = new ArrayList<>();
        for (int y = 0; y < g.h; y++)
            for (int z = 0; z < g.l; z++)
                for (int x = 0; x < g.w; x++) {
                    int v = remap[g.rawAt(x, y, z)];
                    if (v != 0) blocks.add(List.of(x, y, z, v));
                }
        spec.put("blocks", blocks);
        Map<String, Object> bes = new HashMap<>(d.blockEntities);
        spec.put("blockEntities", bes.isEmpty() ? Map.of() : new LinkedHashMap<>(d.blockEntities));
        spec.put("test", d.test == null ? null : testJson(d.test));
        spec.put("checkTicks", BUILD_CHECK_TICKS);
        Path specFile = outDir.resolve("specs").resolve(d.id + ".json");
        Files.createDirectories(specFile.getParent());
        Files.writeString(specFile, Json.write(spec));
    }

    public static void writeTestClass(List<Design> designs, Path srcDir) throws IOException {
        StringBuilder b = new StringBuilder();
        b.append("package altoclef.library.gametest;\n\n");
        b.append("import net.fabricmc.fabric.api.gametest.v1.GameTest;\n");
        b.append("import net.minecraft.gametest.framework.GameTestHelper;\n\n");
        b.append("/** Generated by schemgen: one game test per library design. Do not edit. */\n");
        b.append("public class LibraryTests {\n");
        for (Design d : designs) {
            String method = d.id.replace('-', '_');
            b.append("    @GameTest(structure = \"altoclef_library:").append(d.id).append("\", maxTicks = ").append(maxTicks(d))
                    .append(", skyAccess = true, padding = 1)\n");
            b.append("    public void ").append(method).append("(GameTestHelper helper) {\n");
            b.append("        LibraryTestRunner.run(helper, \"").append(d.id).append("\");\n");
            b.append("    }\n\n");
        }
        b.append("}\n");
        Path f = srcDir.resolve("altoclef/library/gametest/LibraryTests.java");
        Files.createDirectories(f.getParent());
        Files.writeString(f, b.toString());
    }
}

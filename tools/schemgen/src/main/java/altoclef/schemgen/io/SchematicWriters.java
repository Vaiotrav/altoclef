package altoclef.schemgen.io;

import altoclef.schemgen.core.BlockStateString;
import altoclef.schemgen.core.Design;
import altoclef.schemgen.core.Grid;
import altoclef.schemgen.util.Nbt;
import altoclef.schemgen.util.Nbt.NList;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Writers for the two schematic formats AltoClef's Baritone reads:
 * <ul>
 *   <li>Litematica, schematic Version 7 (the only litematic version the bundled Baritone accepts),</li>
 *   <li>Sponge schematic Version 2 (.schem; Baritone reads v1/v2, WorldEdit reads v2 and v3).</li>
 * </ul>
 * Plus the vanilla structure format used by the game tests.
 */
public final class SchematicWriters {
    public static final int DATA_VERSION = 5136; // Minecraft 26.4 world_version
    public static final String AUTHOR = "AltoClef library (original)";

    private SchematicWriters() {
    }

    private static Map<String, Object> stateCompound(String canonical) {
        BlockStateString s = BlockStateString.parse(canonical);
        Map<String, Object> c = Nbt.compound();
        c.put("Name", s.id());
        if (!s.props().isEmpty()) {
            Map<String, Object> p = Nbt.compound();
            s.props().forEach(p::put);
            c.put("Properties", p);
        }
        return c;
    }

    private static Map<String, Object> xyz(int x, int y, int z) {
        Map<String, Object> c = Nbt.compound();
        c.put("x", x);
        c.put("y", y);
        c.put("z", z);
        return c;
    }

    private static int[] parseKey(String key) {
        String[] p = key.split(",");
        return new int[]{Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])};
    }

    // ------------------------------------------------------------------ Litematica

    public static byte[] litematic(Design d, int[] previewArgb) throws IOException {
        Grid g = d.grid;
        int[] remap = new int[g.paletteSize()];
        List<String> palette = g.usedPalette(remap);
        int bits = Math.max(2, Integer.SIZE - Integer.numberOfLeadingZeros(palette.size() - 1));
        long volume = (long) g.w * g.h * g.l;
        long[] packed = new long[(int) ((volume * bits + 63) / 64)];
        long mask = (1L << bits) - 1L;
        for (int y = 0; y < g.h; y++) {
            for (int z = 0; z < g.l; z++) {
                for (int x = 0; x < g.w; x++) {
                    long index = ((long) y * g.l + z) * g.w + x; // litematica: (y * sizeX*sizeZ) + z * sizeX + x
                    long value = remap[g.rawAt(x, y, z)] & mask;
                    long startOffset = index * bits;
                    int startArr = (int) (startOffset >> 6);
                    int endArr = (int) (((index + 1) * bits - 1) >> 6);
                    int startBit = (int) (startOffset & 0x3F);
                    packed[startArr] = packed[startArr] & ~(mask << startBit) | value << startBit;
                    if (startArr != endArr) {
                        int endOffset = 64 - startBit;
                        int j1 = bits - endOffset;
                        packed[endArr] = packed[endArr] >>> j1 << j1 | value >> endOffset;
                    }
                }
            }
        }

        NList pal = NList.ofCompounds();
        for (String s : palette) pal.add(stateCompound(s));

        NList tiles = NList.ofCompounds();
        for (Map.Entry<String, Map<String, Object>> e : d.blockEntities.entrySet()) {
            int[] p = parseKey(e.getKey());
            Map<String, Object> te = Nbt.compound();
            te.putAll(e.getValue());
            te.put("x", p[0]);
            te.put("y", p[1]);
            te.put("z", p[2]);
            tiles.add(te);
        }

        Map<String, Object> region = Nbt.compound();
        region.put("Position", xyz(0, 0, 0));
        region.put("Size", xyz(g.w, g.h, g.l));
        region.put("BlockStatePalette", pal);
        region.put("BlockStates", packed);
        region.put("TileEntities", tiles);
        region.put("Entities", NList.ofCompounds());
        region.put("PendingBlockTicks", NList.ofCompounds());
        region.put("PendingFluidTicks", NList.ofCompounds());

        Map<String, Object> regions = Nbt.compound();
        regions.put(d.name, region);

        long now = 1765670400000L; // fixed timestamp keeps regenerated files byte-identical
        Map<String, Object> meta = Nbt.compound();
        meta.put("Name", d.name);
        meta.put("Author", AUTHOR);
        meta.put("Description", d.description == null ? "" : d.description);
        meta.put("RegionCount", 1);
        meta.put("TotalBlocks", g.countNonAir());
        meta.put("TotalVolume", (int) volume);
        meta.put("EnclosingSize", xyz(g.w, g.h, g.l));
        meta.put("TimeCreated", now);
        meta.put("TimeModified", now);
        if (previewArgb != null) meta.put("PreviewImageData", previewArgb);

        Map<String, Object> root = Nbt.compound();
        root.put("MinecraftDataVersion", DATA_VERSION);
        root.put("Version", 7);
        root.put("SubVersion", 1);
        root.put("Metadata", meta);
        root.put("Regions", regions);
        return Nbt.writeGzip("", root);
    }

    // ------------------------------------------------------------------ Sponge v2

    public static byte[] sponge(Design d) throws IOException {
        Grid g = d.grid;
        if (g.w > 65535 || g.h > 65535 || g.l > 65535) throw new IllegalArgumentException("too big for .schem");
        int[] remap = new int[g.paletteSize()];
        List<String> palette = g.usedPalette(remap);
        Map<String, Object> pal = Nbt.compound();
        for (int i = 0; i < palette.size(); i++) pal.put(palette.get(i), i);

        ByteArrayOutputStream data = new ByteArrayOutputStream();
        for (int y = 0; y < g.h; y++) {
            for (int z = 0; z < g.l; z++) {
                for (int x = 0; x < g.w; x++) { // index = x + z*W + y*W*L
                    int v = remap[g.rawAt(x, y, z)];
                    while ((v & ~0x7F) != 0) {
                        data.write((v & 0x7F) | 0x80);
                        v >>>= 7;
                    }
                    data.write(v);
                }
            }
        }

        NList bes = NList.ofCompounds();
        for (Map.Entry<String, Map<String, Object>> e : d.blockEntities.entrySet()) {
            int[] p = parseKey(e.getKey());
            Map<String, Object> be = Nbt.compound();
            Object id = e.getValue().get("id");
            be.put("Pos", new int[]{p[0], p[1], p[2]});
            be.put("Id", id == null ? BlockStateString.parse(g.get(p[0], p[1], p[2])).id() : id);
            for (Map.Entry<String, Object> f : e.getValue().entrySet()) {
                if (!f.getKey().equals("id")) be.put(f.getKey(), f.getValue());
            }
            bes.add(be);
        }

        Map<String, Object> meta = Nbt.compound();
        meta.put("Name", d.name);
        meta.put("Author", AUTHOR);
        meta.put("Date", 1765670400000L);

        Map<String, Object> root = Nbt.compound();
        root.put("Version", 2);
        root.put("DataVersion", DATA_VERSION);
        root.put("Metadata", meta);
        root.put("Width", (short) g.w);
        root.put("Height", (short) g.h);
        root.put("Length", (short) g.l);
        root.put("Offset", new int[]{0, 0, 0});
        root.put("PaletteMax", palette.size());
        root.put("Palette", pal);
        root.put("BlockData", data.toByteArray());
        root.put("BlockEntities", bes);
        return Nbt.writeGzip("Schematic", root);
    }

    // ------------------------------------------------------------------ vanilla structure (game tests)

    /** An empty structure of the given size: the game test only needs its bounds (the test places blocks itself). */
    public static byte[] emptyStructure(int w, int h, int l) throws IOException {
        Map<String, Object> root = Nbt.compound();
        root.put("DataVersion", DATA_VERSION);
        root.put("size", NList.ofInts(w, h, l));
        NList palette = NList.ofCompounds();
        palette.add(stateCompound("minecraft:air"));
        root.put("palette", palette);
        // one air block: a template without blocks counts as "failed to place"
        NList blocks = NList.ofCompounds();
        Map<String, Object> b = Nbt.compound();
        b.put("pos", NList.ofInts(0, 0, 0));
        b.put("state", 0);
        blocks.add(b);
        root.put("blocks", blocks);
        root.put("entities", NList.ofCompounds());
        return Nbt.writeGzip("", root);
    }
}

package altoclef.schemgen.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * A box of block states. x = east, y = up, z = south. The "front" of every design faces south (+z).
 * States are stored as indices into a palette of canonical 26.4 state strings; index 0 is air.
 */
public final class Grid {
    public static final String AIR = "minecraft:air";
    public final int w, h, l;
    private final int[] data;
    private final List<String> palette = new ArrayList<>();
    private final Map<String, Integer> paletteIndex = new HashMap<>();
    private final BlockRegistry reg;

    public Grid(BlockRegistry reg, int w, int h, int l) {
        if (w <= 0 || h <= 0 || l <= 0) throw new IllegalArgumentException("bad size " + w + "x" + h + "x" + l);
        this.reg = reg;
        this.w = w;
        this.h = h;
        this.l = l;
        this.data = new int[w * h * l];
        palette.add(AIR);
        paletteIndex.put(AIR, 0);
    }

    public BlockRegistry registry() {
        return reg;
    }

    public boolean inside(int x, int y, int z) {
        return x >= 0 && y >= 0 && z >= 0 && x < w && y < h && z < l;
    }

    private int idx(int x, int y, int z) {
        return (y * l + z) * w + x;
    }

    private int paletteId(String state) {
        String c = reg.canonical(state);
        Integer id = paletteIndex.get(c);
        if (id == null) {
            id = palette.size();
            palette.add(c);
            paletteIndex.put(c, id);
        }
        return id;
    }

    /** Sets a block; out-of-bounds writes throw so design mistakes are caught. */
    public Grid set(int x, int y, int z, String state) {
        if (!inside(x, y, z)) {
            throw new IndexOutOfBoundsException("(" + x + "," + y + "," + z + ") outside " + w + "x" + h + "x" + l + " for " + state);
        }
        data[idx(x, y, z)] = paletteId(state);
        return this;
    }

    /** Sets a block only if inside the grid (for decorative scatter near the edges). */
    public Grid setSafe(int x, int y, int z, String state) {
        if (inside(x, y, z)) set(x, y, z, state);
        return this;
    }

    public String get(int x, int y, int z) {
        if (!inside(x, y, z)) return AIR;
        return palette.get(data[idx(x, y, z)]);
    }

    public String id(int x, int y, int z) {
        String s = get(x, y, z);
        int b = s.indexOf('[');
        return b < 0 ? s : s.substring(0, b);
    }

    public boolean isAir(int x, int y, int z) {
        if (!inside(x, y, z)) return true;
        int v = data[idx(x, y, z)];
        return v == 0 || palette.get(v).equals("minecraft:cave_air");
    }

    public Grid fill(int x1, int y1, int z1, int x2, int y2, int z2, String state) {
        for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
            for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++)
                for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
                    set(x, y, z, state);
        return this;
    }

    /** The four side walls of a box (no floor/roof). */
    public Grid walls(int x1, int y1, int z1, int x2, int y2, int z2, String state) {
        int ax = Math.min(x1, x2), bx = Math.max(x1, x2), az = Math.min(z1, z2), bz = Math.max(z1, z2);
        for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
            for (int x = ax; x <= bx; x++) {
                set(x, y, az, state);
                set(x, y, bz, state);
            }
            for (int z = az; z <= bz; z++) {
                set(ax, y, z, state);
                set(bx, y, z, state);
            }
        }
        return this;
    }

    public Grid replace(int x1, int y1, int z1, int x2, int y2, int z2, Predicate<String> match, String state) {
        for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
            for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++)
                for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
                    if (inside(x, y, z) && match.test(get(x, y, z))) set(x, y, z, state);
        return this;
    }

    public int paletteSize() {
        return palette.size();
    }

    public String paletteAt(int i) {
        return palette.get(i);
    }

    public int rawAt(int x, int y, int z) {
        return data[idx(x, y, z)];
    }

    /** Compacted palette: only states actually present (air first). Returns old->new map in {@code remap}. */
    public List<String> usedPalette(int[] remap) {
        boolean[] used = new boolean[palette.size()];
        used[0] = true;
        for (int v : data) used[v] = true;
        List<String> out = new ArrayList<>();
        Arrays.fill(remap, -1);
        for (int i = 0; i < palette.size(); i++) {
            if (used[i]) {
                remap[i] = out.size();
                out.add(palette.get(i));
            }
        }
        return out;
    }

    public int countNonAir() {
        int n = 0;
        for (int v : data) if (v != 0) n++;
        return n;
    }

    /** This grid turned a quarter turn clockwise seen from above (its west side becomes its north side). */
    public Grid rotatedCW() {
        Grid g = new Grid(reg, l, h, w);
        for (int y = 0; y < h; y++)
            for (int z = 0; z < l; z++)
                for (int x = 0; x < w; x++) {
                    int v = data[idx(x, y, z)];
                    if (v == 0) continue;
                    int[] p = Rotation.cw(x, y, z, l);
                    g.set(p[0], p[1], p[2], Rotation.cw(palette.get(v)));
                }
        return g;
    }

    /** Copy with every block moved by (dx,dy,dz) into a grid of the given size. */
    public Grid copyInto(int nw, int nh, int nl, int dx, int dy, int dz) {
        Grid g = new Grid(reg, nw, nh, nl);
        for (int y = 0; y < h; y++)
            for (int z = 0; z < l; z++)
                for (int x = 0; x < w; x++) {
                    int v = data[idx(x, y, z)];
                    if (v != 0) g.set(x + dx, y + dy, z + dz, palette.get(v));
                }
        return g;
    }
}

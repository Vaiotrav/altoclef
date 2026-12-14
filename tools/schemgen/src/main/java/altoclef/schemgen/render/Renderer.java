package altoclef.schemgen.render;

import altoclef.schemgen.core.Grid;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Software rasteriser for previews: every model face is a flat-coloured quad (its texture's
 * average colour), shaded like Minecraft's flat lighting (top 1.0, north/south 0.8, east/west 0.6),
 * z-buffered, outlined at block edges and supersampled 2x.
 */
public final class Renderer {
    public enum View {FRONT, TOP, ISO}

    private static final int SS = 2;
    private static final int BG = 0xFFEEF1F4;
    private static final int GROUND = 0xFFDCE2E8;
    private final ModelBank models;

    public Renderer(ModelBank models) {
        this.models = models;
    }

    private record WQuad(float[] p, float r, float g, float b, float a, float nx, float ny, float nz, int id) {
    }

    private interface Proj {
        float sx(float x, float y, float z);

        float sy(float x, float y, float z);

        float depth(float x, float y, float z);

        boolean facing(float nx, float ny, float nz);
    }

    private static final float C30 = (float) Math.cos(Math.toRadians(30)), S30 = 0.5f;

    private static Proj proj(View v) {
        return switch (v) {
            // the front is the north side: seen from the north, looking south (east is on the left)
            case FRONT -> new Proj() {
                public float sx(float x, float y, float z) { return -x; }
                public float sy(float x, float y, float z) { return -y; }
                public float depth(float x, float y, float z) { return -z; }
                public boolean facing(float nx, float ny, float nz) { return nz < -1e-3f; }
            };
            case TOP -> new Proj() {
                public float sx(float x, float y, float z) { return x; }
                public float sy(float x, float y, float z) { return z; }
                public float depth(float x, float y, float z) { return y; }
                public boolean facing(float nx, float ny, float nz) { return ny > 1e-3f; }
            };
            // from above the north-west corner: the front (north) on the lower left, the west side on the lower right
            case ISO -> new Proj() {
                public float sx(float x, float y, float z) { return (z - x) * C30; }
                public float sy(float x, float y, float z) { return -(x + z) * S30 - y; }
                public float depth(float x, float y, float z) { return y - x - z; }
                public boolean facing(float nx, float ny, float nz) { return ny - nx - nz > 1e-3f; }
            };
        };
    }

    private List<WQuad> worldQuads(Grid g) {
        List<WQuad> out = new ArrayList<>();
        ModelBank.BlockModel[][][] cache = new ModelBank.BlockModel[g.w][g.h][g.l];
        for (int y = 0; y < g.h; y++)
            for (int z = 0; z < g.l; z++)
                for (int x = 0; x < g.w; x++)
                    if (!g.isAir(x, y, z)) cache[x][y][z] = models.get(g.get(x, y, z));
        int blockIndex = 0;
        for (int y = 0; y < g.h; y++) {
            for (int z = 0; z < g.l; z++) {
                for (int x = 0; x < g.w; x++) {
                    ModelBank.BlockModel m = cache[x][y][z];
                    blockIndex++;
                    if (m == null) continue;
                    for (ModelBank.Quad q : m.quads()) {
                        if (q.cull >= 0) {
                            int[] d = ModelBank.DIR_VEC[q.cull];
                            int nx = x + d[0], ny = y + d[1], nz = z + d[2];
                            if (g.inside(nx, ny, nz)) {
                                ModelBank.BlockModel nb = cache[nx][ny][nz];
                                if (nb != null && nb.opaqueCube()) continue;
                            }
                        }
                        float[] p = new float[12];
                        for (int k = 0; k < 4; k++) {
                            p[k * 3] = q.p[k * 3] + x;
                            p[k * 3 + 1] = q.p[k * 3 + 1] + y;
                            p[k * 3 + 2] = q.p[k * 3 + 2] + z;
                        }
                        float ax = p[3] - p[0], ay = p[4] - p[1], az = p[5] - p[2];
                        float bx = p[6] - p[0], by = p[7] - p[1], bz = p[8] - p[2];
                        float cx = ay * bz - az * by, cy = az * bx - ax * bz, cz = ax * by - ay * bx;
                        float len = (float) Math.sqrt(cx * cx + cy * cy + cz * cz);
                        if (len < 1e-7f) {
                            // degenerate first triangle: try the other diagonal
                            bx = p[9] - p[0];
                            by = p[10] - p[1];
                            bz = p[11] - p[2];
                            cx = ay * bz - az * by;
                            cy = az * bx - ax * bz;
                            cz = ax * by - ay * bx;
                            len = (float) Math.sqrt(cx * cx + cy * cy + cz * cz);
                            if (len < 1e-7f) continue;
                        }
                        cx /= len;
                        cy /= len;
                        cz /= len;
                        float light = q.shade ? cx * cx * 0.6f + cz * cz * 0.8f + (cy > 0 ? cy * cy : cy * cy * 0.5f) : 1f;
                        int dirClass = Math.abs(cx) > 0.7f ? (cx > 0 ? 5 : 4) : Math.abs(cy) > 0.7f ? (cy > 0 ? 1 : 0) : (cz > 0 ? 3 : 2);
                        out.add(new WQuad(p, q.r * light, q.g * light, q.b * light, q.a, cx, cy, cz, blockIndex * 8 + dirClass));
                    }
                }
            }
        }
        return out;
    }

    /** Pixels per block for a view so the picture fits in maxPx. */
    public static int scaleFor(Grid g, View v, int maxPx) {
        float wUnits, hUnits;
        switch (v) {
            case FRONT -> {
                wUnits = g.w;
                hUnits = g.h;
            }
            case TOP -> {
                wUnits = g.w;
                hUnits = g.l;
            }
            default -> {
                wUnits = (g.w + g.l) * C30;
                hUnits = (g.w + g.l) * S30 + g.h;
            }
        }
        int s = (int) Math.floor((maxPx - 24) / Math.max(wUnits, hUnits));
        return Math.max(3, Math.min(28, s));
    }

    public BufferedImage render(Grid g, View view, int maxPx) {
        return render(g, view, scaleFor(g, view, maxPx), worldQuads(g));
    }

    /**
     * Front, top and iso pictures. With planCutY >= 0 the top picture is a floor plan: only the layers up to that height
     * are drawn, so a building shows its rooms instead of its roof.
     */
    public BufferedImage[] renderAll(Grid g, int maxPx, int planCutY) {
        List<WQuad> quads = worldQuads(g);
        Grid top = g;
        if (planCutY >= 0 && planCutY < g.h - 1) {
            top = new Grid(g.registry(), g.w, planCutY + 1, g.l);
            for (int y = 0; y <= planCutY; y++)
                for (int z = 0; z < g.l; z++)
                    for (int x = 0; x < g.w; x++)
                        if (!g.isAir(x, y, z)) top.set(x, y, z, g.get(x, y, z));
        }
        List<WQuad> topQuads = top == g ? quads : worldQuads(top);
        return new BufferedImage[]{
                render(g, View.FRONT, scaleFor(g, View.FRONT, maxPx), quads, false),
                render(top, View.TOP, scaleFor(top, View.TOP, maxPx), topQuads, top != g),
                render(g, View.ISO, scaleFor(g, View.ISO, maxPx), quads, false)};
    }

    private BufferedImage render(Grid g, View view, int scale, List<WQuad> quads) {
        return render(g, view, scale, quads, false);
    }

    /** plan: a floor plan (top view cut at a height): lower layers fade toward white, so cut walls stand out. */
    private BufferedImage render(Grid g, View view, int scale, List<WQuad> quads, boolean plan) {
        Proj pr = proj(view);
        float s = scale * SS;
        // frame from the grid's 8 corners
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (int cx = 0; cx <= 1; cx++)
            for (int cy = 0; cy <= 1; cy++)
                for (int cz = 0; cz <= 1; cz++) {
                    float x = cx * g.w, y = cy * g.h, z = cz * g.l;
                    minX = Math.min(minX, pr.sx(x, y, z));
                    maxX = Math.max(maxX, pr.sx(x, y, z));
                    minY = Math.min(minY, pr.sy(x, y, z));
                    maxY = Math.max(maxY, pr.sy(x, y, z));
                }
        int pad = 12 * SS;
        int W = (int) Math.ceil((maxX - minX) * s) + 2 * pad;
        int H = (int) Math.ceil((maxY - minY) * s) + 2 * pad;
        W += W % 2;
        H += H % 2;
        final float ox = -minX * s + pad, oy = -minY * s + pad;
        int[] color = new int[W * H];
        float[] zbuf = new float[W * H];
        int[] ids = new int[W * H];
        Arrays.fill(color, BG);
        Arrays.fill(zbuf, -Float.MAX_VALUE);

        if (view == View.ISO) {
            // footprint shadow on the ground
            float[] gp = {0, 0, 0, 0, 0, g.l, g.w, 0, g.l, g.w, 0, 0};
            fillPoly(gp, pr, s, ox, oy, W, H, color, null, null, GROUND, 0, -Float.MAX_VALUE / 2, false);
        }

        float depthMin = Float.MAX_VALUE, depthMax = -Float.MAX_VALUE;
        for (int cx = 0; cx <= 1; cx++)
            for (int cy = 0; cy <= 1; cy++)
                for (int cz = 0; cz <= 1; cz++) {
                    float d = pr.depth(cx * g.w, cy * g.h, cz * g.l);
                    depthMin = Math.min(depthMin, d);
                    depthMax = Math.max(depthMax, d);
                }
        float depthRange = Math.max(1f, depthMax - depthMin);

        List<WQuad> translucent = new ArrayList<>();
        for (WQuad q : quads) {
            if (!pr.facing(q.nx, q.ny, q.nz)) continue;
            if (q.a < 0.999f) {
                translucent.add(q);
                continue;
            }
            int argb = shade(q, pr, view, depthMin, depthRange, 1f, plan);
            fillPoly(q.p, pr, s, ox, oy, W, H, color, zbuf, ids, argb, q.id, 0, true);
        }

        // block outlines: darken where the surface id changes or depth jumps
        int[] out = color.clone();
        for (int y = 0; y < H - 1; y++) {
            for (int x = 0; x < W - 1; x++) {
                int i = y * W + x;
                if (ids[i] == 0) continue;
                boolean edge = false;
                int[] nbs = {i + 1, i + W};
                for (int j : nbs) {
                    if (ids[j] != ids[i] && (ids[j] == 0 || ids[j] / 8 != ids[i] / 8 || Math.abs(zbuf[j] - zbuf[i]) > 0.25f)) edge = true;
                }
                if (edge) out[i] = darken(color[i], 0.72f);
            }
        }
        color = out;

        // translucent faces back to front over the opaque image
        translucent.sort((a, b) -> Float.compare(avgDepth(a, pr), avgDepth(b, pr)));
        for (WQuad q : translucent) {
            int argb = shade(q, pr, view, depthMin, depthRange, q.a, plan);
            fillPoly(q.p, pr, s, ox, oy, W, H, color, zbuf, null, argb, 0, 0, false);
        }

        // downsample
        int w2 = W / SS, h2 = H / SS;
        BufferedImage img = new BufferedImage(w2, h2, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h2; y++) {
            for (int x = 0; x < w2; x++) {
                int r = 0, gg = 0, b = 0;
                for (int dy = 0; dy < SS; dy++)
                    for (int dx = 0; dx < SS; dx++) {
                        int c = color[(y * SS + dy) * W + x * SS + dx];
                        r += (c >> 16) & 0xFF;
                        gg += (c >> 8) & 0xFF;
                        b += c & 0xFF;
                    }
                int n = SS * SS;
                img.setRGB(x, y, 0xFF000000 | (r / n) << 16 | (gg / n) << 8 | (b / n));
            }
        }
        return img;
    }

    private static float avgDepth(WQuad q, Proj pr) {
        float d = 0;
        for (int k = 0; k < 4; k++) d += pr.depth(q.p[k * 3], q.p[k * 3 + 1], q.p[k * 3 + 2]);
        return d / 4;
    }

    private static int shade(WQuad q, Proj pr, View view, float depthMin, float depthRange, float alpha, boolean plan) {
        float r = q.r, g = q.g, b = q.b;
        float d = (avgDepth(q, pr) - depthMin) / depthRange; // 0 far .. 1 near
        if (view == View.TOP && plan) {
            // floor plan: what lies below the cut fades toward paper white, the cut walls keep their colour
            float f = (1 - d) * 0.6f;
            r = r * (1 - f) + 0.96f * f;
            g = g * (1 - f) + 0.96f * f;
            b = b * (1 - f) + 0.95f * f;
        } else if (view == View.FRONT) {
            // things further back fade toward the background a little
            float f = (1 - d) * 0.45f;
            r = r * (1 - f) + 0.93f * f;
            g = g * (1 - f) + 0.95f * f;
            b = b * (1 - f) + 0.96f * f;
        } else if (view == View.TOP) {
            float f = 0.55f + 0.45f * d; // lower = darker
            r *= f;
            g *= f;
            b *= f;
        }
        int ai = Math.round(Math.max(0, Math.min(1, alpha)) * 255);
        return ai << 24 | clamp8(r) << 16 | clamp8(g) << 8 | clamp8(b);
    }

    private static int clamp8(float v) {
        return Math.max(0, Math.min(255, Math.round(v * 255)));
    }

    private static int darken(int c, float f) {
        int r = (int) (((c >> 16) & 0xFF) * f), g = (int) (((c >> 8) & 0xFF) * f), b = (int) ((c & 0xFF) * f);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    /** Rasterises a planar quad. zbuf==null: no depth test. writeDepth=false: blend with alpha, keep depth. */
    private static void fillPoly(float[] p, Proj pr, float s, float ox, float oy, int W, int H, int[] color,
                                 float[] zbuf, int[] ids, int argb, int id, float constDepth, boolean writeDepth) {
        float[] X = new float[4], Y = new float[4], D = new float[4];
        for (int k = 0; k < 4; k++) {
            float x = p[k * 3], y = p[k * 3 + 1], z = p[k * 3 + 2];
            X[k] = pr.sx(x, y, z) * s + ox;
            Y[k] = pr.sy(x, y, z) * s + oy;
            D[k] = zbuf == null ? constDepth : pr.depth(x, y, z);
        }
        tri(X, Y, D, 0, 1, 2, W, H, color, zbuf, ids, argb, id, writeDepth);
        tri(X, Y, D, 0, 2, 3, W, H, color, zbuf, ids, argb, id, writeDepth);
    }

    private static void tri(float[] X, float[] Y, float[] D, int a, int b, int c, int W, int H, int[] color,
                            float[] zbuf, int[] ids, int argb, int id, boolean writeDepth) {
        float area = (X[b] - X[a]) * (Y[c] - Y[a]) - (Y[b] - Y[a]) * (X[c] - X[a]);
        if (Math.abs(area) < 1e-6f) return;
        int x0 = Math.max(0, (int) Math.floor(Math.min(X[a], Math.min(X[b], X[c]))));
        int x1 = Math.min(W - 1, (int) Math.ceil(Math.max(X[a], Math.max(X[b], X[c]))));
        int y0 = Math.max(0, (int) Math.floor(Math.min(Y[a], Math.min(Y[b], Y[c]))));
        int y1 = Math.min(H - 1, (int) Math.ceil(Math.max(Y[a], Math.max(Y[b], Y[c]))));
        float inv = 1f / area;
        float alpha = ((argb >>> 24) & 0xFF) / 255f;
        for (int py = y0; py <= y1; py++) {
            float cy = py + 0.5f;
            for (int px = x0; px <= x1; px++) {
                float cx = px + 0.5f;
                float w0 = ((X[b] - cx) * (Y[c] - cy) - (Y[b] - cy) * (X[c] - cx)) * inv;
                float w1 = ((X[c] - cx) * (Y[a] - cy) - (Y[c] - cy) * (X[a] - cx)) * inv;
                float w2 = 1f - w0 - w1;
                if (w0 < -1e-4f || w1 < -1e-4f || w2 < -1e-4f) continue;
                int i = py * W + px;
                float d = w0 * D[a] + w1 * D[b] + w2 * D[c];
                if (zbuf != null) {
                    if (d <= zbuf[i] + 1e-4f) continue;
                    if (writeDepth) zbuf[i] = d;
                }
                if (alpha >= 0.999f) {
                    color[i] = argb | 0xFF000000;
                    if (ids != null) ids[i] = id;
                } else {
                    int dst = color[i];
                    int r = Math.round(((argb >> 16) & 0xFF) * alpha + ((dst >> 16) & 0xFF) * (1 - alpha));
                    int g = Math.round(((argb >> 8) & 0xFF) * alpha + ((dst >> 8) & 0xFF) * (1 - alpha));
                    int bb = Math.round((argb & 0xFF) * alpha + (dst & 0xFF) * (1 - alpha));
                    color[i] = 0xFF000000 | r << 16 | g << 8 | bb;
                }
            }
        }
    }

    /** 140x140 ARGB for Litematica's schematic browser. */
    public static int[] litematicaPreview(BufferedImage iso) {
        int n = 140;
        BufferedImage out = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D gr = out.createGraphics();
        gr.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        gr.setColor(new java.awt.Color(BG, true));
        gr.fillRect(0, 0, n, n);
        double f = Math.min((double) n / iso.getWidth(), (double) n / iso.getHeight());
        int w = (int) (iso.getWidth() * f), h = (int) (iso.getHeight() * f);
        gr.drawImage(iso, (n - w) / 2, (n - h) / 2, w, h, null);
        gr.dispose();
        int[] px = new int[n * n];
        out.getRGB(0, 0, n, n, px, 0, n);
        return px;
    }
}

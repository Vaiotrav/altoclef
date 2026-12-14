package altoclef.schemgen.render;

import altoclef.schemgen.core.BlockStateString;
import altoclef.schemgen.util.Json;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Turns a block state into coloured quads using the 26.4 client jar's own blockstate and model
 * files: each model element face becomes a quad coloured with its texture's average colour.
 * Blocks drawn by the game's entity renderers (chests, beds, signs...) and fluids get simple stand-in boxes.
 */
public final class ModelBank {
    /** A face in block-local coordinates (0..1, may stick out), with its colour. */
    public static final class Quad {
        public final float[] p; // 4 corners * xyz
        public final float r, g, b, a;
        public final int cull; // -1 none, else Dir index
        public final boolean shade;
        public final boolean fullFace; // covers the whole block face (for culling neighbours)

        Quad(float[] p, float r, float g, float b, float a, int cull, boolean shade, boolean fullFace) {
            this.p = p;
            this.r = r;
            this.g = g;
            this.b = b;
            this.a = a;
            this.cull = cull;
            this.shade = shade;
            this.fullFace = fullFace;
        }
    }

    /** down, up, north, south, west, east */
    public static final String[] DIRS = {"down", "up", "north", "south", "west", "east"};
    public static final int[][] DIR_VEC = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};

    public record BlockModel(List<Quad> quads, boolean opaqueCube) {
    }

    private final ZipFile jar;
    private final TextureBank textures;
    private final Map<String, Map<String, Object>> rawModels = new HashMap<>();
    private final Map<String, Map<String, Object>> blockstates = new HashMap<>();
    private final Map<String, BlockModel> cache = new HashMap<>();

    public ModelBank(ZipFile jar) {
        this.jar = jar;
        this.textures = new TextureBank(jar);
    }

    public TextureBank textures() {
        return textures;
    }

    private Map<String, Object> readJson(String path) {
        ZipEntry e = jar.getEntry(path);
        if (e == null) return null;
        try (InputStream in = jar.getInputStream(e)) {
            return Json.obj(Json.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8)));
        } catch (IOException ex) {
            throw new RuntimeException(ex);
        }
    }

    private static String[] nsPath(String ref) {
        int c = ref.indexOf(':');
        return c < 0 ? new String[]{"minecraft", ref} : new String[]{ref.substring(0, c), ref.substring(c + 1)};
    }

    private Map<String, Object> model(String ref) {
        String[] np = nsPath(ref);
        String key = np[0] + ":" + np[1];
        return rawModels.computeIfAbsent(key, k -> readJson("assets/" + np[0] + "/models/" + np[1] + ".json"));
    }

    public BlockModel get(String canonicalState) {
        return cache.computeIfAbsent(canonicalState, this::build);
    }

    // ------------------------------------------------------------------ building

    private BlockModel build(String canonical) {
        BlockStateString s = BlockStateString.parse(canonical);
        String path = s.path();
        List<Quad> quads = new ArrayList<>();
        Special special = Special.of(path);
        if (special != null) {
            special.emit(this, s, quads);
        } else {
            String[] np = nsPath(s.id());
            Map<String, Object> bs = blockstates.computeIfAbsent(s.id(), k -> readJson("assets/" + np[0] + "/blockstates/" + np[1] + ".json"));
            if (bs != null) {
                for (Map<String, Object> apply : selectModels(bs, s)) {
                    emitModel(Json.obj(apply), s, quads);
                }
            }
        }
        if ("true".equals(s.get("waterlogged")) && !path.equals("water")) {
            Special.water(this, quads, 14f / 16f);
        }
        boolean opaque = false;
        int fullFaces = 0;
        for (Quad q : quads) {
            if (q.fullFace && q.a >= 0.999f) fullFaces |= 1 << q.cull;
        }
        if (fullFaces == 0b111111) opaque = !path.contains("leaves") && !path.contains("glass");
        return new BlockModel(quads, opaque);
    }

    private List<Map<String, Object>> selectModels(Map<String, Object> bs, BlockStateString s) {
        List<Map<String, Object>> out = new ArrayList<>();
        Object variants = bs.get("variants");
        if (variants != null) {
            for (Map.Entry<String, Object> e : Json.obj(variants).entrySet()) {
                if (variantMatches(e.getKey(), s)) {
                    Object v = e.getValue();
                    out.add(v instanceof List<?> l ? Json.obj(l.get(0)) : Json.obj(v));
                    return out;
                }
            }
            return out;
        }
        Object multipart = bs.get("multipart");
        if (multipart != null) {
            for (Object partObj : Json.arr(multipart)) {
                Map<String, Object> part = Json.obj(partObj);
                Object when = part.get("when");
                if (when == null || whenMatches(Json.obj(when), s)) {
                    Object apply = part.get("apply");
                    out.add(apply instanceof List<?> l ? Json.obj(l.get(0)) : Json.obj(apply));
                }
            }
        }
        return out;
    }

    private static boolean variantMatches(String key, BlockStateString s) {
        if (key.isEmpty() || key.equals("normal")) return true;
        for (String cond : key.split(",")) {
            int eq = cond.indexOf('=');
            if (eq < 0) continue;
            String v = s.get(cond.substring(0, eq));
            if (v == null || !v.equals(cond.substring(eq + 1))) return false;
        }
        return true;
    }

    private static boolean whenMatches(Map<String, Object> when, BlockStateString s) {
        if (when.containsKey("OR")) {
            for (Object o : Json.arr(when.get("OR"))) if (whenMatches(Json.obj(o), s)) return true;
            return false;
        }
        if (when.containsKey("AND")) {
            for (Object o : Json.arr(when.get("AND"))) if (!whenMatches(Json.obj(o), s)) return false;
            return true;
        }
        for (Map.Entry<String, Object> e : when.entrySet()) {
            String actual = s.get(e.getKey());
            String want = String.valueOf(e.getValue());
            boolean negate = want.startsWith("!");
            if (negate) want = want.substring(1);
            boolean any = false;
            for (String alt : want.split("\\|")) {
                if (alt.equals(actual)) {
                    any = true;
                    break;
                }
            }
            if (any == negate) return false;
        }
        return true;
    }

    private void emitModel(Map<String, Object> apply, BlockStateString s, List<Quad> quads) {
        String modelRef = (String) apply.get("model");
        int rx = apply.get("x") instanceof Number n ? n.intValue() : 0;
        int ry = apply.get("y") instanceof Number n ? n.intValue() : 0;
        Map<String, String> tex = new LinkedHashMap<>();
        List<Object> elements = null;
        String ref = modelRef;
        int guard = 0;
        while (ref != null && guard++ < 20) {
            Map<String, Object> m = model(ref);
            if (m == null) break;
            Object t = m.get("textures");
            if (t != null) {
                for (Map.Entry<String, Object> e : Json.obj(t).entrySet()) {
                    // 26.4 also writes a texture as {"sprite": "minecraft:block/glass", "force_translucent": true}
                    Object v = e.getValue();
                    if (v instanceof Map<?, ?> sprite && sprite.get("sprite") != null) v = sprite.get("sprite");
                    tex.putIfAbsent(e.getKey(), String.valueOf(v));
                }
            }
            if (elements == null && m.get("elements") != null) elements = Json.arr(m.get("elements"));
            ref = (String) m.get("parent");
        }
        if (elements == null) return;
        for (Object eo : elements) {
            emitElement(Json.obj(eo), tex, rx, ry, s, quads);
        }
    }

    private static String resolve(Map<String, String> tex, String ref) {
        int guard = 0;
        while (ref != null && ref.startsWith("#") && guard++ < 10) {
            ref = tex.get(ref.substring(1));
        }
        return ref;
    }

    private static float[] vec(Object o) {
        List<Object> l = Json.arr(o);
        return new float[]{((Number) l.get(0)).floatValue(), ((Number) l.get(1)).floatValue(), ((Number) l.get(2)).floatValue()};
    }

    private static void shrinkPlant(float[] p, float coverage) {
        float f = Math.max(0.35f, Math.min(1f, (float) Math.sqrt(coverage) * 1.1f));
        float g = Math.max(0.45f, Math.min(1f, (float) Math.sqrt(coverage) * 1.4f));
        float minY = Float.MAX_VALUE;
        for (int k = 0; k < 4; k++) minY = Math.min(minY, p[k * 3 + 1]);
        for (int k = 0; k < 4; k++) {
            p[k * 3] = 8 + (p[k * 3] - 8) * f;
            p[k * 3 + 2] = 8 + (p[k * 3 + 2] - 8) * f;
            p[k * 3 + 1] = minY + (p[k * 3 + 1] - minY) * g;
        }
    }

    private void emitElement(Map<String, Object> el, Map<String, String> tex, int rx, int ry, BlockStateString s, List<Quad> quads) {
        float[] from = vec(el.get("from"));
        float[] to = vec(el.get("to"));
        // 26.4 plants say "shade_direction_override": "up" (lit like a top face) where older models said "shade": false
        boolean shade = !Boolean.FALSE.equals(el.get("shade")) && !"up".equals(el.get("shade_direction_override"));
        Map<String, Object> faces = Json.obj(el.get("faces"));
        Map<String, Object> rot = el.get("rotation") == null ? null : Json.obj(el.get("rotation"));
        boolean fullBox = from[0] == 0 && from[1] == 0 && from[2] == 0 && to[0] == 16 && to[1] == 16 && to[2] == 16;
        for (Map.Entry<String, Object> fe : faces.entrySet()) {
            int dir = dirIndex(fe.getKey());
            if (dir < 0) continue;
            Map<String, Object> face = Json.obj(fe.getValue());
            String texRef = resolve(tex, (String) face.get("texture"));
            if (texRef == null) continue;
            float[] uv = face.get("uv") != null ? uv4(face.get("uv")) : defaultUv(dir, from, to);
            TextureBank.Avg avg = textures.average(texRef, uv[0], uv[1], uv[2], uv[3]);
            float[] col = {avg.r(), avg.g(), avg.b()};
            if (face.get("tintindex") != null) Tints.apply(s, col);
            float alpha = 1f;
            if (Special.isGlassLike(s.path())) {
                alpha = Math.max(0.28f, Math.min(0.75f, avg.coverage() * avg.meanAlpha() + 0.15f));
            } else if (avg.meanAlpha() < 0.95f && avg.coverage() > 0.0f) {
                alpha = Math.max(0.35f, avg.meanAlpha());
            }
            float[] p = faceCorners(dir, from, to);
            // plants (crossed planes, unshaded): draw them the size of the drawn part of their texture, so a flower
            // is a small stalk instead of a coloured sheet
            if (rot != null && !shade && avg.coverage() < 0.8f) shrinkPlant(p, avg.coverage());
            if (rot != null) rotateElement(p, rot);
            rotateModel(p, rx, ry);
            for (int k = 0; k < 12; k++) p[k] /= 16f;
            int cull = -1;
            if (face.get("cullface") != null) {
                cull = rotateDir(dirIndex((String) face.get("cullface")), rx, ry);
            } else if (fullBox) {
                cull = rotateDir(dir, rx, ry);
            }
            boolean fullFace = fullBox && rot == null;
            quads.add(new Quad(p, col[0], col[1], col[2], alpha, cull, shade, fullFace && cull >= 0));
        }
    }

    static int dirIndex(String d) {
        for (int i = 0; i < 6; i++) if (DIRS[i].equals(d)) return i;
        if ("bottom".equals(d)) return 0;
        return -1;
    }

    private static float[] uv4(Object o) {
        List<Object> l = Json.arr(o);
        return new float[]{((Number) l.get(0)).floatValue(), ((Number) l.get(1)).floatValue(), ((Number) l.get(2)).floatValue(), ((Number) l.get(3)).floatValue()};
    }

    private static float[] defaultUv(int dir, float[] f, float[] t) {
        return switch (dir) {
            case 0, 1 -> new float[]{f[0], f[2], t[0], t[2]};
            case 2, 3 -> new float[]{f[0], 16 - t[1], t[0], 16 - f[1]};
            default -> new float[]{f[2], 16 - t[1], t[2], 16 - f[1]};
        };
    }

    /** Corners of the box face (in 1/16 units), counter-clockwise seen from outside. */
    static float[] faceCorners(int dir, float[] f, float[] t) {
        float x0 = f[0], y0 = f[1], z0 = f[2], x1 = t[0], y1 = t[1], z1 = t[2];
        return switch (dir) {
            case 0 -> new float[]{x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1};
            case 1 -> new float[]{x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0};
            case 2 -> new float[]{x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0};
            case 3 -> new float[]{x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1};
            case 4 -> new float[]{x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1};
            default -> new float[]{x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0};
        };
    }

    private static void rotateElement(float[] p, Map<String, Object> rot) {
        float[] o = vec(rot.get("origin"));
        Object angObj = rot.get("angle");
        String axis = (String) rot.get("axis");
        if (angObj == null || axis == null) return;
        double a = Math.toRadians(((Number) angObj).doubleValue());
        double c = Math.cos(a), sn = Math.sin(a);
        for (int k = 0; k < 4; k++) {
            double x = p[k * 3] - o[0], y = p[k * 3 + 1] - o[1], z = p[k * 3 + 2] - o[2];
            double nx = x, ny = y, nz = z;
            switch (axis) {
                case "x" -> {
                    ny = y * c - z * sn;
                    nz = y * sn + z * c;
                }
                case "y" -> {
                    nx = x * c + z * sn;
                    nz = -x * sn + z * c;
                }
                default -> {
                    nx = x * c - y * sn;
                    ny = x * sn + y * c;
                }
            }
            p[k * 3] = (float) (nx + o[0]);
            p[k * 3 + 1] = (float) (ny + o[1]);
            p[k * 3 + 2] = (float) (nz + o[2]);
        }
    }

    /** Minecraft variant rotation: x first (north->down for x=90), then y (north->east for y=90), around the block centre. */
    static void rotateModel(float[] p, int rx, int ry) {
        for (int k = 0; k < p.length / 3; k++) {
            double x = p[k * 3] - 8, y = p[k * 3 + 1] - 8, z = p[k * 3 + 2] - 8;
            if (rx != 0) {
                double a = Math.toRadians(rx), c = Math.round(Math.cos(a)), sn = Math.round(Math.sin(a));
                double ny = y * c + z * sn, nz = -y * sn + z * c;
                y = ny;
                z = nz;
            }
            if (ry != 0) {
                double a = Math.toRadians(ry), c = Math.round(Math.cos(a)), sn = Math.round(Math.sin(a));
                double nx = x * c - z * sn, nz = x * sn + z * c;
                x = nx;
                z = nz;
            }
            p[k * 3] = (float) (x + 8);
            p[k * 3 + 1] = (float) (y + 8);
            p[k * 3 + 2] = (float) (z + 8);
        }
    }

    static int rotateDir(int dir, int rx, int ry) {
        if (dir < 0) return dir;
        float[] v = {DIR_VEC[dir][0] * 8 + 8, DIR_VEC[dir][1] * 8 + 8, DIR_VEC[dir][2] * 8 + 8};
        rotateModel(v, rx, ry);
        int x = Math.round((v[0] - 8) / 8), y = Math.round((v[1] - 8) / 8), z = Math.round((v[2] - 8) / 8);
        for (int i = 0; i < 6; i++) {
            if (DIR_VEC[i][0] == x && DIR_VEC[i][1] == y && DIR_VEC[i][2] == z) return i;
        }
        return -1;
    }

    // ------------------------------------------------------------------ helpers for Special

    void box(List<Quad> quads, float x0, float y0, float z0, float x1, float y1, float z1, float[] rgb, float alpha) {
        box(quads, x0, y0, z0, x1, y1, z1, rgb, rgb, alpha, 0);
    }

    /** Axis-aligned box in 1/16 units with separate top colour, rotated by ry degrees around the block centre. */
    void box(List<Quad> quads, float x0, float y0, float z0, float x1, float y1, float z1, float[] side, float[] top, float alpha, int ry) {
        float[] f = {x0, y0, z0};
        float[] t = {x1, y1, z1};
        boolean full = x0 == 0 && y0 == 0 && z0 == 0 && x1 == 16 && y1 == 16 && z1 == 16;
        for (int d = 0; d < 6; d++) {
            float[] p = faceCorners(d, f, t);
            if (ry != 0) rotateModelY(p, ry);
            for (int k = 0; k < 12; k++) p[k] /= 16f;
            float[] c = d == 1 ? top : side;
            quads.add(new Quad(p, c[0], c[1], c[2], alpha, full ? d : -1, true, full && alpha >= 0.999f));
        }
    }

    static void rotateModelY(float[] p, double degrees) {
        double a = Math.toRadians(degrees), c = Math.cos(a), sn = Math.sin(a);
        for (int k = 0; k < p.length / 3; k++) {
            double x = p[k * 3] - 8, z = p[k * 3 + 2] - 8;
            p[k * 3] = (float) (x * c - z * sn + 8);
            p[k * 3 + 2] = (float) (x * sn + z * c + 8);
        }
    }

    /** Rotates already-scaled (0..1) points around the block centre. */
    static void rotateModelY16(float[] p, double degrees) {
        double a = Math.toRadians(degrees), c = Math.cos(a), sn = Math.sin(a);
        for (int k = 0; k < p.length / 3; k++) {
            double x = p[k * 3] - 0.5, z = p[k * 3 + 2] - 0.5;
            p[k * 3] = (float) (x * c - z * sn + 0.5);
            p[k * 3 + 2] = (float) (x * sn + z * c + 0.5);
        }
    }

    float[] texColor(String ref) {
        TextureBank.Avg a = textures.average(ref, 0, 0, 16, 16);
        return new float[]{a.r(), a.g(), a.b()};
    }
}

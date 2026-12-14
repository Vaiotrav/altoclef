package altoclef.schemgen.render;

import altoclef.schemgen.core.BlockStateString;

/** Biome/state tints for faces with a tintindex (plains biome colours). */
final class Tints {
    private Tints() {
    }

    private static final float[] GRASS = rgb(0x91BD59);
    private static final float[] FOLIAGE = rgb(0x77AB2F);
    private static final float[] BIRCH = rgb(0x80A755);
    private static final float[] SPRUCE = rgb(0x619961);
    private static final float[] WATER = rgb(0x3F76E4);
    private static final float[] LILY = rgb(0x208030);
    private static final float[] DRY = rgb(0xA0835C);

    static float[] rgb(int c) {
        return new float[]{((c >> 16) & 0xFF) / 255f, ((c >> 8) & 0xFF) / 255f, (c & 0xFF) / 255f};
    }

    static void apply(BlockStateString s, float[] col) {
        float[] t = tint(s);
        if (t == null) return;
        col[0] *= t[0];
        col[1] *= t[1];
        col[2] *= t[2];
    }

    static float[] tint(BlockStateString s) {
        String p = s.path();
        if (p.equals("birch_leaves")) return BIRCH;
        if (p.equals("spruce_leaves")) return SPRUCE;
        if (p.endsWith("leaves") || p.equals("vine")) return FOLIAGE;
        if (p.equals("lily_pad")) return LILY;
        if (p.contains("water") || p.equals("bubble_column")) return WATER;
        if (p.equals("leaf_litter")) return DRY;
        if (p.equals("melon_stem") || p.equals("pumpkin_stem")) {
            int age = Integer.parseInt(s.get("age", "7"));
            return new float[]{age * 32 / 255f, (255 - age * 8) / 255f, age * 4 / 255f};
        }
        if (p.startsWith("attached_") && p.endsWith("_stem")) return rgb(0xE0C71C);
        if (p.equals("redstone_wire")) {
            float f = Integer.parseInt(s.get("power", "0")) / 15f;
            float r = f * 0.6f + (f > 0 ? 0.4f : 0.3f);
            float g = Math.max(0f, Math.min(1f, f * f * 0.7f - 0.5f));
            float b = Math.max(0f, Math.min(1f, f * f * 0.6f - 0.7f));
            return new float[]{r, g, b};
        }
        return GRASS;
    }
}

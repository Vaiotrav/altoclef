package altoclef.schemgen.render;

import altoclef.schemgen.core.BlockStateString;

import java.util.List;

/** Stand-in shapes for blocks the game draws with entity renderers (no model geometry), and fluids. */
enum Special {
    NOTHING, CHEST, BANNER, WALL_BANNER, SHULKER, HEAD, WALL_HEAD, POT, WATER, LAVA, STATUE;

    static Special of(String path) {
        switch (path) {
            case "air", "cave_air", "void_air", "barrier", "light", "structure_void", "moving_piston", "end_portal",
                 "end_gateway", "conduit" -> {
                return NOTHING;
            }
            case "water", "bubble_column" -> {
                return WATER;
            }
            case "lava" -> {
                return LAVA;
            }
            case "decorated_pot" -> {
                return POT;
            }
            default -> {
            }
        }
        if (path.endsWith("chest")) return CHEST;
        if (path.endsWith("_wall_banner")) return WALL_BANNER;
        if (path.endsWith("_banner")) return BANNER;
        if (path.endsWith("shulker_box")) return SHULKER;
        if (path.endsWith("_wall_head") || path.endsWith("_wall_skull")) return WALL_HEAD;
        if (path.endsWith("_head") && !path.equals("piston_head") || path.endsWith("_skull")) return HEAD;
        if (path.endsWith("golem_statue")) return STATUE;
        return null;
    }

    static boolean isGlassLike(String path) {
        return path.contains("glass") || path.equals("ice") || path.equals("slime_block") || path.equals("honey_block");
    }

    private static int facingDeg(String facing) {
        // model space faces north at 0; Minecraft y-rotation: east = 90, south = 180, west = 270
        return switch (facing == null ? "north" : facing) {
            case "east" -> 90;
            case "south" -> 180;
            case "west" -> 270;
            default -> 0;
        };
    }

    static void water(ModelBank m, List<ModelBank.Quad> quads, float height) {
        float[] c = Tints.rgb(0x3F76E4);
        float[] base = m.texColor("minecraft:block/water_still");
        float[] col = {base[0] * c[0], base[1] * c[1], base[2] * c[2]};
        m.box(quads, 0, 0, 0, 16, height * 16, 16, col, col, 0.55f, 0);
    }

    void emit(ModelBank m, BlockStateString s, List<ModelBank.Quad> q) {
        String p = s.path();
        switch (this) {
            case NOTHING -> {
            }
            case WATER -> water(m, q, 14f / 16f);
            case LAVA -> {
                float[] c = m.texColor("minecraft:block/lava_still");
                m.box(q, 0, 0, 0, 16, 14, 16, c, c, 1f, 0);
            }
            case CHEST -> {
                String tex = switch (p) {
                    case "trapped_chest" -> "entity/chest/trapped";
                    case "ender_chest" -> "entity/chest/ender";
                    default -> {
                        if (p.contains("copper")) {
                            String age = p.contains("oxidized") ? "_oxidized" : p.contains("weathered") ? "_weathered" : p.contains("exposed") ? "_exposed" : "";
                            yield "entity/chest/copper" + age;
                        }
                        yield "entity/chest/normal";
                    }
                };
                float[] c = m.texColor("minecraft:" + tex);
                float[] top = {c[0] * 1.05f, c[1] * 1.05f, c[2] * 1.05f};
                // single chest box in model space facing north; double halves reach the shared edge
                float x0 = 1, x1 = 15;
                String type = s.get("type", "single");
                // LEFT connects clockwise of facing (north -> east = +x in model space), RIGHT counter-clockwise
                if (type.equals("left")) x1 = 16;
                if (type.equals("right")) x0 = 0;
                int ry = facingDeg(s.get("facing"));
                m.box(q, x0, 0, 1, x1, 14, 15, c, top, 1f, ry);
                float[] latch = {0.25f, 0.25f, 0.27f};
                if (type.equals("single")) m.box(q, 7, 7, 0, 9, 11, 1, latch, latch, 1f, ry);
            }
            case BANNER, WALL_BANNER -> {
                String color = p.substring(0, p.indexOf(this == BANNER ? "_banner" : "_wall_banner"));
                float[] cloth = m.texColor("minecraft:block/" + color + "_wool");
                float[] pole = m.texColor("minecraft:block/oak_planks");
                if (this == BANNER) {
                    double deg = Integer.parseInt(s.get("rotation", "0")) * 22.5;
                    List<ModelBank.Quad> parts = new java.util.ArrayList<>();
                    m.box(parts, 7, 0, 7, 9, 28, 9, pole, pole, 1f, 0);
                    m.box(parts, 7, 28, 6, 9, 30, 10, pole, pole, 1f, 0);
                    m.box(parts, 1, 2, 9, 15, 28, 10, cloth, cloth, 1f, 0);
                    for (ModelBank.Quad qq : parts) ModelBank.rotateModelY16(qq.p, deg);
                    q.addAll(parts);
                } else {
                    int ry = facingDeg(s.get("facing"));
                    // hangs on the wall behind it: model faces north, so the wall is at +z (south side)
                    m.box(q, 1, -14, 14, 15, 12, 15, cloth, cloth, 1f, ry);
                    m.box(q, 0, 12, 13, 16, 14, 15, pole, pole, 1f, ry);
                }
            }
            case SHULKER -> {
                String color = p.equals("shulker_box") ? "purple" : p.substring(0, p.indexOf("_shulker_box"));
                float[] c = m.texColor("minecraft:block/" + color + "_wool");
                m.box(q, 0, 0, 0, 16, 16, 16, c, c, 1f, 0);
            }
            case HEAD, WALL_HEAD -> {
                float[] c = headColor(m, p);
                if (this == HEAD) {
                    m.box(q, 4, 0, 4, 12, 8, 12, c, c, 1f, 0);
                } else {
                    m.box(q, 4, 4, 8, 12, 12, 16, c, c, 1f, facingDeg(s.get("facing")));
                }
            }
            case POT -> {
                float[] c = m.texColor("minecraft:block/terracotta");
                m.box(q, 1, 0, 1, 15, 16, 15, c, c, 1f, 0);
            }
            case STATUE -> {
                float[] c = m.texColor("minecraft:block/copper_block");
                m.box(q, 4, 0, 4, 12, 14, 12, c, c, 1f, 0);
            }
        }
    }

    private static float[] headColor(ModelBank m, String p) {
        if (p.startsWith("skeleton")) return m.texColor("minecraft:block/bone_block_side");
        if (p.startsWith("wither")) return m.texColor("minecraft:block/coal_block");
        if (p.startsWith("creeper")) return m.texColor("minecraft:block/lime_concrete");
        if (p.startsWith("zombie")) return m.texColor("minecraft:block/green_concrete");
        if (p.startsWith("piglin")) return m.texColor("minecraft:block/pink_terracotta");
        if (p.startsWith("dragon")) return m.texColor("minecraft:block/black_concrete");
        return m.texColor("minecraft:block/brown_wool");
    }
}

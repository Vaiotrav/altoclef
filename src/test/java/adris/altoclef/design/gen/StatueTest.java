package adris.altoclef.design.gen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import adris.altoclef.design.BlockGrid;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class StatueTest {
   /** Plain colours for the wool palette, so tests know which block a colour turns into. */
   private static final Map<String, Integer> WOOL = new HashMap<>();

   static {
      WOOL.put("minecraft:white_wool", 0xF0F0F0);
      WOOL.put("minecraft:black_wool", 0x151515);
      WOOL.put("minecraft:red_wool", 0xC03030);
      WOOL.put("minecraft:lime_wool", 0x70C020);
      WOOL.put("minecraft:blue_wool", 0x3040B0);
      WOOL.put("minecraft:yellow_wool", 0xF0D030);
      WOOL.put("minecraft:brown_wool", 0x734A2A);
      WOOL.put("minecraft:gray_wool", 0x404448);
   }

   private static final ColorSource COLORS = id -> WOOL.getOrDefault(id, -1);

   /** A skin with one colour per part: head red, body lime, arms blue, legs yellow. */
   private static int[] partsSkin(boolean slim) {
      int[] px = new int[64 * 64];
      fill(px, 0, 0, 32, 16, 0xFFC03030);
      fill(px, 16, 16, 40, 32, 0xFF70C020);
      fill(px, 40, 16, 56, 32, 0xFF3040B0);
      fill(px, 32, 48, 48, 64, 0xFF3040B0);
      fill(px, 0, 16, 16, 32, 0xFFF0D030);
      fill(px, 16, 48, 32, 64, 0xFFF0D030);
      if (slim) {
         fill(px, 54, 20, 56, 32, 0);
      }

      return px;
   }

   private static void fill(int[] px, int x0, int y0, int x1, int y1, int argb) {
      for (int y = y0; y < y1; y++) {
         for (int x = x0; x < x1; x++) {
            px[y * 64 + x] = argb;
         }
      }
   }

   private static String block(BlockGrid g, int x, int y, int z) {
      return g.get(x, y, z).replace("minecraft:", "");
   }

   @Test
   void skinShapes() {
      assertFalse(TestSkins.builder().slim);
      assertTrue(TestSkins.ranger().slim, "slim arms are detected from the empty columns");
      assertTrue(Skin.of(TestSkins.builderPixels(), 64, 64, true).slim, "forced slim");
      IllegalArgumentException bad = assertThrows(IllegalArgumentException.class, () -> Skin.of(new int[50 * 50], 50, 50, null));
      assertTrue(bad.getMessage().contains("64x64"));
      // An HD skin (twice as big) reads as the same skin.
      int[] small = TestSkins.builderPixels();
      int[] big = new int[128 * 128];
      for (int y = 0; y < 128; y++) {
         for (int x = 0; x < 128; x++) {
            big[y * 128 + x] = small[(y / 2) * 64 + x / 2];
         }
      }

      Skin hd = Skin.of(big, 128, 128, null);
      assertEquals(TestSkins.builder().color(Skin.Part.HEAD, Skin.Face.FRONT, 2, 4), hd.color(Skin.Part.HEAD, Skin.Face.FRONT, 2, 4));
   }

   @Test
   void oldSkinsMirrorTheRightLimbs() {
      int[] full = TestSkins.builderPixels();
      // Make the right leg's front asymmetric so mirroring shows.
      full[20 * 64 + 4] = 0xFFFF0000;
      int[] legacy = new int[64 * 32];
      System.arraycopy(full, 0, legacy, 0, 64 * 32);
      Skin s = Skin.of(legacy, 64, 32, null);
      assertTrue(s.legacy);
      assertFalse(s.slim, "old skins are always wide");
      // Right leg front column 0 (red) shows up as the left leg front's last column.
      assertEquals(0xFFFF0000, s.color(Skin.Part.RIGHT_LEG, Skin.Face.FRONT, 0, 0));
      assertEquals(0xFFFF0000, s.color(Skin.Part.LEFT_LEG, Skin.Face.FRONT, 3, 0));
      // The left leg's outer side is the right leg's outer side.
      for (int j = 0; j < 12; j++) {
         for (int i = 0; i < 4; i++) {
            assertEquals(s.color(Skin.Part.RIGHT_LEG, Skin.Face.RIGHT, i, j), s.color(Skin.Part.LEFT_LEG, Skin.Face.LEFT, 3 - i, j));
         }
      }
   }

   @Test
   void solidHatOnOldSkinIsIgnored() {
      int[] legacy = new int[64 * 32];
      System.arraycopy(partsSkin(false), 0, legacy, 0, 64 * 32);
      fill(legacy, 32, 0, 64, 16, 0xFF000000);
      fill(legacy, 32, 16, 64, 32, 0xFF3040B0);
      fill(legacy, 32, 16, 40, 32, 0xFF70C020);
      Skin s = Skin.of(legacy, 64, 32, null);
      assertEquals(0xFFC03030, s.color(Skin.Part.HEAD, Skin.Face.FRONT, 3, 3), "an all-black hat layer on an old skin is not drawn");
      int[] modern = partsSkin(false);
      fill(modern, 32, 0, 64, 16, 0xFF000000);
      assertEquals(0xFF000000, Skin.of(modern, 64, 64, null).color(Skin.Part.HEAD, Skin.Face.FRONT, 3, 3), "on new skins the hat is drawn");
   }

   @Test
   void baseLayerIsOpaque() {
      int[] px = partsSkin(false);
      px[8 * 64 + 8] = 0x00123456;
      Skin s = Skin.of(px, 64, 64, null);
      assertEquals(0xFF123456, s.color(Skin.Part.HEAD, Skin.Face.FRONT, 0, 0));
   }

   @Test
   void partsLandWhereTheyBelong() {
      GenResult r = StatueGen.generate(Skin.of(partsSkin(false), 64, 64, null), "test", 1, "wool", "stand", false, COLORS);
      BlockGrid g = r.grid();
      // Pedestal ring of 2 round a 16 x 8 figure; 1 foundation layer + 3 pedestal layers + 32.
      assertEquals(20, g.width());
      assertEquals(12, g.length());
      assertEquals(36, g.height());
      assertEquals(1, r.groundOffset());
      int ox = 2;
      int oy = 4;
      int oz = 2;
      assertEquals("red_wool", block(g, ox + 6, oy + 28, oz), "face");
      assertEquals("lime_wool", block(g, ox + 6, oy + 18, oz + 2), "body front");
      assertEquals("blue_wool", block(g, ox + 14, oy + 18, oz + 2), "right arm (on +x)");
      assertEquals("blue_wool", block(g, ox + 1, oy + 18, oz + 2), "left arm");
      assertEquals("yellow_wool", block(g, ox + 9, oy + 5, oz + 2), "right leg");
      assertEquals("yellow_wool", block(g, ox + 5, oy + 5, oz + 2), "left leg");
      assertTrue(g.state(ox + 1, oy + 5, oz + 2).isAir() || g.state(ox + 1, oy + 5, oz + 2).isVoid(), "nothing beside the legs");
      assertEquals("cobblestone", block(g, ox + 6, oy + 28, oz + 4), "the head is cobblestone inside");
      assertTrue(g.get(ox - 2, 1, oz).contains("stairs"), "pedestal steps");
      assertTrue(g.get(ox, 0, oz).contains("cobblestone"), "foundation");
   }

   @Test
   void faceIsNotMirrored() {
      int[] px = partsSkin(false);
      // The front of the head: the picture's left half (the player's right side) blue, right half white.
      fill(px, 8, 8, 12, 16, 0xFF3040B0);
      fill(px, 12, 8, 16, 16, 0xFFF0F0F0);
      BlockGrid g = StatueGen.generate(Skin.of(px, 64, 64, null), "test", 1, "wool", "stand", false, COLORS).grid();
      // Facing the statue (from the north), its right side is on your left, which is +x.
      assertEquals("blue_wool", block(g, 2 + 11, 4 + 28, 2));
      assertEquals("white_wool", block(g, 2 + 4, 4 + 28, 2));
   }

   @Test
   void slimArmsAndWave() {
      BlockGrid slim = StatueGen.generate(Skin.of(partsSkin(true), 64, 64, null), "test", 1, "wool", "stand", false, COLORS).grid();
      assertEquals("blue_wool", block(slim, 2 + 14, 4 + 18, 2 + 2));
      assertTrue(slim.state(2 + 15, 4 + 18, 2 + 2).isAir() || slim.state(2 + 15, 4 + 18, 2 + 2).isVoid(), "slim arms are 3 wide");
      BlockGrid wave = StatueGen.generate(Skin.of(partsSkin(false), 64, 64, null), "test", 1, "wool", "wave", false, COLORS).grid();
      assertEquals("blue_wool", block(wave, 2 + 13, 4 + 30, 2 + 2), "the right arm is up beside the head");
      assertTrue(wave.state(2 + 13, 4 + 14, 2 + 2).isAir() || wave.state(2 + 13, 4 + 14, 2 + 2).isVoid(), "and not down");
      assertEquals("blue_wool", block(wave, 2 + 1, 4 + 14, 2 + 2), "the left arm stays down");
   }

   @Test
   void scales() {
      assertEquals(16, StatueGen.figureSize(0.5)[1]);
      assertEquals(48, StatueGen.figureSize(1.5)[1]);
      assertEquals(64, StatueGen.figureSize(2)[1]);
      BlockGrid half = StatueGen.generate(TestSkins.builder(), "b", 0.5, "natural", "stand", false, id -> 0x808080 + id.length()).grid();
      assertEquals(8 + 4, half.width());
      assertEquals(1 + 3 + 16, half.height());
      BlockGrid two = StatueGen.generate(TestSkins.builder(), "b", 2, "wool", "stand", false, COLORS).grid();
      assertEquals(32 + 6, two.width());
      assertEquals(1 + 4 + 64, two.height());
   }

   @Test
   void onlyPaletteBlocksOnTheSurface() {
      Set<String> allowed = new HashSet<>(StatuePalettes.blocks("natural"));
      allowed.addAll(List.of("minecraft:cobblestone", "minecraft:stone_bricks", "minecraft:smooth_stone", "minecraft:polished_andesite",
         "minecraft:structure_void", "minecraft:air"));
      BlockGrid g = StatueGen.generate(TestSkins.ranger(), "r", 1, "natural", "wave", true, id -> 0x101010 * (1 + Math.abs(id.hashCode()) % 15)).grid();
      for (String state : g.palette()) {
         String id = state.contains("[") ? state.substring(0, state.indexOf('[')) : state;
         assertTrue(allowed.contains(id) || id.equals("minecraft:stone_brick_stairs"), state);
      }
   }

   @Test
   void sameSkinSameStatue() {
      BlockGrid a = StatueGen.generate(TestSkins.builder(), "b", 1, "wool", "wave", true, COLORS).grid();
      BlockGrid b = StatueGen.generate(TestSkins.builder(), "b", 1, "wool", "wave", true, COLORS).grid();
      for (int y = 0; y < a.height(); y++) {
         for (int z = 0; z < a.length(); z++) {
            for (int x = 0; x < a.width(); x++) {
               assertEquals(a.get(x, y, z), b.get(x, y, z));
            }
         }
      }
   }

   @Test
   void colourMatching() {
      ColorMatch m = new ColorMatch(List.copyOf(WOOL.keySet()), COLORS, false);
      assertEquals("minecraft:red_wool", m.nearest(0xC03030));
      assertEquals("minecraft:red_wool", m.nearest(0xB02828), "close to red");
      assertEquals("minecraft:white_wool", m.nearest(0xFFFFFF));
      assertEquals("minecraft:black_wool", m.nearest(0x000000));
      assertEquals(-1, m.colorOf("minecraft:pink_wool"), "blocks without a colour are left out");
      // Dithering a colour halfway between two blocks uses both, in a fixed pattern.
      Map<String, Integer> bw = Map.of("minecraft:light_gray_wool", 0xA0A0A0, "minecraft:gray_wool", 0x505050);
      ColorMatch d = new ColorMatch(List.copyOf(bw.keySet()), id -> bw.getOrDefault(id, -1), true);
      Set<String> used = new HashSet<>();
      for (int v = 0; v < 4; v++) {
         for (int u = 0; u < 4; u++) {
            used.add(d.pick(0x787878, u, v));
         }
      }

      assertEquals(2, used.size(), "a grey between two greys is drawn as a mix of both");
      assertEquals(d.pick(0x787878, 1, 2), d.pick(0x787878, 5, 6), "the pattern repeats every 4 blocks");
      ColorMatch flat = new ColorMatch(List.copyOf(bw.keySet()), id -> bw.getOrDefault(id, -1), false);
      Set<String> one = new HashSet<>();
      for (int u = 0; u < 4; u++) {
         one.add(flat.pick(0x787878, u, 0));
      }

      assertEquals(1, one.size(), "without dithering one block");
   }

   @Test
   void oklabRoundTrip() {
      for (int c : new int[]{0x000000, 0xFFFFFF, 0xC03030, 0x3040B0, 0x70C020, 0x808080, 0x123456}) {
         int back = Oklab.toRgb(Oklab.fromRgb(c));
         for (int shift = 0; shift <= 16; shift += 8) {
            assertTrue(Math.abs((c >> shift & 255) - (back >> shift & 255)) <= 1, Integer.toHexString(c) + " -> " + Integer.toHexString(back));
         }
      }

      assertTrue(Oklab.distance2(Oklab.fromRgb(0xC03030), Oklab.fromRgb(0xB02828)) < Oklab.distance2(Oklab.fromRgb(0xC03030), Oklab.fromRgb(0x30C030)));
   }

   @Test
   void palettes() {
      assertEquals("natural", StatuePalettes.resolve("NATURAL"));
      assertEquals("all", StatuePalettes.resolve("colorful"));
      assertNull(StatuePalettes.resolve("plaid"));
      assertEquals(17, StatuePalettes.blocks("terracotta").size());
      assertEquals(16, StatuePalettes.blocks("wool").size());
      assertEquals(16, StatuePalettes.blocks("concrete").size());
      List<String> all = StatuePalettes.blocks("all");
      assertTrue(all.containsAll(StatuePalettes.blocks("natural")) && all.containsAll(StatuePalettes.blocks("concrete")));
      assertEquals(all.size(), new HashSet<>(all).size(), "no block twice");
      for (String id : all) {
         assertFalse(id.contains("copper") || id.contains("powder") || id.contains("ice") || id.contains("leaves") || id.endsWith(":sand")
            || id.endsWith("red_sand") || id.endsWith("gravel") || id.endsWith("_log") || id.contains("coral"), id
            + " doesn't stay as placed or isn't the same on every side");
      }
   }

   @Test
   void mojangProfiles() {
      assertTrue(SkinProfile.validName("Notch"));
      assertTrue(SkinProfile.validName("a_b_9"));
      assertFalse(SkinProfile.validName("two words"));
      assertFalse(SkinProfile.validName("waytoolongname_12345"));
      assertEquals("069a79f444e94726a5befca90e38aaf5", SkinProfile.idFromLookup("{\"id\":\"069a79f444e94726a5befca90e38aaf5\",\"name\":\"Notch\"}"));
      assertNull(SkinProfile.idFromLookup("{\"errorMessage\":\"Couldn't find any profile with name x\"}"));
      assertNull(SkinProfile.idFromLookup("not json"));
      String textures = "{\"timestamp\":1,\"profileName\":\"Someone\",\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/abc\","
         + "\"metadata\":{\"model\":\"slim\"}}}}";
      String profile = "{\"id\":\"x\",\"name\":\"Someone\",\"properties\":[{\"name\":\"textures\",\"value\":\""
         + Base64.getEncoder().encodeToString(textures.getBytes(StandardCharsets.UTF_8)) + "\"}]}";
      SkinProfile.Found found = SkinProfile.skinFromProfile(profile);
      assertNotNull(found);
      assertEquals("https://textures.minecraft.net/texture/abc", found.url());
      assertTrue(found.slim());
      String classic = textures.replace(",\"metadata\":{\"model\":\"slim\"}", "");
      String profile2 = "{\"properties\":[{\"name\":\"textures\",\"value\":\"" + Base64.getEncoder().encodeToString(classic.getBytes(StandardCharsets.UTF_8))
         + "\"}]}";
      assertFalse(SkinProfile.skinFromProfile(profile2).slim());
      String none = "{\"properties\":[{\"name\":\"textures\",\"value\":\"" + Base64.getEncoder().encodeToString("{\"textures\":{}}".getBytes(StandardCharsets.UTF_8))
         + "\"}]}";
      assertNull(SkinProfile.skinFromProfile(none), "no skin set: default skin");
   }

   @Test
   void pictures() {
      BlockGrid g = new BlockGrid(3, 2, 2);
      g.set(0, 0, 1, "minecraft:red_wool");
      g.set(2, 1, 0, "minecraft:blue_wool");
      Picture front = Picture.front(g, COLORS);
      assertEquals(3, front.width());
      assertEquals(2, front.height());
      // +x is on the left of the front view; the top row is the highest layer.
      assertEquals(0x3040B0, front.at(0, 0));
      assertTrue(front.at(2, 1) != Picture.EMPTY && front.at(2, 1) != 0xC03030, "further back is darker");
      assertEquals(Picture.EMPTY, front.at(1, 0));
      Picture top = Picture.top(g, COLORS);
      assertEquals(2, top.height());
      // From above, the front (z = 0) is at the bottom.
      assertTrue(top.at(0, 1) != Picture.EMPTY);
      assertTrue(top.at(2, 0) != Picture.EMPTY);
      assertEquals(Picture.EMPTY, top.at(1, 1));
   }
}

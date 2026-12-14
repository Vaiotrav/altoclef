package adris.altoclef.ui.autopilot.layout;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Minecraft's default font, read from the game's own bitmap font files: the same glyphs and widths as in game (space
 * is 4, each glyph is its last used column plus 1, bold adds 1). Falls back to a plain 6 px font without the files.
 */
final class MockFont implements Measure {
   record Glyph(BufferedImage sheet, int sx, int sy, int cellW, int cellH, float scale, int ascent, int advance) {
   }

   private final Map<Integer, Glyph> glyphs = new HashMap<>();
   final boolean real;

   MockFont() {
      boolean ok = false;
      try {
         byte[] json = MockAssets.read("assets/minecraft/font/include/default.json");
         if (json != null) {
            JsonNode root = new ObjectMapper().readTree(new String(json, StandardCharsets.UTF_8));
            for (JsonNode p : root.get("providers")) {
               if (!"bitmap".equals(p.path("type").asText())) {
                  continue;
               }

               this.load(p);
            }

            ok = !this.glyphs.isEmpty();
         }
      } catch (IOException | RuntimeException e) {
         ok = false;
      }

      this.real = ok;
   }

   private void load(JsonNode p) throws IOException {
      String file = p.get("file").asText();
      String path = "assets/" + file.replace("minecraft:", "minecraft/textures/");
      byte[] png = MockAssets.read(path);
      if (png == null) {
         return;
      }

      BufferedImage sheet = ImageIO.read(new ByteArrayInputStream(png));
      int rows = p.get("chars").size();
      int cols = p.get("chars").get(0).asText().codePointCount(0, p.get("chars").get(0).asText().length());
      int cellW = sheet.getWidth() / cols;
      int cellH = sheet.getHeight() / rows;
      int height = p.path("height").asInt(8);
      int ascent = p.path("ascent").asInt(7);
      float scale = (float)height / cellH;
      int r = 0;
      for (JsonNode rowNode : p.get("chars")) {
         String row = rowNode.asText();
         int c = 0;
         for (int i = 0; i < row.length(); ) {
            int cp = row.codePointAt(i);
            i += Character.charCount(cp);
            if (cp != 0 && cp != ' ' && !this.glyphs.containsKey(cp)) {
               int w = actualWidth(sheet, c * cellW, r * cellH, cellW, cellH);
               int advance = (int)(0.5F + w * scale) + 1;
               this.glyphs.put(cp, new Glyph(sheet, c * cellW, r * cellH, cellW, cellH, scale, ascent, advance));
            }

            c++;
         }

         r++;
      }
   }

   private static int actualWidth(BufferedImage img, int x0, int y0, int w, int h) {
      for (int x = w - 1; x >= 0; x--) {
         for (int y = 0; y < h; y++) {
            if ((img.getRGB(x0 + x, y0 + y) >>> 24) != 0) {
               return x + 1;
            }
         }
      }

      return 0;
   }

   int advance(int cp) {
      if (cp == ' ') {
         return 4;
      }

      if (!this.real) {
         return 6;
      }

      Glyph g = this.glyphs.get(cp);
      return g == null ? 8 : g.advance();
   }

   Glyph glyph(int cp) {
      return this.glyphs.get(cp);
   }

   @Override
   public int width(String text) {
      if (text == null) {
         return 0;
      }

      int w = 0;
      for (int i = 0; i < text.length(); ) {
         int cp = text.codePointAt(i);
         i += Character.charCount(cp);
         w += this.advance(cp);
      }

      return w;
   }
}

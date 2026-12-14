package adris.altoclef.ui.notify;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;

/**
 * A tiny stand-in for Minecraft's GUI drawing (fill, outline, text with the game's own bitmap font, nine-slice sprites),
 * one image pixel per GUI pixel, for the docs/quiet-ui mocks. Assets come from the Minecraft jar Loom downloaded.
 */
final class MockCanvas {
   /** The game's font and the widget sprites the mocks use. */
   static final class Assets {
      final BufferedImage ascii;
      final int[] advance = new int[128];
      final int[] glyphW = new int[128];
      final Map<String, BufferedImage> sprites = new HashMap<>();

      private Assets(Map<String, BufferedImage> images) {
         this.ascii = images.get("font/ascii");
         for (int c = 33; c < 127; c++) {
            int cx = c % 16 * 8;
            int cy = c / 16 * 8;
            int right = -1;
            for (int x = 7; x >= 0 && right < 0; x--) {
               for (int y = 0; y < 8; y++) {
                  if ((this.ascii.getRGB(cx + x, cy + y) >>> 24) != 0) {
                     right = x;
                     break;
                  }
               }
            }

            this.glyphW[c] = right + 1;
            this.advance[c] = right + 2;
         }

         this.advance[' '] = 4;
         for (Map.Entry<String, BufferedImage> e : images.entrySet()) {
            if (e.getKey().startsWith("gui/sprites/")) {
               this.sprites.put(e.getKey().substring("gui/sprites/".length()), e.getValue());
            }
         }
      }

      static final String[] NEEDED = {
         "font/ascii", "gui/sprites/widget/button", "gui/sprites/widget/button_disabled", "gui/sprites/widget/button_highlighted",
         "gui/sprites/widget/text_field", "gui/sprites/widget/text_field_highlighted", "gui/sprites/tooltip/background",
         "gui/sprites/tooltip/frame"
      };

      /** From the test classpath, else from Loom's Minecraft jar; null when neither is there. */
      static Assets load() throws IOException {
         Map<String, BufferedImage> images = new HashMap<>();
         boolean all = true;
         for (String name : NEEDED) {
            try (InputStream in = MockCanvas.class.getResourceAsStream("/assets/minecraft/textures/" + name + ".png")) {
               if (in == null) {
                  all = false;
                  break;
               }

               images.put(name, ImageIO.read(in));
            }
         }

         if (all) {
            return new Assets(images);
         }

         for (Path jar : candidateJars()) {
            if (Files.isRegularFile(jar)) {
               images.clear();
               try (ZipFile zip = new ZipFile(jar.toFile())) {
                  for (String name : NEEDED) {
                     ZipEntry e = zip.getEntry("assets/minecraft/textures/" + name + ".png");
                     if (e == null) {
                        break;
                     }

                     try (InputStream in = zip.getInputStream(e)) {
                        images.put(name, ImageIO.read(in));
                     }
                  }
               }

               if (images.size() == NEEDED.length) {
                  return new Assets(images);
               }
            }
         }

         return null;
      }

      private static List<Path> candidateJars() {
         List<Path> out = new ArrayList<>();
         List<Path> homes = new ArrayList<>();
         String gradleHome = System.getenv("GRADLE_USER_HOME");
         if (gradleHome != null) {
            homes.add(Paths.get(gradleHome));
         }

         homes.add(Paths.get(System.getProperty("user.home"), ".gradle"));
         for (Path home : homes) {
            out.add(home.resolve("caches/fabric-loom/minecraftMaven/net/minecraft/minecraft-merged-deobf/26.4/minecraft-merged-deobf-26.4.jar"));
            out.add(home.resolve("caches/fabric-loom/26.4/minecraft-client.jar"));
         }

         return out;
      }
   }

   final BufferedImage img;
   final Assets assets;
   private int dx;
   private int dy;

   MockCanvas(int width, int height, Assets assets) {
      this.img = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
      this.assets = assets;
   }

   int width() {
      return this.img.getWidth();
   }

   int height() {
      return this.img.getHeight();
   }

   /** Draw everything after this offset by (x, y), like the toast manager's pose translation. */
   void translate(int x, int y) {
      this.dx = x;
      this.dy = y;
   }

   void blend(int x, int y, int argb) {
      x += this.dx;
      y += this.dy;
      if (x < 0 || y < 0 || x >= this.img.getWidth() || y >= this.img.getHeight()) {
         return;
      }

      int a = argb >>> 24;
      if (a == 0) {
         return;
      }

      if (a == 255) {
         this.img.setRGB(x, y, argb);
         return;
      }

      int dst = this.img.getRGB(x, y);
      int da = dst >>> 24;
      float sa = a / 255F;
      float outA = sa + da / 255F * (1 - sa);
      int r = mix(argb >> 16 & 255, dst >> 16 & 255, sa, da, outA);
      int gr = mix(argb >> 8 & 255, dst >> 8 & 255, sa, da, outA);
      int b = mix(argb & 255, dst & 255, sa, da, outA);
      this.img.setRGB(x, y, Math.round(outA * 255) << 24 | r << 16 | gr << 8 | b);
   }

   private static int mix(int src, int dst, float sa, int da, float outA) {
      if (outA <= 0) {
         return 0;
      }

      return Math.min(255, Math.round((src * sa + dst * (da / 255F) * (1 - sa)) / outA));
   }

   /** Like GuiGraphics.fill: x1/y1 inclusive, x2/y2 exclusive (swapped corners allowed). */
   void fill(int x1, int y1, int x2, int y2, int argb) {
      int ax = Math.min(x1, x2);
      int bx = Math.max(x1, x2);
      int ay = Math.min(y1, y2);
      int by = Math.max(y1, y2);
      for (int y = ay; y < by; y++) {
         for (int x = ax; x < bx; x++) {
            this.blend(x, y, argb);
         }
      }
   }

   /** Like GuiGraphics.outline: a 1 px frame of w x h at (x, y). */
   void outline(int x, int y, int w, int h, int argb) {
      this.fill(x, y, x + w, y + 1, argb);
      this.fill(x, y + h - 1, x + w, y + h, argb);
      this.fill(x, y + 1, x + 1, y + h - 1, argb);
      this.fill(x + w - 1, y + 1, x + w, y + h - 1, argb);
   }

   void gradient(int x1, int y1, int x2, int y2, int top, int bottom) {
      for (int y = y1; y < y2; y++) {
         float t = (y - y1) / (float)Math.max(1, y2 - y1 - 1);
         this.fill(x1, y, x2, y + 1, lerp(top, bottom, t));
      }
   }

   static int lerp(int a, int b, float t) {
      int out = 0;
      for (int shift = 0; shift <= 24; shift += 8) {
         int ca = a >>> shift & 255;
         int cb = b >>> shift & 255;
         out |= Math.round(ca + (cb - ca) * t) << shift;
      }

      return out;
   }

   /** Width of {@code s} in the game font (ASCII; other characters count as 6). */
   int textWidth(String s) {
      int w = 0;
      for (int i = 0; i < s.length(); i++) {
         char c = s.charAt(i);
         w += c < 128 && (c == ' ' || this.assets.advance[c] > 0) ? this.assets.advance[c] : 6;
      }

      return w;
   }

   /** Draw text like GuiGraphics.text: glyph cells 8 px high from y, optional shadow at +1/+1 in a quarter of the colour. */
   void text(String s, int x, int y, int argb, boolean shadow) {
      if ((argb >>> 24) == 0) {
         return;
      }

      if (shadow) {
         int r = (argb >> 16 & 255) / 4;
         int g = (argb >> 8 & 255) / 4;
         int b = (argb & 255) / 4;
         this.glyphs(s, x + 1, y + 1, argb & 0xFF000000 | r << 16 | g << 8 | b);
      }

      this.glyphs(s, x, y, argb);
   }

   void text(String s, int x, int y, int argb) {
      this.text(s, x, y, argb, true);
   }

   private void glyphs(String s, int x, int y, int argb) {
      int pen = x;
      for (int i = 0; i < s.length(); i++) {
         char c = s.charAt(i);
         if (c == ' ') {
            pen += 4;
            continue;
         }

         if (c >= 128 || this.assets.advance[c] == 0) {
            this.outline(pen, y, 5, 7, argb);
            pen += 6;
            continue;
         }

         int cx = c % 16 * 8;
         int cy = c / 16 * 8;
         for (int gy = 0; gy < 8; gy++) {
            for (int gx = 0; gx < this.assets.glyphW[c]; gx++) {
               if ((this.assets.ascii.getRGB(cx + gx, cy + gy) >>> 24) != 0) {
                  this.blend(pen + gx, y + gy, argb);
               }
            }
         }

         pen += this.assets.advance[c];
      }
   }

   /** A nine-slice GUI sprite (edges and middle tiled), tinted by {@code alpha}. */
   void sprite(String name, int x, int y, int w, int h, int border, float alpha) {
      BufferedImage s = this.assets.sprites.get(name);
      int sw = s.getWidth();
      int sh = s.getHeight();
      for (int ty = 0; ty < h; ty++) {
         int sy = slice(ty, h, sh, border);
         for (int tx = 0; tx < w; tx++) {
            int sx = slice(tx, w, sw, border);
            int p = s.getRGB(sx, sy);
            int a = Math.round((p >>> 24) * alpha);
            this.blend(x + tx, y + ty, a << 24 | p & 0xFFFFFF);
         }
      }
   }

   private static int slice(int t, int size, int src, int border) {
      if (t < border) {
         return t;
      }

      if (t >= size - border) {
         return src - (size - t);
      }

      int inner = src - 2 * border;
      return border + (t - border) % inner;
   }

   /** A vanilla button: sprite, then the label centred (grey when inactive). */
   void button(String label, int x, int y, int w, int h, boolean active, boolean hovered) {
      this.sprite(active ? hovered ? "widget/button_highlighted" : "widget/button" : "widget/button_disabled", x, y, w, h, 3, 1F);
      int tw = this.textWidth(label);
      this.text(label, x + (w - tw) / 2, y + (h - 8) / 2, active ? 0xFFFFFFFF : 0xFFA0A0A0);
   }

   /** A vanilla edit box with its text or grey hint. */
   void editBox(String text, String hint, int x, int y, int w, int h, boolean focused) {
      this.sprite(focused ? "widget/text_field_highlighted" : "widget/text_field", x, y, w, h, 1, 1F);
      if (text.isEmpty()) {
         this.text(hint, x + 4, y + (h - 8) / 2, 0xFF808080);
      } else {
         this.text(text, x + 4, y + (h - 8) / 2, 0xFFE0E0E0);
      }
   }

   /** A vanilla tooltip near the mouse: lines of {text, argb}. */
   void tooltip(List<String[]> lines, int mouseX, int mouseY) {
      int w = 0;
      for (String[] line : lines) {
         w = Math.max(w, this.textWidth(line[0]));
      }

      int h = lines.size() * 10 - 2 + (lines.size() > 1 ? 2 : 0);
      int x = mouseX + 12;
      int y = mouseY - 12;
      if (x + w + 4 > this.width()) {
         x = Math.max(4, mouseX - 16 - w);
      }

      if (y + h + 4 > this.height()) {
         y = this.height() - h - 4;
      }

      this.sprite("tooltip/background", x - 3 - 9, y - 3 - 9, w + 6 + 18, h + 6 + 18, 9, 1F);
      this.sprite("tooltip/frame", x - 3 - 9, y - 3 - 9, w + 6 + 18, h + 6 + 18, 10, 1F);
      int ty = y;
      for (int i = 0; i < lines.size(); i++) {
         this.text(lines.get(i)[0], x, ty, (int)Long.parseLong(lines.get(i)[1], 16));
         ty += i == 0 ? 12 : 10;
      }
   }

   /** The picture at {@code scale} screen pixels per GUI pixel (nearest neighbour, like the game). */
   BufferedImage scaled(int scale, int outW, int outH) {
      BufferedImage out = new BufferedImage(outW, outH, BufferedImage.TYPE_INT_RGB);
      for (int y = 0; y < outH; y++) {
         int sy = Math.min(this.img.getHeight() - 1, y / scale);
         for (int x = 0; x < outW; x++) {
            int sx = Math.min(this.img.getWidth() - 1, x / scale);
            out.setRGB(x, y, this.img.getRGB(sx, sy));
         }
      }

      return out;
   }
}

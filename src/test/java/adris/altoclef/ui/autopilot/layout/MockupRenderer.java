package adris.altoclef.ui.autopilot.layout;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * Draws a {@link Scene} the way the game screen does (same colours, the game's own font and item pictures), at one
 * image pixel per GUI pixel; {@link #upscale} gives the real screen size. Used for the PNG mockups in docs/autopilot.
 */
final class MockupRenderer {
   private final MockFont font;
   private final Map<String, BufferedImage> items = new HashMap<>();
   private final Map<String, BufferedImage> images;

   MockupRenderer(MockFont font, Map<String, BufferedImage> images) {
      this.font = font;
      this.images = images;
   }

   BufferedImage render(Scene scene, int mouseX, int mouseY) {
      BufferedImage img = new BufferedImage(scene.width, scene.height, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = img.createGraphics();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
      world(g, scene.width, scene.height);
      El hover = scene.hover(mouseX, mouseY);
      for (El e : scene.els) {
         this.draw(g, e, e.contains(mouseX, mouseY) && (hover == e || e.kind == El.Kind.ROW && hover != null && e.rect.contains(mouseX, mouseY)));
      }

      g.setClip(null);
      if (hover != null && hover.tooltip != null && !hover.tooltip.isBlank()) {
         this.tooltip(g, hover.tooltip, mouseX, mouseY, scene.width, scene.height);
      }

      g.dispose();
      return img;
   }

   static BufferedImage upscale(BufferedImage src, int scale) {
      BufferedImage out = new BufferedImage(src.getWidth() * scale, src.getHeight() * scale, BufferedImage.TYPE_INT_RGB);
      Graphics2D g = out.createGraphics();
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
      g.drawImage(src, 0, 0, out.getWidth(), out.getHeight(), null);
      g.dispose();
      return out;
   }

   // ================================================================ background: a blurred, dimmed landscape

   private static void world(Graphics2D g, int w, int h) {
      BufferedImage land = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
      Graphics2D l = land.createGraphics();
      l.setPaint(new GradientPaint(0, 0, new Color(0x6FA2E0), 0, h * 0.55F, new Color(0xBFD9F2)));
      l.fillRect(0, 0, w, h);
      java.util.Random rnd = new java.util.Random(7);
      // Hills and trees.
      for (int i = 0; i < 9; i++) {
         int cx = rnd.nextInt(w);
         int r = 80 + rnd.nextInt(160);
         l.setColor(new Color(0x4E7F3A + rnd.nextInt(0x101010)));
         l.fillOval(cx - r, (int)(h * 0.52) - r / 3, r * 2, r);
      }

      l.setColor(new Color(0x5D9443));
      l.fillRect(0, (int)(h * 0.58), w, h);
      l.setColor(new Color(0x7A5A3A));
      l.fillRect(0, (int)(h * 0.8), w, h);
      for (int i = 0; i < 14; i++) {
         int x = rnd.nextInt(w);
         int y = (int)(h * 0.45) + rnd.nextInt((int)(h * 0.15));
         l.setColor(new Color(0x6B4A2B));
         l.fillRect(x, y, 6, 30);
         l.setColor(new Color(0x2F6B2A + rnd.nextInt(0x081008)));
         l.fillRect(x - 14, y - 22, 34, 26);
      }

      l.dispose();
      land = blur(land, 6);
      g.drawImage(land, 0, 0, null);
      // The game's dim over the blurred world: 0xC0101010 at the top to 0xD0101010 at the bottom.
      g.setPaint(new GradientPaint(0, 0, new Color(0x10, 0x10, 0x10, 0xC0), 0, h, new Color(0x10, 0x10, 0x10, 0xD0)));
      g.fillRect(0, 0, w, h);
   }

   private static BufferedImage blur(BufferedImage src, int r) {
      int w = src.getWidth();
      int h = src.getHeight();
      int[] a = src.getRGB(0, 0, w, h, null, 0, w);
      int[] b = new int[a.length];
      for (int pass = 0; pass < 2; pass++) {
         for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
               int rs = 0;
               int gs = 0;
               int bs = 0;
               int n = 0;
               for (int k = -r; k <= r; k++) {
                  int xx = pass == 0 ? Math.max(0, Math.min(w - 1, x + k)) : x;
                  int yy = pass == 1 ? Math.max(0, Math.min(h - 1, y + k)) : y;
                  int p = a[yy * w + xx];
                  rs += p >> 16 & 0xFF;
                  gs += p >> 8 & 0xFF;
                  bs += p & 0xFF;
                  n++;
               }

               b[y * w + x] = 0xFF000000 | rs / n << 16 | gs / n << 8 | bs / n;
            }
         }

         int[] t = a;
         a = b;
         b = t;
      }

      BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
      out.setRGB(0, 0, w, h, a, 0, w);
      return out;
   }

   // ================================================================ elements

   private void draw(Graphics2D g, El e, boolean hovered) {
      Rect r = e.rect;
      if (e.clip != null) {
         g.setClip(e.clip.x(), e.clip.y(), e.clip.w(), e.clip.h());
      } else {
         g.setClip(null);
      }

      switch (e.kind) {
         case FILL -> fill(g, r, e.color);
         case GRADIENT -> {
            g.setPaint(new GradientPaint(0, r.y(), new Color(e.color, true), 0, r.bottom(), new Color(e.color2, true)));
            g.fillRect(r.x(), r.y(), r.w(), r.h());
         }
         case OUTLINE -> outline(g, r, e.color);
         case TEXT -> this.text(g, e.text, r.x(), r.y(), e.color, e.shadow, e.bold);
         case BUTTON -> this.button(g, e, hovered);
         case ROW -> {
            if (e.selected) {
               fill(g, r, Theme.ROW_SELECTED);
            } else if (hovered && e.action != null) {
               fill(g, r, Theme.ROW_HOVER);
            }
         }
         case PROGRESS -> {
            fill(g, r, e.color2);
            int w = (int)Math.round(r.w() * e.value);
            if (w > 0) {
               fill(g, new Rect(r.x(), r.y(), w, r.h()), e.color);
               fill(g, new Rect(r.x(), r.y(), w, 1), Theme.alpha(0xFFFFFF, 0x50));
            }
         }
         case ITEM -> this.item(g, e.item, r.x(), r.y(), 16 * e.scale);
         case ICON -> icon(g, e.icon, r.x(), r.y(), e.scale, e.color);
         case IMAGE -> {
            BufferedImage img = this.images.get(e.image);
            if (img == null) {
               int tw = this.font.width(e.text);
               this.text(g, e.text, r.x() + (r.w() - tw) / 2, r.centerY() - 4, Theme.TEXT_FAINT, false, false);
            } else {
               double s = Math.min((double)r.w() / img.getWidth(), (double)r.h() / img.getHeight());
               int w = (int)(img.getWidth() * s);
               int h = (int)(img.getHeight() * s);
               g.drawImage(img, r.x() + (r.w() - w) / 2, r.y() + (r.h() - h) / 2, w, h, null);
            }
         }
         case INPUT -> {
            fill(g, r, 0xFF000000);
            outline(g, r, hovered ? 0xFFFFFFFF : 0xFFA0A0A0);
            this.text(g, e.text, r.x() + 4, r.y() + (r.h() - 8) / 2, 0xFF707070, true, false);
         }
         case SCROLLBAR -> {
            fill(g, r, 0x30FFFFFF);
            int thumbH = Math.max(12, r.h() * e.color2 / 1000);
            int ty = r.y() + (int)Math.round((r.h() - thumbH) * e.value);
            fill(g, new Rect(r.x(), ty, r.w(), thumbH), hovered ? Theme.TEXT_DIM : e.color);
         }
         case KEY -> {
            fill(g, r, 0xFF2A3440);
            outline(g, r, 0xFF5A6B80);
            fill(g, new Rect(r.x() + 1, r.bottom() - 2, r.w() - 2, 1), 0xFF1A222B);
            int tw = this.font.width(e.text);
            this.text(g, e.text, r.x() + (r.w() - tw) / 2 + (r.w() - tw) % 2, r.y() + 2, Theme.TEXT, false, false);
         }
      }
   }

   private void button(Graphics2D g, El e, boolean hovered) {
      Paint.Colors c = Paint.of(e.style, hovered, e.enabled, e.selected);
      Rect r = e.rect;
      fill(g, r, c.background());
      if ((c.border() >>> 24) != 0) {
         outline(g, r, c.border());
      }

      int tw = e.text.isEmpty() ? 0 : this.font.width(e.text);
      int iw = e.icon == null ? 0 : Icon.SIZE + (tw > 0 ? 4 : 0);
      int x = r.x() + (r.w() - tw - iw) / 2;
      if (e.icon != null) {
         icon(g, e.icon, x, r.y() + (r.h() - Icon.SIZE) / 2, 1, c.text());
         x += iw;
      }

      if (tw > 0) {
         this.text(g, e.text, x, r.y() + (r.h() - 8) / 2, c.text(), e.style == Paint.Style.PRIMARY && e.enabled, false);
      }
   }

   static void fill(Graphics2D g, Rect r, int argb) {
      if ((argb >>> 24) == 0 || r.w() <= 0 || r.h() <= 0) {
         return;
      }

      g.setComposite(AlphaComposite.SrcOver);
      g.setColor(new Color(argb, true));
      g.fillRect(r.x(), r.y(), r.w(), r.h());
   }

   static void outline(Graphics2D g, Rect r, int argb) {
      fill(g, new Rect(r.x(), r.y(), r.w(), 1), argb);
      fill(g, new Rect(r.x(), r.bottom() - 1, r.w(), 1), argb);
      fill(g, new Rect(r.x(), r.y() + 1, 1, r.h() - 2), argb);
      fill(g, new Rect(r.right() - 1, r.y() + 1, 1, r.h() - 2), argb);
   }

   static void icon(Graphics2D g, Icon icon, int x, int y, int scale, int argb) {
      for (int py = 0; py < Icon.SIZE; py++) {
         for (int[] run : icon.runs(py)) {
            fill(g, new Rect(x + run[0] * scale, y + py * scale, run[1] * scale, scale), argb);
         }
      }
   }

   void text(Graphics2D g, String s, int x, int y, int argb, boolean shadow, boolean bold) {
      if (shadow) {
         int sh = argb & 0xFF000000 | (argb >> 16 & 0xFF) / 4 << 16 | (argb >> 8 & 0xFF) / 4 << 8 | (argb & 0xFF) / 4;
         this.glyphs(g, s, x + 1, y + 1, sh, bold);
      }

      this.glyphs(g, s, x, y, argb, bold);
   }

   private void glyphs(Graphics2D g, String s, int x, int y, int argb, boolean bold) {
      int cx = x;
      for (int i = 0; i < s.length(); ) {
         int cp = s.codePointAt(i);
         i += Character.charCount(cp);
         MockFont.Glyph gl = this.font.glyph(cp);
         if (gl != null) {
            this.glyph(g, gl, cx, y, argb);
            if (bold) {
               this.glyph(g, gl, cx + 1, y, argb);
            }
         } else if (cp != ' ' && !this.font.real) {
            fill(g, new Rect(cx, y + 1, 5, 6), argb);
         }

         cx += this.font.advance(cp) + (bold ? 1 : 0);
      }
   }

   private void glyph(Graphics2D g, MockFont.Glyph gl, int x, int y, int argb) {
      int top = y + (7 - gl.ascent());
      float s = gl.scale();
      for (int py = 0; py < gl.cellH(); py++) {
         for (int px = 0; px < gl.cellW(); px++) {
            int a = gl.sheet().getRGB(gl.sx() + px, gl.sy() + py) >>> 24;
            if (a > 0) {
               int alpha = (argb >>> 24) * a / 255;
               int dx = x + (int)(px * s);
               int dy = top + (int)(py * s);
               int dw = Math.max(1, (int)((px + 1) * s) - (int)(px * s));
               int dh = Math.max(1, (int)((py + 1) * s) - (int)(py * s));
               fill(g, new Rect(dx, dy, dw, dh), alpha << 24 | argb & 0xFFFFFF);
            }
         }
      }
   }

   // ================================================================ items

   private void item(Graphics2D g, String id, int x, int y, int size) {
      BufferedImage tex = this.items.computeIfAbsent(id == null ? "" : id, MockupRenderer::loadItem);
      if (tex == null) {
         // Chests and other block-entity items have no flat picture: a small brown box.
         int s = size / 16;
         fill(g, new Rect(x + s, y + 3 * s, 14 * s, 11 * s), 0xFF8A5A2B);
         outline(g, new Rect(x + s, y + 3 * s, 14 * s, 11 * s), 0xFF3A2410);
         fill(g, new Rect(x + s, y + 7 * s, 14 * s, s), 0xFF3A2410);
         fill(g, new Rect(x + 7 * s, y + 6 * s, 2 * s, 3 * s), 0xFFC8C8C8);
         return;
      }

      g.drawImage(tex, x, y, size, size, null);
   }

   private static BufferedImage loadItem(String id) {
      String name = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
      for (String path : List.of("item/" + name, "item/" + name + "_00", "block/" + name, "block/" + name + "_front", "block/" + name + "_side",
         "block/" + name + "_top")) {
         byte[] png = MockAssets.read("assets/minecraft/textures/" + path + ".png");
         if (png != null) {
            try {
               BufferedImage img = ImageIO.read(new ByteArrayInputStream(png));
               int s = Math.min(img.getWidth(), img.getHeight());
               return img.getSubimage(0, 0, s, s);
            } catch (IOException ignored) {
            }
         }
      }

      return null;
   }

   // ================================================================ tooltip (like the game's: dark, purple frame)

   private void tooltip(Graphics2D g, String text, int mx, int my, int sw, int sh) {
      List<String> lines = Text.wrap(this.font, text, 170);
      int w = 0;
      for (String l : lines) {
         w = Math.max(w, this.font.width(l));
      }

      int h = lines.size() * 10 - 2;
      int x = mx + 12;
      int y = my - 12;
      if (x + w + 4 > sw) {
         x = Math.max(4, mx - 16 - w);
      }

      if (y + h + 4 > sh) {
         y = sh - h - 4;
      }

      y = Math.max(4, y);
      fill(g, new Rect(x - 3, y - 4, w + 6, h + 8), 0xF0100010);
      fill(g, new Rect(x - 4, y - 3, w + 8, h + 6), 0xF0100010);
      g.setPaint(new GradientPaint(0, y - 3, new Color(0x505000FF, true), 0, y + h + 3, new Color(0x5028007F, true)));
      g.fillRect(x - 3, y - 3, w + 6, 1);
      g.fillRect(x - 3, y + h + 2, w + 6, 1);
      g.fillRect(x - 3, y - 2, 1, h + 4);
      g.fillRect(x + w + 2, y - 2, 1, h + 4);
      int ty = y;
      for (String l : lines) {
         this.text(g, l, x, ty, 0xFFFFFFFF, true, false);
         ty += 10;
      }
   }
}

package adris.altoclef.design.gen;

import adris.altoclef.design.BlockGrid;
import adris.altoclef.design.BlockStateString;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;

/**
 * Draws a design as a front elevation (as seen by the player who placed it: the low-z side, looking south) above a top
 * view (north up), painted with the average colour of each block's texture from the game's client jar, shaded by depth
 * or height with simple sun shadows.
 */
public final class PreviewRenderer {
   private final Map<String, Integer> textures = new HashMap<>();
   private final Map<String, Integer> colours = new HashMap<>();

   public PreviewRenderer(Path clientJar) throws IOException {
      try (ZipFile zip = new ZipFile(clientJar.toFile())) {
         var entries = zip.entries();
         while (entries.hasMoreElements()) {
            ZipEntry e = entries.nextElement();
            String n = e.getName();
            if (n.startsWith("assets/minecraft/textures/block/") && n.endsWith(".png")) {
               try (InputStream in = zip.getInputStream(e)) {
                  BufferedImage img = ImageIO.read(in);
                  if (img != null) {
                     int avg = Textures.average(pixels(img));
                     if (avg >= 0) {
                        this.textures.put(n.substring("assets/minecraft/textures/block/".length(), n.length() - 4), avg);
                     }
                  }
               }
            }
         }
      }
   }

   /**
    * ARGB pixels as stored. (getRGB treats greyscale PNGs as linear grey and brightens them, so grey textures such as
    * stone are read from the raster directly.)
    */
   public static int[] pixels(BufferedImage img) {
      int w = img.getWidth();
      int h = img.getHeight();
      if (img.getColorModel().getColorSpace().getType() == java.awt.color.ColorSpace.TYPE_GRAY
         && !(img.getColorModel() instanceof java.awt.image.IndexColorModel)) {
         var raster = img.getRaster();
         int bands = raster.getNumBands();
         int bits = img.getColorModel().getComponentSize(0);
         int[] out = new int[w * h];
         for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
               int v = raster.getSample(x, y, 0);
               int a = bands > 1 ? raster.getSample(x, y, 1) : (1 << bits) - 1;
               if (bits == 16) {
                  v >>= 8;
                  a >>= 8;
               }

               out[y * w + x] = a << 24 | v << 16 | v << 8 | v;
            }
         }

         return out;
      }

      return img.getRGB(0, 0, w, h, null, 0, w);
   }

   /** Texture average by texture name (for statue palettes). */
   public Map<String, Integer> textureAverages() {
      return this.textures;
   }

   /** Block colours for the statue generator: texture averages, -1 for blocks without a texture. */
   public ColorSource colorSource() {
      return id -> {
         for (String t : Textures.candidates(id)) {
            Integer c = this.textures.get(t);
            if (c != null) {
               return Textures.tinted(id) ? Textures.tint(c, Textures.FOLIAGE) : c;
            }
         }

         return -1;
      };
   }

   public int colour(String state) {
      String id = BlockStateString.parse(state).block();
      return this.colours.computeIfAbsent(id, k -> {
         for (String t : Textures.candidates(k)) {
            Integer c = this.textures.get(t);
            if (c != null) {
               return Textures.tinted(k) ? Textures.tint(c, Textures.FOLIAGE) : c;
            }
         }

         System.err.println("No texture for " + k);
         return 0xFF00FF;
      });
   }

   private record Cell(BlockStateString state, List<int[]> boxes, int colour) {
   }

   private Cell[] cells(BlockGrid g) {
      int w = g.width();
      int h = g.height();
      int l = g.length();
      Cell[] out = new Cell[w * h * l];
      for (int y = 0; y < h; y++) {
         for (int z = 0; z < l; z++) {
            for (int x = 0; x < w; x++) {
               BlockStateString s = g.state(x, y, z);
               if (s.isAir() || s.isVoid()) {
                  continue;
               }

               boolean n = false;
               boolean e = false;
               boolean so = false;
               boolean we = false;
               if (Shapes.connects(s)) {
                  n = joins(g, x, y, z - 1);
                  so = joins(g, x, y, z + 1);
                  e = joins(g, x + 1, y, z);
                  we = joins(g, x - 1, y, z);
               }

               out[(y * l + z) * w + x] = new Cell(s, Shapes.boxes(s, n, e, so, we), this.colour(s.toString()));
            }
         }
      }

      return out;
   }

   private static boolean joins(BlockGrid g, int x, int y, int z) {
      BlockStateString s = g.state(x, y, z);
      return !s.isAir() && !s.isVoid() && (Shapes.connects(s) || Shapes.isFullOpaque(s));
   }

   private static Cell at(Cell[] cells, BlockGrid g, int x, int y, int z) {
      if (!g.inside(x, y, z)) {
         return null;
      }

      return cells[(y * g.length() + z) * g.width() + x];
   }

   /** Is the point (in blocks) inside some box? */
   private static boolean solidAt(Cell[] cells, BlockGrid g, double px, double py, double pz) {
      int x = (int)Math.floor(px);
      int y = (int)Math.floor(py);
      int z = (int)Math.floor(pz);
      Cell c = at(cells, g, x, y, z);
      if (c == null || Shapes.isSeeThrough(c.state)) {
         return false;
      }

      double fx = (px - x) * 16;
      double fy = (py - y) * 16;
      double fz = (pz - z) * 16;
      for (int[] b : c.boxes) {
         if (fx >= b[0] && fx < b[3] && fy >= b[1] && fy < b[4] && fz >= b[2] && fz < b[5]) {
            return true;
         }
      }

      return false;
   }

   private static int shade(int rgb, double f) {
      int r = (int)Math.max(0, Math.min(255, ((rgb >> 16) & 255) * f));
      int g = (int)Math.max(0, Math.min(255, ((rgb >> 8) & 255) * f));
      int b = (int)Math.max(0, Math.min(255, (rgb & 255) * f));
      return r << 16 | g << 8 | b;
   }

   /** Front elevation: looking south at the low-z face, so +x is on the left. */
   public BufferedImage front(BlockGrid g, int px, int background) {
      Cell[] cells = this.cells(g);
      int w = g.width();
      int h = g.height();
      int l = g.length();
      BufferedImage img = new BufferedImage(w * px, h * px, BufferedImage.TYPE_INT_RGB);
      for (int iy = 0; iy < h * px; iy++) {
         for (int ix = 0; ix < w * px; ix++) {
            double wx = w - (ix + 0.5) / px;
            double wy = h - (iy + 0.5) / px;
            int x = (int)Math.floor(wx);
            int y = (int)Math.floor(wy);
            double fx = (wx - x) * 16;
            double fy = (wy - y) * 16;
            int colour = background;
            for (int z = 0; z < l; z++) {
               Cell c = at(cells, g, x, y, z);
               if (c == null) {
                  continue;
               }

               double best = Double.MAX_VALUE;
               for (int[] b : c.boxes) {
                  if (fx >= b[0] && fx < b[3] && fy >= b[1] && fy < b[4]) {
                     best = Math.min(best, z + b[2] / 16.0);
                  }
               }

               if (best == Double.MAX_VALUE) {
                  continue;
               }

               double depth = best;
               double f = 1.0 - Math.min(0.5, depth * 0.1);
               // Sun from above and in front: shadowed if something sits above and in front of this point.
               for (double t = 0.1; t < 4.0; t += 0.12) {
                  if (solidAt(cells, g, wx, wy + t, depth - t - 0.01)) {
                     f *= 0.58;
                     break;
                  }
               }

               double ex = Math.min(fx, 16 - fx);
               double ey = Math.min(fy, 16 - fy);
               if (px >= 6 && (ex < 16.0 / px || ey < 16.0 / px)) {
                  f *= 0.86;
               }

               colour = shade(c.colour, f);
               break;
            }

            img.setRGB(ix, iy, colour);
         }
      }

      return img;
   }

   /**
    * Top view, lined up under the front view: the front (low-z) side at the bottom and +x on the left, as if you stood
    * where the front view is drawn from and looked down. Higher is lighter.
    */
   public BufferedImage top(BlockGrid g, int px, int background) {
      Cell[] cells = this.cells(g);
      int w = g.width();
      int h = g.height();
      int l = g.length();
      BufferedImage img = new BufferedImage(w * px, l * px, BufferedImage.TYPE_INT_RGB);
      for (int iz = 0; iz < l * px; iz++) {
         for (int ix = 0; ix < w * px; ix++) {
            double wx = w - (ix + 0.5) / px;
            double wz = l - (iz + 0.5) / px;
            int x = (int)Math.floor(wx);
            int z = (int)Math.floor(wz);
            double fx = (wx - x) * 16;
            double fz = (wz - z) * 16;
            int colour = background;
            for (int y = h - 1; y >= 0; y--) {
               Cell c = at(cells, g, x, y, z);
               if (c == null) {
                  continue;
               }

               double best = -1;
               for (int[] b : c.boxes) {
                  if (fx >= b[0] && fx < b[3] && fz >= b[2] && fz < b[5]) {
                     best = Math.max(best, y + b[4] / 16.0);
                  }
               }

               if (best < 0) {
                  continue;
               }

               double f = 0.5 + 0.5 * best / h;
               // Sun from the back left: shadowed if something taller is close that way.
               for (double t = 0.1; t < 6; t += 0.15) {
                  if (solidAt(cells, g, wx + t * 0.7, best + t * 0.8, wz + t * 0.7)) {
                     f *= 0.7;
                     break;
                  }
               }

               double ex = Math.min(fx, 16 - fx);
               double ez = Math.min(fz, 16 - fz);
               if (px >= 6 && (ex < 16.0 / px || ez < 16.0 / px)) {
                  f *= 0.9;
               }

               colour = shade(c.colour, f);
               break;
            }

            img.setRGB(ix, iz, colour);
         }
      }

      return img;
   }

   /**
    * A 3D view from in front, above and to the right (as you stand facing the design): fronts are drawn flat, depth
    * recedes up and to the right, so the tops of plinths, corbels and parapets and the right-hand ends show.
    */
   public BufferedImage oblique(BlockGrid g, int px, int background) {
      Cell[] cells = this.cells(g);
      int w = g.width();
      int h = g.height();
      int l = g.length();
      double k = 0.5;
      int width = (int)Math.ceil(w * px + l * px * k) + 2;
      int height = (int)Math.ceil(h * px + l * px * k) + 2;
      BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
      Graphics2D gr = img.createGraphics();
      gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
      gr.setColor(new Color(background));
      gr.fillRect(0, 0, width, height);
      double depthY = l * px * k;
      // Screen position of a point: +x goes left (we face south), z recedes up and to the right.
      java.util.function.BiFunction<double[], Void, double[]> project = (pt, v) -> new double[]{
         (w - pt[0]) * px + pt[2] * px * k, depthY + (h - pt[1]) * px - pt[2] * px * k
      };
      boolean edges = px >= 6;
      // Far to near: back to front, bottom to top, left (high x) to right.
      for (int z = l - 1; z >= 0; z--) {
         for (int y = 0; y < h; y++) {
            for (int x = w - 1; x >= 0; x--) {
               Cell c = at(cells, g, x, y, z);
               if (c == null) {
                  continue;
               }

               List<int[]> boxes = new java.util.ArrayList<>(c.boxes);
               boxes.sort((a, b) -> a[2] != b[2] ? Integer.compare(b[2], a[2]) : a[1] != b[1] ? Integer.compare(a[1], b[1]) : Integer.compare(b[0], a[0]));
               for (int[] b : boxes) {
                  double x0 = x + b[0] / 16.0;
                  double x1 = x + b[3] / 16.0;
                  double y0 = y + b[1] / 16.0;
                  double y1 = y + b[4] / 16.0;
                  double z0 = z + b[2] / 16.0;
                  double z1 = z + b[5] / 16.0;
                  // Right side (the low-x face), top, then front.
                  this.face(gr, project, new double[][]{{x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}, {x0, y1, z0}}, shade(c.colour, 0.66), edges);
                  this.face(gr, project, new double[][]{{x1, y1, z0}, {x0, y1, z0}, {x0, y1, z1}, {x1, y1, z1}}, shade(c.colour, 1.08), edges);
                  this.face(gr, project, new double[][]{{x1, y0, z0}, {x0, y0, z0}, {x0, y1, z0}, {x1, y1, z0}}, shade(c.colour, 0.86), edges);
               }
            }
         }
      }

      gr.dispose();
      return img;
   }

   private void face(Graphics2D gr, java.util.function.BiFunction<double[], Void, double[]> project, double[][] pts, int rgb, boolean edges) {
      int[] xs = new int[4];
      int[] ys = new int[4];
      for (int i = 0; i < 4; i++) {
         double[] p = project.apply(pts[i], null);
         xs[i] = (int)Math.round(p[0]);
         ys[i] = (int)Math.round(p[1]);
      }

      gr.setColor(new Color(rgb));
      gr.fillPolygon(xs, ys, 4);
      if (edges) {
         gr.setColor(new Color(shade(rgb, 0.8)));
         gr.drawPolygon(xs, ys, 4);
      }
   }

   /** A 3D view, then the front elevation and the view from above, with a title. */
   public BufferedImage sheet(BlockGrid g, String title, String subtitle) {
      int w = g.width();
      int h = g.height();
      int l = g.length();
      int bg = 0x20262E;
      // A 3D view first (the best idea of how it looks), then the front and the view from above.
      int px3 = Math.max(3, Math.min(12, (int)(720 / Math.max(w + l * 0.5, h + l * 0.5))));
      BufferedImage view = this.oblique(g, px3, bg);
      int px = Math.max(2, Math.min(10, 370 / Math.max(w, Math.max(h, l))));
      BufferedImage front = this.front(g, px, bg);
      BufferedImage top = this.top(g, px, bg);
      Font titleFont = new Font(Font.SANS_SERIF, Font.BOLD, 15);
      Font textFont = new Font(Font.SANS_SERIF, Font.PLAIN, 12);
      String viewLabel = "From the front right, above";
      String frontLabel = "Front (as you see it when placing)";
      String topLabel = "From above (front at the bottom)";
      BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
      Graphics2D pg = probe.createGraphics();
      int titleW = pg.getFontMetrics(titleFont).stringWidth(title);
      int subW = pg.getFontMetrics(textFont).stringWidth(subtitle);
      int frontW = Math.max(front.getWidth(), pg.getFontMetrics(textFont).stringWidth(frontLabel));
      int topW = Math.max(top.getWidth(), pg.getFontMetrics(textFont).stringWidth(topLabel));
      pg.dispose();
      int pad = 14;
      int titleH = 44;
      int label = 18;
      boolean sideBySide = frontW + topW + pad * 3 <= Math.max(780, view.getWidth() + pad * 2);
      int width = Math.max(Math.max(view.getWidth(), Math.max(titleW, subW)) + pad * 2, sideBySide ? frontW + topW + pad * 3 : Math.max(frontW, topW) + pad * 2);
      int lower = sideBySide ? label + Math.max(front.getHeight(), top.getHeight()) + pad : label + front.getHeight() + pad + label + top.getHeight() + pad;
      int height = titleH + label + view.getHeight() + pad + lower;
      BufferedImage out = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
      Graphics2D gr = out.createGraphics();
      gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      gr.setColor(new Color(bg));
      gr.fillRect(0, 0, width, height);
      gr.setColor(new Color(0xE8E8E8));
      gr.setFont(titleFont);
      gr.drawString(title, pad, 20);
      gr.setFont(textFont);
      gr.setColor(new Color(0xA8B0B8));
      gr.drawString(subtitle, pad, 37);
      int y = titleH;
      gr.drawString(viewLabel, pad, y + 12);
      y += label;
      gr.drawImage(view, (width - view.getWidth()) / 2, y, null);
      y += view.getHeight() + pad;
      if (sideBySide) {
         int gap = (width - frontW - topW) / 3;
         int x2 = gap * 2 + frontW;
         gr.drawString(frontLabel, gap, y + 12);
         gr.drawString(topLabel, x2, y + 12);
         y += label;
         gr.drawImage(front, gap + (frontW - front.getWidth()) / 2, y, null);
         gr.drawImage(top, x2 + (topW - top.getWidth()) / 2, y, null);
      } else {
         gr.drawString(frontLabel, pad, y + 12);
         y += label;
         gr.drawImage(front, (width - front.getWidth()) / 2, y, null);
         y += front.getHeight() + pad;
         gr.drawString(topLabel, pad, y + 12);
         y += label;
         gr.drawImage(top, (width - top.getWidth()) / 2, y, null);
      }

      gr.dispose();
      return out;
   }
}

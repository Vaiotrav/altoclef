package adris.altoclef.ui.autopilot.layout;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/**
 * Renders the screen to PNG files in build/autopilot-mockups, with the same layout code as the game, at GUI scales 2, 3
 * and 4 of a 2560 x 1440 screen. The pictures in docs/autopilot/ are copies of these.
 */
class MockupsTest {
   static final File OUT = new File("build/autopilot-mockups");

   @Test
   void renderMockups() throws IOException {
      System.setProperty("java.awt.headless", "true");
      OUT.mkdirs();
      Map<String, BufferedImage> images = new HashMap<>();
      images.put(SampleModels.ISO, isoPreview(320, 200, false));
      images.put(SampleModels.FRONT, isoPreview(320, 200, true));
      MockupRenderer r = new MockupRenderer(LayoutTest.FONT, images);
      int written = 0;
      for (int[] screen : LayoutTest.SCREENS) {
         int k = screen[2];
         for (ViewState.Tab t : ViewState.Tab.values()) {
            UiModel m = SampleModels.running();
            ViewState v = LayoutTest.tab(t);
            Scene s = LayoutTest.scene(m, v, screen);
            int[] mouse = mouseFor(s, t);
            written += write(r, s, mouse, t.name().toLowerCase() + "-gui" + k, k);
         }

         UiModel paused = SampleModels.paused();
         written += write(r, LayoutTest.scene(paused, LayoutTest.tab(ViewState.Tab.HOME), screen), new int[]{-1, -1}, "home-paused-gui" + k, k);
         UiModel fresh = SampleModels.fresh();
         written += write(r, LayoutTest.scene(fresh, LayoutTest.tab(ViewState.Tab.HOME), screen), new int[]{-1, -1}, "home-new-gui" + k, k);
         UiModel ready = SampleModels.running();
         SampleModels.getItReady(ready);
         Scene getIt = LayoutTest.scene(ready, LayoutTest.tab(ViewState.Tab.CATALOG), screen);
         // No hover here, so the picture shows every Get it button.
         written += write(r, getIt, new int[]{-1, -1}, "catalog-getit-gui" + k, k);
         ViewState sources = LayoutTest.tab(ViewState.Tab.CATALOG);
         sources.showSources = true;
         written += write(r, LayoutTest.scene(SampleModels.running(), sources, screen), new int[]{-1, -1}, "catalog-sources-gui" + k, k);
         for (int p = 0; p < ViewState.TUTORIAL_PAGES; p++) {
            ViewState v = LayoutTest.tab(ViewState.Tab.HOME);
            v.tutorialPage = p;
            written += write(r, LayoutTest.scene(SampleModels.fresh(), v, screen), new int[]{-1, -1}, "tour-" + (p + 1) + "-gui" + k, k);
         }
      }

      assertTrue(written > 0);
   }

   private static int[] mouseFor(Scene s, ViewState.Tab t) {
      El e = switch (t) {
         case HOME -> s.byAction("ap:pause");
         case PLAN -> s.byAction("step:skip:progress.iron_tools");
         case CATALOG -> s.byAction("getit:start");
         case FARMS -> s.byAction("farm:collect:iron-farm");
         case HISTORY -> null;
      };
      return center(e);
   }

   private static int[] center(El e) {
      return e == null ? new int[]{-1, -1} : new int[]{e.rect.x() + e.rect.w() / 2, e.rect.y() + e.rect.h() / 2};
   }

   private static int write(MockupRenderer r, Scene s, int[] mouse, String name, int scale) throws IOException {
      BufferedImage img = r.render(s, mouse[0], mouse[1]);
      ImageIO.write(img, "png", new File(OUT, name + ".png"));
      ImageIO.write(MockupRenderer.upscale(img, scale), "png", new File(OUT, name + "@2560x1440.png"));
      return 1;
   }

   /** A made-up picture of a small stone farm, drawn as blocks seen from the corner (or from the front). */
   static BufferedImage isoPreview(int w, int h, boolean front) {
      BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = img.createGraphics();
      g.setPaint(new GradientPaint(0, 0, new Color(0x9CC8F0), 0, h, new Color(0xE6F0F8)));
      g.fillRect(0, 0, w, h);
      int[][] layers = {
         {7, 7, 0x8A8A8A}, {7, 7, 0x8A8A8A}, {5, 5, 0xB8D8E8}, {5, 5, 0xB8D8E8}, {3, 3, 0x6E6E6E}, {1, 1, 0xD06020}
      };
      int s = 11;
      int cx = w / 2;
      int base = h - 40;
      for (int ly = 0; ly < layers.length; ly++) {
         int n = layers[ly][0];
         int color = layers[ly][2];
         int off = (7 - n) / 2;
         for (int x = n - 1; x >= 0; x--) {
            for (int z = n - 1; z >= 0; z--) {
               int bx = x + off;
               int bz = z + off;
               if (front) {
                  int px = cx + (bx - 3) * s * 2 - s;
                  int py = base - ly * s * 2 - (bz == 0 ? 0 : 0);
                  if (bz == 0) {
                     g.setColor(new Color(color));
                     g.fillRect(px, py - 2 * s, 2 * s, 2 * s);
                     g.setColor(new Color(color).darker());
                     g.drawRect(px, py - 2 * s, 2 * s - 1, 2 * s - 1);
                  }

                  continue;
               }

               int px = cx + (bx - bz) * s;
               int py = base - ly * s * 2 + (bx + bz) * s / 2 - 7 * s / 2;
               cube(g, px, py, s, color);
            }
         }
      }

      g.dispose();
      return img;
   }

   private static void cube(Graphics2D g, int x, int y, int s, int color) {
      Color top = new Color(color).brighter();
      Color left = new Color(color);
      Color right = new Color(color).darker();
      g.setColor(top);
      g.fillPolygon(new Polygon(new int[]{x, x + s, x, x - s}, new int[]{y - s, y - s / 2, y, y - s / 2}, 4));
      g.setColor(left);
      g.fillPolygon(new Polygon(new int[]{x - s, x, x, x - s}, new int[]{y - s / 2, y, y + 2 * s - s / 2, y + s}, 4));
      g.setColor(right);
      g.fillPolygon(new Polygon(new int[]{x, x + s, x + s, x}, new int[]{y, y - s / 2, y + s, y + 2 * s - s / 2}, 4));
   }
}

package adris.altoclef.design.gen;

/**
 * Two original skins painted in code, so the statue tests and preview pictures need no downloaded skin: "builder"
 * (wide arms, hard hat, work vest) and "ranger" (slim arms, green hood and tunic).
 */
public final class TestSkins {
   private interface Paint {
      int at(Skin.Face face, int i, int j, int w, int h);
   }

   private TestSkins() {
   }

   public static Skin builder() {
      return Skin.of(builderPixels(), 64, 64, null);
   }

   public static Skin ranger() {
      return Skin.of(rangerPixels(), 64, 64, null);
   }

   public static Skin named(String name) {
      return name.equals("ranger") ? ranger() : builder();
   }

   // ---------------------------------------------------------------- painting

   private static void paint(int[] px, int u, int v, int w, int h, int d, Paint p) {
      for (Skin.Face face : Skin.Face.values()) {
         int fx;
         int fy;
         int fw;
         int fh;
         switch (face) {
            case TOP -> {
               fx = u + d;
               fy = v;
               fw = w;
               fh = d;
            }
            case BOTTOM -> {
               fx = u + d + w;
               fy = v;
               fw = w;
               fh = d;
            }
            case RIGHT -> {
               fx = u;
               fy = v + d;
               fw = d;
               fh = h;
            }
            case FRONT -> {
               fx = u + d;
               fy = v + d;
               fw = w;
               fh = h;
            }
            case LEFT -> {
               fx = u + d + w;
               fy = v + d;
               fw = d;
               fh = h;
            }
            default -> {
               fx = u + d + w + d;
               fy = v + d;
               fw = w;
               fh = h;
            }
         }

         for (int j = 0; j < fh; j++) {
            for (int i = 0; i < fw; i++) {
               int c = p.at(face, i, j, fw, fh);
               if (c != 0) {
                  px[(fy + j) * 64 + fx + i] = c;
               }
            }
         }
      }
   }

   private static int rgb(int c) {
      return 0xFF000000 | c;
   }

   /** Slight light-to-dark shading down a face, so big areas aren't flat. */
   private static int shade(int c, int j, int h) {
      double f = 1.06 - 0.12 * j / Math.max(1, h - 1);
      int r = Math.min(255, (int)(((c >> 16) & 255) * f));
      int g = Math.min(255, (int)(((c >> 8) & 255) * f));
      int b = Math.min(255, (int)((c & 255) * f));
      return 0xFF000000 | r << 16 | g << 8 | b;
   }

   static int[] builderPixels() {
      int[] px = new int[64 * 64];
      int skin = 0xC8956C;
      int hair = 0x4A2E1C;
      int shirt = 0x4F7FB5;
      int vest = 0xF07A1A;
      int stripe = 0xDADADA;
      int jeans = 0x34466A;
      int boots = 0x4A3222;
      int belt = 0x6B4A2B;
      int hat = 0xF2B705;
      // Head: face on the front, hair around the back and top.
      paint(px, 0, 0, 8, 8, 8, (f, i, j, w, h) -> {
         if (f == Skin.Face.TOP || f == Skin.Face.BACK) {
            return rgb(hair);
         }

         if (f == Skin.Face.BOTTOM) {
            return rgb(skin);
         }

         if (f == Skin.Face.FRONT) {
            if (j == 0 || j == 1 && (i == 0 || i == 7)) {
               return rgb(hair);
            }

            if (j == 3 && (i == 1 || i == 2 || i == 5 || i == 6)) {
               return rgb(0x3A2416);
            }

            if (j == 4 && (i == 1 || i == 6)) {
               return rgb(0xF4F4F4);
            }

            if (j == 4 && (i == 2 || i == 5)) {
               return rgb(0x23408E);
            }

            if (j == 5 && (i == 3 || i == 4)) {
               return rgb(0xB07D58);
            }

            if (j == 6 && i >= 2 && i <= 5) {
               return rgb(0x8A4F3B);
            }

            return shade(skin, j, h);
         }

         // Sides: hair above the ear, skin below, sideburn toward the back.
         return j < 3 || j < 6 && (f == Skin.Face.RIGHT ? i < 2 : i > 5) ? rgb(hair) : shade(skin, j, h);
      });
      // Hard hat (outer layer): crown and a brim at the front.
      paint(px, 32, 0, 8, 8, 8, (f, i, j, w, h) -> {
         if (f == Skin.Face.TOP) {
            return i == 3 || i == 4 ? rgb(0xFFD23F) : rgb(hat);
         }

         if (f == Skin.Face.BOTTOM) {
            return 0;
         }

         return j <= (f == Skin.Face.BACK ? 2 : 1) ? shade(hat, j, 4) : 0;
      });
      // Body: blue shirt, belt with buckle at the bottom.
      paint(px, 16, 16, 8, 12, 4, (f, i, j, w, h) -> {
         if (j == 10 && (f == Skin.Face.FRONT || f == Skin.Face.BACK || f == Skin.Face.LEFT || f == Skin.Face.RIGHT)) {
            return f == Skin.Face.FRONT && (i == 3 || i == 4) ? rgb(0xC9B037) : rgb(belt);
         }

         if (f == Skin.Face.FRONT && j == 0 && i >= 3 && i <= 4) {
            return rgb(skin);
         }

         return shade(shirt, j, h);
      });
      // Vest (outer layer) with a reflective stripe.
      paint(px, 16, 32, 8, 12, 4, (f, i, j, w, h) -> {
         if (f == Skin.Face.TOP || f == Skin.Face.BOTTOM || j > 9) {
            return 0;
         }

         if (f == Skin.Face.FRONT && i >= 3 && i <= 4) {
            return 0;
         }

         return j == 6 ? rgb(stripe) : shade(vest, j, h);
      });
      // Arms: sleeves, bare forearms, gloves.
      Paint arm = (f, i, j, w, h) -> {
         if (f == Skin.Face.TOP) {
            return rgb(shirt);
         }

         if (f == Skin.Face.BOTTOM || j >= 10) {
            return rgb(0x7B5533);
         }

         return j < 5 ? shade(shirt, j, h) : shade(skin, j, h);
      };
      paint(px, 40, 16, 4, 12, 4, arm);
      paint(px, 32, 48, 4, 12, 4, arm);
      // Legs: jeans and boots.
      Paint leg = (f, i, j, w, h) -> f == Skin.Face.BOTTOM || j >= 9 ? rgb(j == 9 ? 0x5C4030 : boots) : shade(jeans, j, h);
      paint(px, 0, 16, 4, 12, 4, leg);
      paint(px, 16, 48, 4, 12, 4, leg);
      return px;
   }

   static int[] rangerPixels() {
      int[] px = new int[64 * 64];
      int skin = 0xE0B08A;
      int hair = 0x8C3B1E;
      int tunic = 0x3F7D45;
      int hood = 0x2F5D34;
      int leather = 0x7A5230;
      int trousers = 0x6E5338;
      int boots = 0x3B2A1E;
      paint(px, 0, 0, 8, 8, 8, (f, i, j, w, h) -> {
         if (f == Skin.Face.TOP || f == Skin.Face.BACK) {
            return rgb(hair);
         }

         if (f == Skin.Face.FRONT) {
            if (j <= 1 || j == 2 && (i <= 1 || i >= 6)) {
               return rgb(hair);
            }

            if (j == 4 && (i == 1 || i == 6)) {
               return rgb(0xF4F4F4);
            }

            if (j == 4 && (i == 2 || i == 5)) {
               return rgb(0x2F7A3A);
            }

            if (j == 6 && i >= 3 && i <= 4) {
               return rgb(0xB8665A);
            }

            return shade(skin, j, h);
         }

         return f == Skin.Face.BOTTOM ? rgb(skin) : j < 5 ? rgb(hair) : shade(skin, j, h);
      });
      // Hood (outer layer).
      paint(px, 32, 0, 8, 8, 8, (f, i, j, w, h) -> {
         if (f == Skin.Face.BOTTOM) {
            return 0;
         }

         if (f == Skin.Face.FRONT) {
            return j == 0 || (i == 0 || i == 7) && j <= 5 ? shade(hood, j, h) : 0;
         }

         return shade(hood, j, h);
      });
      paint(px, 16, 16, 8, 12, 4, (f, i, j, w, h) -> {
         if (j == 7) {
            return f == Skin.Face.FRONT && i == 4 ? rgb(0xB89A4A) : rgb(leather);
         }

         if (f == Skin.Face.FRONT && i == j - 1 && j < 7) {
            return rgb(leather);
         }

         return shade(tunic, j, h);
      });
      // Cloak (outer layer) down the back and over the shoulders.
      paint(px, 16, 32, 8, 12, 4, (f, i, j, w, h) -> {
         if (f == Skin.Face.BACK) {
            return shade(hood, j, h);
         }

         return f == Skin.Face.TOP || (f == Skin.Face.LEFT || f == Skin.Face.RIGHT) && j < 3 ? rgb(hood) : 0;
      });
      Paint arm = (f, i, j, w, h) -> {
         if (f == Skin.Face.BOTTOM || j == 11) {
            return rgb(skin);
         }

         return j >= 7 ? rgb(leather) : shade(tunic, j, h);
      };
      paint(px, 40, 16, 3, 12, 4, arm);
      paint(px, 32, 48, 3, 12, 4, arm);
      Paint leg = (f, i, j, w, h) -> f == Skin.Face.BOTTOM || j >= 8 ? rgb(boots) : shade(trousers, j, h);
      paint(px, 0, 16, 4, 12, 4, leg);
      paint(px, 16, 48, 4, 12, 4, leg);
      return px;
   }
}

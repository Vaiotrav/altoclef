package adris.altoclef.design.gen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.LongSupplier;

/**
 * What to generate, parsed from the words after {@code @gen} (and edited by the H screen's Generate tab). The same
 * words come back from {@link #words()}, with the seed filled in, so a design can be made again exactly.
 */
public final class GenRequest {
   public enum Kind {
      WALL("wall"),
      HOUSE("house"),
      TOWER("tower"),
      CASTLE("castle"),
      STATUE("statue");

      public final String word;

      Kind(String word) {
         this.word = word;
      }
   }

   /** A request that can't be understood, with a message that says what to type instead. */
   public static final class BadRequest extends Exception {
      public BadRequest(String message) {
         super(message);
      }
   }

   public Kind kind = Kind.WALL;
   /** wall: length, height; house: width, depth, floors; tower: radius, height; castle: size. */
   public int a = 24;
   public int b = 12;
   public int c = 2;
   public String style = "stone";
   public long seed = 1;
   public boolean lanterns = true;
   public String skin = "me";
   public double scale = 1;
   public String palette = "natural";
   public String pose = "stand";
   public boolean dither;
   /** null: from the skin. */
   public Boolean slim;
   /** Things that were changed to fit (said in chat). */
   public final List<String> notes = new ArrayList<>();

   public GenRequest() {
   }

   public GenRequest copy() {
      GenRequest r = new GenRequest();
      r.kind = this.kind;
      r.a = this.a;
      r.b = this.b;
      r.c = this.c;
      r.style = this.style;
      r.seed = this.seed;
      r.lanterns = this.lanterns;
      r.skin = this.skin;
      r.scale = this.scale;
      r.palette = this.palette;
      r.pose = this.pose;
      r.dither = this.dither;
      r.slim = this.slim;
      return r;
   }

   /** The default request for a kind (what the H screen starts with). */
   public static GenRequest defaults(Kind kind, long seed) {
      GenRequest r = new GenRequest();
      r.kind = kind;
      r.seed = seed;
      switch (kind) {
         case WALL -> {
            r.a = 24;
            r.b = 12;
            r.style = "stone";
         }
         case HOUSE -> {
            r.a = 9;
            r.b = 7;
            r.c = 2;
            r.style = "oak";
         }
         case TOWER -> {
            r.a = 5;
            r.b = 20;
            r.style = "stone";
         }
         case CASTLE -> {
            r.a = CastleGen.DEFAULT_SIZE;
            r.style = "stone";
         }
         case STATUE -> {
            r.style = "";
            r.skin = "me";
         }
      }

      return r;
   }

   /** The kind for a word (null if unknown). */
   public static Kind kindOf(String word) {
      return switch (word.toLowerCase(Locale.ROOT)) {
         case "wall", "walls", "rampart", "curtain" -> Kind.WALL;
         case "house", "home", "cottage", "hut" -> Kind.HOUSE;
         case "tower", "turret", "keep" -> Kind.TOWER;
         case "castle", "fort", "fortress" -> Kind.CASTLE;
         case "statue", "skin", "player", "figure" -> Kind.STATUE;
         default -> null;
      };
   }

   /** Style names for a kind (empty for statues, which have palettes). */
   public static String[] styles(Kind kind) {
      return switch (kind) {
         case HOUSE -> HouseGen.STYLES;
         case STATUE -> new String[0];
         default -> Style.NAMES;
      };
   }

   private static String resolveStyle(Kind kind, String word) {
      return switch (kind) {
         case HOUSE -> HouseGen.resolveStyle(word);
         case STATUE -> null;
         default -> Style.resolve(word);
      };
   }

   private static boolean isNumber(String w) {
      return w.matches("-?\\d+(\\.\\d+)?");
   }

   /**
    * Parse the words after {@code @gen}: {@code wall 24 12 overgrown 7}, {@code house 9 7 2 spruce},
    * {@code tower 5 20 sand}, {@code castle large deepslate}, {@code statue me 2 wool wave}. Missing numbers get the
    * defaults and a missing seed a random one from {@code randomSeed}.
    */
   public static GenRequest parse(List<String> words, LongSupplier randomSeed) throws BadRequest {
      if (words.isEmpty()) {
         throw new BadRequest("Say what to make: wall, house, tower, castle or statue.");
      }

      Kind kind = kindOf(words.get(0));
      if (kind == null) {
         throw new BadRequest("I can make a wall, house, tower, castle or statue, not \"" + words.get(0) + "\".");
      }

      GenRequest r = defaults(kind, 0);
      List<Double> numbers = new ArrayList<>();
      Long seed = null;
      boolean skinSet = false;
      boolean sizeWord = false;
      for (int i = 1; i < words.size(); i++) {
         String w = words.get(i).toLowerCase(Locale.ROOT);
         if (kind == Kind.STATUE && !skinSet) {
            // The first word after "statue" is always the skin.
            r.skin = words.get(i);
            skinSet = true;
            continue;
         }

         if ((w.equals("seed") || w.equals("#")) && i + 1 < words.size() && words.get(i + 1).matches("-?\\d+")) {
            seed = Long.parseLong(words.get(++i));
            continue;
         }

         if (w.matches("#\\d+")) {
            seed = Long.parseLong(w.substring(1));
            continue;
         }

         if (w.startsWith("seed=") && w.substring(5).matches("-?\\d+")) {
            seed = Long.parseLong(w.substring(5));
            continue;
         }

         if (w.matches("x?\\d+(\\.\\d+)?x?") && kind == Kind.STATUE) {
            numbers.add(Double.parseDouble(w.replace("x", "")));
            continue;
         }

         if (isNumber(w)) {
            numbers.add(Double.parseDouble(w));
            continue;
         }

         if (kind == Kind.CASTLE && CastleGen.resolveSize(w) != null) {
            r.a = CastleGen.resolveSize(w);
            sizeWord = true;
            continue;
         }

         if (kind == Kind.WALL && (w.equals("nolanterns") || w.equals("no-lanterns") || w.equals("unlit"))) {
            r.lanterns = false;
            continue;
         }

         if (kind == Kind.WALL && (w.equals("lanterns") || w.equals("lit"))) {
            r.lanterns = true;
            continue;
         }

         if (kind == Kind.STATUE) {
            if (StatuePalettes.resolve(w) != null) {
               r.palette = StatuePalettes.resolve(w);
               continue;
            }

            if (StatueGen.resolvePose(w) != null) {
               r.pose = StatueGen.resolvePose(w);
               continue;
            }

            switch (w) {
               case "dither", "dithered", "dithering", "mix" -> {
                  r.dither = true;
                  continue;
               }
               case "flat", "plain", "nodither" -> {
                  r.dither = false;
                  continue;
               }
               case "slim", "thin", "alex" -> {
                  r.slim = true;
                  continue;
               }
               case "wide", "classic", "steve" -> {
                  r.slim = false;
                  continue;
               }
               default -> {
               }
            }

            throw new BadRequest("I don't know \"" + words.get(i) + "\" for a statue. Palettes: natural, terracotta, wool, concrete, all; poses: stand, "
               + "wave; also dither, slim, wide; and a scale like 2.");
         }

         String style = resolveStyle(kind, w);
         if (style != null) {
            r.style = style;
            continue;
         }

         throw new BadRequest("I don't know \"" + words.get(i) + "\" for a " + kind.word + ". Styles: " + String.join(", ", styles(kind)) + ".");
      }

      if (kind == Kind.STATUE && !skinSet) {
         throw new BadRequest("Say whose skin: statue me, statue <player name>, or a file name from the statues folder.");
      }

      // Numbers in order; for a castle a size word takes the first place.
      List<Double> n = numbers;
      if (sizeWord) {
         n.add(0, null);
      }

      switch (kind) {
         case WALL -> {
            r.a = num(n, 0, r.a);
            r.b = num(n, 1, r.b);
            seed = seed != null ? seed : n.size() > 2 && n.get(2) != null ? Long.valueOf(n.get(2).longValue()) : null;
         }
         case HOUSE -> {
            r.a = num(n, 0, r.a);
            r.b = num(n, 1, r.b);
            if (n.size() > 2 && n.get(2) != null) {
               double third = n.get(2);
               if (n.size() == 3 && third > HouseGen.MAX_FLOORS) {
                  // "house 9 7 12345": a seed without a floor count.
                  seed = seed != null ? seed : (long)third;
               } else {
                  r.c = (int)third;
               }
            }

            seed = seed != null ? seed : n.size() > 3 && n.get(3) != null ? Long.valueOf(n.get(3).longValue()) : null;
         }
         case TOWER -> {
            r.a = num(n, 0, r.a);
            r.b = num(n, 1, r.b);
            seed = seed != null ? seed : n.size() > 2 && n.get(2) != null ? Long.valueOf(n.get(2).longValue()) : null;
         }
         case CASTLE -> {
            r.a = n.size() > 0 && n.get(0) != null ? n.get(0).intValue() : r.a;
            seed = seed != null ? seed : n.size() > 1 && n.get(1) != null ? Long.valueOf(n.get(1).longValue()) : null;
         }
         case STATUE -> {
            r.scale = n.isEmpty() ? 1 : n.get(0);
            if (n.size() > 1) {
               throw new BadRequest("A statue takes one number, its scale (0.5 to 3), e.g. statue " + r.skin + " 2.");
            }
         }
      }

      r.seed = seed != null ? seed : randomSeed.getAsLong();
      r.fit();
      return r;
   }

   private static int num(List<Double> n, int i, int fallback) {
      return n.size() > i && n.get(i) != null ? n.get(i).intValue() : fallback;
   }

   /** Bring the numbers into range, noting each change. */
   public void fit() {
      this.notes.clear();
      switch (this.kind) {
         case WALL -> {
            this.a = this.clamp("Length", this.a, WallGen.MIN_LENGTH, WallGen.MAX_LENGTH);
            this.b = this.clamp("Height", this.b, WallGen.MIN_HEIGHT, WallGen.MAX_HEIGHT);
         }
         case HOUSE -> {
            this.a = this.clamp("Width", this.a, HouseGen.MIN_WIDTH, HouseGen.MAX_WIDTH);
            this.b = this.clamp("Depth", this.b, HouseGen.MIN_DEPTH, HouseGen.MAX_DEPTH);
            this.c = this.clamp("Floors", this.c, 1, HouseGen.MAX_FLOORS);
         }
         case TOWER -> {
            this.a = this.clamp("Radius", this.a, TowerGen.MIN_RADIUS, TowerGen.MAX_RADIUS);
            this.b = this.clamp("Height", this.b, TowerGen.MIN_HEIGHT, TowerGen.MAX_HEIGHT);
         }
         case CASTLE -> this.a = this.clamp("Size", this.a, CastleGen.MIN_SIZE, CastleGen.MAX_SIZE);
         case STATUE -> {
            double s = StatueGen.clampScale(this.scale);
            if (s != this.scale) {
               this.notes.add("Scale " + StatueGen.scaleText(this.scale) + " is outside 0.5 to 3; using " + StatueGen.scaleText(s) + ".");
            }

            this.scale = s;
         }
      }
   }

   private int clamp(String what, int v, int min, int max) {
      int c = Math.max(min, Math.min(max, v));
      if (c != v) {
         this.notes.add(what + " " + v + " is outside " + min + " to " + max + "; using " + c + ".");
      }

      return c;
   }

   /** The words that make this design again ({@code wall 24 12 stone 4821}). */
   public String words() {
      return switch (this.kind) {
         case WALL -> "wall " + this.a + " " + this.b + " " + this.style + " " + this.seed + (this.lanterns ? "" : " nolanterns");
         case HOUSE -> "house " + this.a + " " + this.b + " " + this.c + " " + this.style + " " + this.seed;
         case TOWER -> "tower " + this.a + " " + this.b + " " + this.style + " " + this.seed;
         case CASTLE -> "castle " + this.a + " " + this.style + " " + this.seed;
         case STATUE -> "statue " + this.skin + " " + StatueGen.scaleText(this.scale) + " " + this.palette + " " + this.pose + (this.dither ? " dither" : "")
            + (this.slim == null ? "" : this.slim ? " slim" : " wide");
      };
   }

   /** Short description for buttons and chat ("wall 24 x 12, stone"). */
   public String summary() {
      return switch (this.kind) {
         case WALL -> "wall " + this.a + " long, " + this.b + " high, " + this.style;
         case HOUSE -> "house " + this.a + " x " + this.b + ", " + this.c + " floor" + (this.c == 1 ? "" : "s") + ", " + this.style.replace('_', ' ');
         case TOWER -> "tower radius " + this.a + ", " + this.b + " high, " + this.style;
         case CASTLE -> "castle " + this.a + " x " + this.a + ", " + this.style;
         case STATUE -> "statue of " + this.skin + ", scale " + StatueGen.scaleText(this.scale) + ", " + this.palette + ", " + this.pose;
      };
   }

   /** Generate a building (not a statue: that needs a skin and block colours, see {@link #generateStatue}). */
   public GenResult generate() {
      return switch (this.kind) {
         case WALL -> WallGen.generate(this.a, this.b, this.style, this.seed, this.lanterns);
         case HOUSE -> HouseGen.generate(this.a, this.b, this.c, this.style, this.seed);
         case TOWER -> TowerGen.generate(this.a, this.b, this.style, this.seed);
         case CASTLE -> CastleGen.generate(this.a, this.style, this.seed);
         case STATUE -> throw new IllegalStateException("a statue needs a skin");
      };
   }

   public GenResult generateStatue(Skin skin, String name, ColorSource colors) {
      return StatueGen.generate(skin, name, this.scale, this.palette, this.pose, this.dither, colors);
   }
}

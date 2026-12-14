package adris.altoclef.design.gen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class GenRequestTest {
   private static GenRequest parse(String line) throws GenRequest.BadRequest {
      return GenRequest.parse(Arrays.asList(line.split(" ")), () -> 4242L);
   }

   @Test
   void wall() throws Exception {
      GenRequest r = parse("wall 24 12 overgrown 7");
      assertEquals(GenRequest.Kind.WALL, r.kind);
      assertEquals(24, r.a);
      assertEquals(12, r.b);
      assertEquals("overgrown", r.style);
      assertEquals(7, r.seed);
      assertTrue(r.lanterns);
      assertEquals("wall 24 12 overgrown 7", r.words());
      GenRequest plain = parse("wall");
      assertEquals(24, plain.a);
      assertEquals(12, plain.b);
      assertEquals("stone", plain.style);
      assertEquals(4242, plain.seed, "a random seed when none is given");
      GenRequest dark = parse("walls 30 10 mossy nolanterns seed 9");
      assertEquals("overgrown", dark.style);
      assertFalse(dark.lanterns);
      assertEquals(9, dark.seed);
      assertEquals("wall 30 10 overgrown 9 nolanterns", dark.words());
   }

   @Test
   void numbersOutOfRangeAreFittedWithANote() throws Exception {
      GenRequest r = parse("wall 2 100");
      assertEquals(WallGen.MIN_LENGTH, r.a);
      assertEquals(WallGen.MAX_HEIGHT, r.b);
      assertEquals(2, r.notes.size());
      assertTrue(r.notes.get(0).contains("Length 2"));
   }

   @Test
   void house() throws Exception {
      GenRequest r = parse("house 9 7 3 spruce 5");
      assertEquals(GenRequest.Kind.HOUSE, r.kind);
      assertEquals(9, r.a);
      assertEquals(7, r.b);
      assertEquals(3, r.c);
      assertEquals("spruce", r.style);
      assertEquals(5, r.seed);
      GenRequest seedOnly = parse("house 9 7 12345");
      assertEquals(2, seedOnly.c, "a big third number is the seed, not floors");
      assertEquals(12345, seedOnly.seed);
      assertEquals("dark_oak", parse("house 11 9 dark").style);
      assertEquals("house 9 7 2 oak 4242", parse("cottage").words());
   }

   @Test
   void towerAndCastle() throws Exception {
      GenRequest t = parse("tower 6 24 sand 3");
      assertEquals(6, t.a);
      assertEquals(24, t.b);
      assertEquals("sand", t.style);
      assertEquals(3, t.seed);
      GenRequest c = parse("castle large deepslate 9");
      assertEquals(56, c.a);
      assertEquals("deepslate", c.style);
      assertEquals(9, c.seed);
      GenRequest n = parse("castle 48 3");
      assertEquals(48, n.a);
      assertEquals(3, n.seed);
      assertEquals(CastleGen.DEFAULT_SIZE, parse("castle").a);
   }

   @Test
   void statue() throws Exception {
      GenRequest s = parse("statue me 2 wool wave dither slim");
      assertEquals(GenRequest.Kind.STATUE, s.kind);
      assertEquals("me", s.skin);
      assertEquals(2.0, s.scale);
      assertEquals("wool", s.palette);
      assertEquals("wave", s.pose);
      assertTrue(s.dither);
      assertEquals(Boolean.TRUE, s.slim);
      assertEquals("statue me 2 wool wave dither slim", s.words());
      GenRequest d = parse("statue Notch");
      assertEquals("Notch", d.skin, "the skin name keeps its case");
      assertEquals(1.0, d.scale);
      assertEquals("natural", d.palette);
      assertEquals("stand", d.pose);
      assertNull(d.slim);
      // The first word is always the skin, even if it looks like a palette.
      assertEquals("wool", parse("statue wool terracotta").skin);
      assertEquals(3.0, parse("statue me 9").scale, "scale is fitted to 0.5..3");
      assertEquals(0.5, parse("statue me 0.5").scale);
   }

   @Test
   void badRequestsSayWhatToDo() {
      assertThrows(GenRequest.BadRequest.class, () -> GenRequest.parse(List.of(), () -> 1L));
      GenRequest.BadRequest unknown = assertThrows(GenRequest.BadRequest.class, () -> parse("dragon"));
      assertTrue(unknown.getMessage().contains("wall, house, tower, castle or statue"));
      GenRequest.BadRequest style = assertThrows(GenRequest.BadRequest.class, () -> parse("wall 24 12 marble"));
      assertTrue(style.getMessage().contains("stone, sand, deepslate, overgrown"), style.getMessage());
      assertThrows(GenRequest.BadRequest.class, () -> parse("statue"));
      assertThrows(GenRequest.BadRequest.class, () -> parse("statue me 2 3"));
      assertThrows(GenRequest.BadRequest.class, () -> parse("statue me sparkly"));
   }

   @Test
   void wordsMakeTheSameRequest() throws Exception {
      for (String line : List.of("wall 40 16 sand 11", "house 13 9 3 birch 12", "tower 8 30 deepslate 13", "castle 56 overgrown 14",
         "statue Steve 1.5 concrete stand dither wide")) {
         GenRequest a = parse(line);
         GenRequest b = parse(a.words());
         assertEquals(a.words(), b.words());
         assertEquals(line, a.words());
      }
   }

   @Test
   void generatesWhatWasAskedFor() throws Exception {
      GenResult wall = parse("wall 30 10 sand 2").generate();
      assertEquals(30, wall.grid().width());
      assertTrue(wall.name().startsWith("wall-sand"));
      GenResult house = parse("house 7 5 1 birch 2").generate();
      assertEquals(9, house.grid().width());
      assertTrue(house.description().contains("birch"));
   }
}

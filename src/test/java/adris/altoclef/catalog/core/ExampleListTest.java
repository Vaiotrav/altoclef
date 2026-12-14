package adris.altoclef.catalog.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** The example list shipped in the jar must stay a valid catalog list that only points at open-licensed files. */
class ExampleListTest {
   @Test
   void shippedExampleParses() throws Exception {
      String text;
      try (InputStream in = ExampleListTest.class.getResourceAsStream("/catalog/example-index.json")) {
         assertNotNull(in, "example list missing from resources");
         text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
      }

      IndexParser.Result r = IndexParser.parse(text, "file:/game/altoclef/catalog-example/index.json");
      assertTrue(r.ok(), r.error());
      assertTrue(r.warnings().isEmpty(), r.warnings().toString());
      assertEquals(4, r.entries().size());
      for (CatalogEntry e : r.entries()) {
         assertTrue(e.buildable(), e.id);
         assertTrue(e.primaryFile().startsWith("https://raw.githubusercontent.com/Greaby/"), e.primaryFile());
         assertTrue(Licenses.isOpen(e.license), e.license);
         assertEquals("decoration", e.category);
         assertNotNull(e.size);
         assertTrue(e.sizeClass() == SizeClass.SMALL || e.sizeClass() == SizeClass.MEDIUM, e.sizeText());
         assertTrue(e.materials.get("stone") > 0);
         assertTrue(e.sourceUrl.startsWith("https://github.com/Greaby/"));
      }
   }
}

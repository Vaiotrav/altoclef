package adris.altoclef.catalog.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class IndexParserTest {
   static final String BASE = "https://raw.githubusercontent.com/Vaiotrav/altoclef/library/library/index.json";

   static final String FULL = """
      {
        "format": 1,
        "generatedBy": "schemgen 2",
        "entries": [
          {
            "id": "iron-farm-small",
            "name": "Small iron farm",
            "category": "farm",
            "tags": ["iron", "villagers"],
            "description": "Three villagers and a zombie make golems.",
            "files": {"litematic": "farms/iron_farm.litematic", "schem": "farms/iron farm.schem"},
            "size": [9, 12, 9],
            "materials": {"minecraft:glass": 40, "hopper": 2, "minecraft:hopper": 1},
            "requirements": ["3 villagers", "1 zombie"],
            "outputPerHour": {"minecraft:iron_ingot": 380.5},
            "outputSource": "gametest",
            "difficulty": "medium",
            "verified": "gametest",
            "previews": {"front": "previews/iron_front.png", "top": "previews/iron_top.png", "iso": "previews/iron_iso.png"},
            "author": "AltoClef library",
            "license": "CC0-1.0",
            "minecraft": "26.4",
            "sourceUrl": "https://github.com/Vaiotrav/altoclef/tree/library",
            "futureField": {"anything": [1, 2, 3]}
          }
        ]
      }
      """;

   @Test
   void readsEveryFieldAndResolvesPaths() {
      IndexParser.Result r = IndexParser.parse(FULL, BASE);
      assertTrue(r.ok(), r.error());
      assertEquals(1, r.entries().size());
      CatalogEntry e = r.entries().get(0);
      assertEquals("iron-farm-small", e.id);
      assertEquals("Small iron farm", e.name);
      assertEquals("farm", e.category);
      assertEquals(List.of("iron", "villagers"), e.tags);
      assertEquals("https://raw.githubusercontent.com/Vaiotrav/altoclef/library/library/farms/iron_farm.litematic", e.files.get("litematic"));
      assertEquals("https://raw.githubusercontent.com/Vaiotrav/altoclef/library/library/farms/iron%20farm.schem", e.files.get("schem"));
      assertEquals(e.files.get("litematic"), e.primaryFile());
      assertEquals("litematic", e.primaryKind());
      assertArrayEquals(new int[]{9, 12, 9}, e.size);
      assertEquals(Map.of("glass", 40, "hopper", 3), e.materials);
      assertEquals(List.of("3 villagers", "1 zombie"), e.requirements);
      assertEquals(380.5, e.outputPerHour.get("iron_ingot"));
      assertEquals("gametest", e.outputSource);
      assertEquals("medium", e.difficulty);
      assertEquals("gametest", e.verified);
      assertEquals("https://raw.githubusercontent.com/Vaiotrav/altoclef/library/library/previews/iron_iso.png", e.previews.get("iso"));
      assertEquals("CC0-1.0", e.license);
      assertEquals("26.4", e.minecraft);
      assertEquals(SizeClass.SMALL, e.sizeClass());
      assertTrue(r.warnings().isEmpty(), r.warnings().toString());
   }

   @Test
   void onlineListsMayUseAbsoluteHttpsButNotLocalFiles() {
      String json = """
         {"format": 1, "entries": [
           {"id": "a", "name": "A", "files": {"litematic": "https://example.org/x/a.litematic"}},
           {"id": "b", "name": "B", "files": {"litematic": "http://example.org/b.litematic"}},
           {"id": "c", "name": "C", "files": {"litematic": "file:/etc/passwd"}},
           {"id": "d", "name": "D", "files": {"schem": "resource:/catalog/library/d.schem"}}
         ]}
         """;
      IndexParser.Result r = IndexParser.parse(json, BASE);
      assertEquals(4, r.entries().size());
      assertEquals("https://example.org/x/a.litematic", r.entries().get(0).primaryFile());
      assertNull(r.entries().get(1).primaryFile());
      assertNull(r.entries().get(2).primaryFile());
      assertNull(r.entries().get(3).primaryFile());
      assertFalse(r.entries().get(1).buildable());
      assertEquals(3, r.warnings().size());
   }

   @Test
   void bundledLibraryStaysInsideTheJarFolder() {
      String json = """
         {"format": 1, "entries": [
           {"id": "a", "files": {"litematic": "builds/a.litematic"}},
           {"id": "b", "files": {"litematic": "../../secret.litematic"}}
         ]}
         """;
      IndexParser.Result r = IndexParser.parse(json, "resource:/catalog/library/index.json");
      assertEquals("resource:/catalog/library/builds/a.litematic", r.entries().get(0).primaryFile());
      assertEquals("a", r.entries().get(0).name);
      assertNull(r.entries().get(1).primaryFile());
   }

   @Test
   void localListsResolveNextToTheFile() {
      String json = "{\"format\":1,\"entries\":[{\"id\":\"a\",\"files\":{\"litematic\":\"sub/a b.litematic\"}}]}";
      IndexParser.Result r = IndexParser.parse(json, "file:/games/mc/altoclef/my-list/index.json");
      assertEquals("file:/games/mc/altoclef/my-list/sub/a%20b.litematic", r.entries().get(0).primaryFile());
   }

   @Test
   void badFilesAndBadEntries() {
      assertFalse(IndexParser.parse("not json", BASE).ok());
      assertFalse(IndexParser.parse("[]", BASE).ok());
      assertTrue(IndexParser.parse("{\"format\": 2, \"entries\": []}", BASE).error().contains("format 2"));
      assertFalse(IndexParser.parse("{\"entries\": []}", BASE).ok());
      String json = """
         {"format": 1, "entries": [
           {"name": "no id"},
           "not an object",
           {"id": "ok", "difficulty": "impossible", "verified": "trust me", "size": [0, 2, 2], "category": "Farm",
            "materials": {"stone": "lots", "dirt": -3, "minecraft:oak_log": 5}},
           {"id": "ok", "name": "duplicate"}
         ]}
         """;
      IndexParser.Result r = IndexParser.parse(json, BASE);
      assertTrue(r.ok());
      assertEquals(1, r.entries().size());
      CatalogEntry e = r.entries().get(0);
      assertEquals("", e.difficulty);
      assertEquals("untested", e.verified);
      assertNull(e.size);
      assertEquals("farm", e.category);
      assertEquals(Map.of("oak_log", 5), e.materials);
      assertEquals(3, r.warnings().size(), r.warnings().toString());
   }

   @Test
   void categoriesGroupForFilters() {
      CatalogEntry e = new CatalogEntry();
      e.category = "redstone";
      assertEquals("other", e.categoryGroup());
      e.category = "utility";
      assertEquals("utility", e.categoryGroup());
      assertNotNull(e.toString());
   }
}

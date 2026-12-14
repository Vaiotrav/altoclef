package adris.altoclef.catalog.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CatalogLogicTest {
   static CatalogEntry entry(String id, String name, String category, String verified, String difficulty, int[] size, String... tags) {
      CatalogEntry e = new CatalogEntry();
      e.id = id;
      e.name = name;
      e.category = category;
      e.verified = verified;
      e.difficulty = difficulty;
      e.size = size;
      e.tags.addAll(List.of(tags));
      e.sourceId = "library";
      e.files.put("litematic", "https://example.org/" + id + ".litematic");
      return e;
   }

   @Test
   void searchAndFilters() {
      List<CatalogEntry> all = List.of(
         entry("iron", "Iron farm", "farm", "gametest", "medium", new int[]{9, 12, 9}, "iron", "villagers"),
         entry("wheat", "Wheat field", "farm", "untested", "easy", new int[]{20, 3, 20}, "food"),
         entry("tower", "Round tower", "build", "design-only", "hard", new int[]{15, 30, 15}, "castle"),
         entry("statue", "Big statue", "decoration", "untested", "", null)
      );
      CatalogQuery q = new CatalogQuery();
      assertEquals(4, q.apply(all).size());
      // Tested first, then design-only, then by difficulty.
      assertEquals(List.of("iron", "tower", "wheat", "statue"), q.apply(all).stream().map(e -> e.id).toList());
      q.text = "farm";
      assertEquals(List.of("iron", "wheat"), q.apply(all).stream().map(e -> e.id).toList());
      q.text = "villagers iron";
      assertEquals(List.of("iron"), q.apply(all).stream().map(e -> e.id).toList());
      q.text = "";
      q.category = "farm";
      q.size = SizeClass.MEDIUM;
      assertEquals(List.of("wheat"), q.apply(all).stream().map(e -> e.id).toList());
      q = new CatalogQuery();
      q.verifiedOnly = true;
      assertEquals(List.of("iron", "tower"), q.apply(all).stream().map(e -> e.id).toList());
      q = new CatalogQuery();
      q.size = SizeClass.UNKNOWN;
      assertEquals(List.of("statue"), q.apply(all).stream().map(e -> e.id).toList());
      q = new CatalogQuery();
      q.difficulty = "easy";
      assertEquals(List.of("wheat"), q.apply(all).stream().map(e -> e.id).toList());
   }

   @Test
   void sizeClasses() {
      assertEquals(SizeClass.SMALL, SizeClass.of(new int[]{16, 100, 3}));
      assertEquals(SizeClass.MEDIUM, SizeClass.of(new int[]{17, 1, 3}));
      assertEquals(SizeClass.LARGE, SizeClass.of(new int[]{5, 1, 49}));
      assertEquals(SizeClass.UNKNOWN, SizeClass.of(null));
      assertEquals(SizeClass.UNKNOWN, SizeClass.of(new int[]{0, 1, 1}));
   }

   @Test
   void materialsAgainstInventoryAndDepot() {
      Map<String, Integer> need = new java.util.LinkedHashMap<>();
      need.put("minecraft:glass", 40);
      need.put("hopper", 5);
      need.put("lava_bucket", 1);
      need.put("stone", 64);
      Map<String, Integer> inv = Map.of("glass", 10, "hopper", 9, "stone", 64);
      Map<String, Integer> depot = Map.of("glass", 25, "stone", 500);
      MaterialsCheck.Summary s = MaterialsCheck.compare(need, inv, depot, Set.of("lava_bucket"));
      assertEquals(110, s.needTotal());
      // glass 35/40, hopper 5/5, lava 0/1, stone 64/64 (the depot's stone is not needed)
      assertEquals(104, s.haveTotal());
      assertEquals(6, s.missingTotal());
      assertFalse(s.allReady());
      assertEquals(List.of("lava_bucket"), s.mustBring());
      assertEquals("glass", s.rows().get(0).item());
      assertEquals(5, s.rows().get(0).missing());
      assertEquals(10, s.rows().get(0).inInventory());
      assertEquals(25, s.rows().get(0).inDepot());
      assertEquals("lava_bucket", s.rows().get(1).item());
      assertFalse(s.rows().get(1).obtainable());
      MaterialsCheck.Row stone = s.rows().stream().filter(r -> r.item().equals("stone")).findFirst().orElseThrow();
      assertEquals(0, stone.inDepot());
      assertTrue(stone.ready());
      assertEquals(104.0 / 110.0, s.readyFraction(), 1e-9);
      assertTrue(MaterialsCheck.compare(Map.of(), inv, depot, Set.of()).allReady());
      assertEquals(1.0, MaterialsCheck.compare(Map.of(), inv, depot, Set.of()).readyFraction());
   }

   @Test
   void versions() {
      assertEquals(VersionCheck.Fit.SAME, VersionCheck.fit("26.4", "26.4"));
      assertEquals(VersionCheck.Fit.SAME, VersionCheck.fit("26.4", "26.4.1"));
      assertEquals(VersionCheck.Fit.SAME, VersionCheck.fit("26.4+", "26.4"));
      assertEquals(VersionCheck.Fit.OTHER, VersionCheck.fit("1.21", "26.4"));
      assertEquals(VersionCheck.Fit.OTHER, VersionCheck.fit("26.41", "26.4"));
      assertEquals(VersionCheck.Fit.UNKNOWN, VersionCheck.fit("", "26.4"));
      assertEquals("", VersionCheck.warning("26.4", "26.4"));
      assertTrue(VersionCheck.warning("1.17", "26.4").contains("Minecraft 1.17"));
      assertTrue(VersionCheck.warning(null, "26.4").contains("unknown"));
      assertEquals("", VersionCheck.warning(null, "26.4", false));
      assertTrue(VersionCheck.warning("1.16", "26.4", false).contains("a few blocks"));
      assertTrue(VersionCheck.warning("1.16", "26.4", true).contains("test world"));
   }

   @Test
   void names() {
      assertEquals("Circle 10x10", Names.pretty("circle-10x10"));
      assertEquals("129k ObsidianFarm End", Names.pretty("129k_ObsidianFarm_End"));
      assertEquals("Gemini TNT v1.4.1+mc1.21", Names.pretty("Gemini-TNT-v1.4.1+mc1.21"));
      assertEquals("128.8k Safe Obsidian Farm (Normal)", Names.pretty("128.8k Safe Obsidian Farm (Normal)"));
      assertEquals("ghast-cobble-ghast-cobble-115-2k", Names.slug("Ghast Cobble/Ghast Cobble 115.2k.litematic"));
      assertEquals("1.21", Names.versionIn("Gemini-TNT-v1.4.1+mc1.21"));
      assertEquals("1.21", Names.versionIn("Chestboat Wither Cage (1.21)"));
      assertEquals("1.20", Names.versionIn("Dual Core UTF Plexi 1.20+ (TNT) v1.0"));
      assertEquals("1.16", Names.versionIn("WitherMobSwitch1.16(BlockStre"));
      assertEquals("", Names.versionIn("PUTF flat (Core)-v1.0.0"));
      assertEquals("", Names.versionIn("Ghast Cobble 115.2k"));
      assertEquals("", Names.versionIn("413k Prenether Stacking Raid Farm"));
      assertEquals("", Names.versionIn("GhastCobble 21.6k"));
      assertArrayEquals(new int[]{15, 1, 15}, Names.flatSizeIn("circle-15x15"));
      assertEquals("Mercury", Names.madeBy("TNT Duper by Mercury"));
      assertEquals("cled0328", Names.madeBy("TNT Duper by cled0328"));
      assertEquals("Afferent Neuron", Names.madeBy("Carpet_TNT_Duper_by_Afferent_Neuron"));
      assertEquals("Scorpio", Names.madeBy("Wither Mob Switch by Scorpio (Block Stream)"));
      assertEquals("Hydrogen PDC & Scorpio", Names.madeBy("413k Prenether Stacking Raid Farm by Hydrogen PDC & Scorpio"));
      assertEquals("", Names.madeBy("Standby generator"));
      assertEquals("", Names.madeBy("Gemini-TNT-v1.4.1+mc1.21"));
      assertNull(Names.flatSizeIn("tower"));
      assertEquals("a_b", Names.safeFileName("a/b"));
      assertEquals("schematic", Names.safeFileName("..."));
   }

   @Test
   void mergeKeepsTheFirstCopyOfAFile() {
      CatalogEntry lib = entry("circle", "Circle", "decoration", "gametest", "easy", null);
      CatalogEntry community = entry("circle-15", "Circle 15", "decoration", "untested", "", null);
      community.sourceId = "github:x/y";
      community.files.put("litematic", lib.primaryFile().toUpperCase());
      CatalogEntry other = entry("other", "Other", "build", "untested", "", null);
      other.sourceId = "github:x/y";
      List<CatalogEntry> merged = Merge.merge(List.of(List.of(lib), List.of(community, other)));
      assertEquals(List.of(lib, other), merged);
   }

   @Test
   void fileDetailsReplaceSizeAndCountedBlocks() {
      CatalogEntry e = entry("farm", "Farm", "farm", "untested", "", new int[]{9, 9, 9});
      e.materials.put("glass", 10);
      e.materials.put("water_bucket", 2);
      assertTrue(e.materialsKnown());
      FileDetails d = new FileDetails();
      d.size = new int[]{9, 12, 9};
      d.materials.put("glass", 12);
      d.materials.put("hopper", 3);
      e.applyDetails(d);
      assertArrayEquals(new int[]{9, 12, 9}, e.size);
      assertEquals(Map.of("glass", 12, "hopper", 3, "water_bucket", 2), e.materials);
      e.applyDetails(d);
      assertEquals(Map.of("glass", 12, "hopper", 3, "water_bucket", 2), e.materials);
      CatalogEntry unread = entry("x", "X", "build", "untested", "", null);
      FileDetails bad = new FileDetails();
      bad.error = "Baritone can't read it";
      unread.applyDetails(bad);
      assertNull(unread.size);
      assertFalse(unread.materialsKnown());
   }

   @Test
   void licenses() {
      assertTrue(Licenses.isOpen("CC0-1.0"));
      assertTrue(Licenses.isOpen("mit"));
      assertFalse(Licenses.isOpen("NOASSERTION"));
      assertFalse(Licenses.isOpen(""));
      assertFalse(Licenses.isOpen(null));
      assertEquals("CC0 1.0 (public domain)", Licenses.describe("CC0-1.0"));
      assertEquals("no license given", Licenses.describe(""));
   }
}

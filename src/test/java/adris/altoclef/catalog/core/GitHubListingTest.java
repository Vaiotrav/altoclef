package adris.altoclef.catalog.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;

class GitHubListingTest {
   static final String REPO = """
      {"full_name": "DuskScorpio/Scorpio-File-Downloads", "default_branch": "main",
       "license": {"key": "cc0-1.0", "spdx_id": "CC0-1.0", "name": "Creative Commons Zero v1.0 Universal"},
       "owner": {"login": "DuskScorpio"}, "stargazers_count": 99}
      """;
   static final String TREE = """
      {"sha": "abc", "truncated": false, "tree": [
        {"path": "Files", "type": "tree"},
        {"path": "Files/Ghast Cobble/Ghast Cobble 115.2k.litematic", "type": "blob", "size": 12345},
        {"path": "Files/Ghast Cobble/10gt.png", "type": "blob", "size": 100},
        {"path": "Files/Gemini/Schematics/Gemini-TNT-v1.4.1+mc1.21.litematic", "type": "blob", "size": 999},
        {"path": "Files/Need Testing/Gemini-Wither-v0.3.1-test+mc1.17.litematic", "type": "blob", "size": 999},
        {"path": "Files/PUTF ♭/PUTF flat (Core)-v1.0.0.litematic", "type": "blob", "size": 999},
        {"path": "Files/75k Obsidian Farm.zip", "type": "blob", "size": 999},
        {"path": "Files/TNT Dupers/TNT Duper by Mercury.litematic", "type": "blob", "size": 562},
        {"path": "Files/Wither Mob Switch/Wither Mob Switch by Scorpio (Block Stream).litematic", "type": "blob", "size": 562},
        {"path": "Files/Scorpio Big Spruce/Litematics (1.21+)/Scorpio Big Spruce (TNT) (1.21+).litematic", "type": "blob", "size": 562},
        {"path": "Files/huge.litematic", "type": "blob", "size": 99999999},
        {"path": "README.md", "type": "blob", "size": 10},
        {"path": "other/elsewhere.schem", "type": "blob", "size": 10}
      ]}
      """;

   @Test
   void openLicensedRepositoryBecomesEntries() {
      GitHubSource s = SourcesConfig.community().get(0);
      GitHubListing.Result r = GitHubListing.entries(s, REPO, TREE);
      assertNull(r.refused());
      assertEquals("CC0-1.0", r.license());
      assertEquals("main", r.branch());
      assertEquals(6, r.entries().size(), r.entries().toString());
      CatalogEntry mobSwitch = r.entries().get(4);
      assertEquals("DuskScorpio", mobSwitch.author);
      assertEquals("utility", mobSwitch.category);
      CatalogEntry spruce = r.entries().get(5);
      assertEquals(List.of("technical", "scorpio big spruce"), spruce.tags);
      assertEquals("1.21", spruce.minecraft);
      CatalogEntry duper = r.entries().get(3);
      assertEquals("TNT Duper by Mercury", duper.name);
      assertEquals("Mercury (shared by DuskScorpio)", duper.author);
      assertEquals("utility", duper.category);
      CatalogEntry ghast = r.entries().get(0);
      assertEquals("ghast-cobble-ghast-cobble-115-2k", ghast.id);
      assertEquals("Ghast Cobble 115.2k", ghast.name);
      assertEquals("farm", ghast.category);
      assertEquals(List.of("technical", "ghast cobble"), ghast.tags);
      assertEquals("https://raw.githubusercontent.com/DuskScorpio/Scorpio-File-Downloads/main/Files/Ghast%20Cobble/Ghast%20Cobble%20115.2k.litematic",
         ghast.primaryFile());
      assertEquals("https://github.com/DuskScorpio/Scorpio-File-Downloads/blob/main/Files/Ghast%20Cobble/Ghast%20Cobble%20115.2k.litematic",
         ghast.sourceUrl);
      assertEquals("DuskScorpio", ghast.author);
      assertEquals("CC0-1.0", ghast.license);
      assertEquals("untested", ghast.verified);
      assertEquals("Ghast Cobble 115.2k: a technical design shared by Scorpio (Ghast Cobble).", ghast.description);
      CatalogEntry gemini = r.entries().get(1);
      assertEquals("1.21", gemini.minecraft);
      assertEquals(List.of("technical", "gemini"), gemini.tags);
      CatalogEntry putf = r.entries().get(2);
      assertTrue(putf.primaryFile().contains("PUTF%20%E2%99%AD/PUTF%20flat%20%28Core%29-v1.0.0.litematic"), putf.primaryFile());
      assertEquals("", putf.minecraft);
   }

   @Test
   void repositoriesWithoutAnOpenLicenseAreNotUsed() {
      GitHubSource s = SourcesConfig.community().get(0);
      String noLicense = "{\"default_branch\": \"main\", \"license\": null}";
      GitHubListing.Result r = GitHubListing.entries(s, noLicense, TREE);
      assertTrue(r.entries().isEmpty());
      assertEquals("it has no open license", r.refused());
      String other = "{\"default_branch\": \"main\", \"license\": {\"spdx_id\": \"NOASSERTION\"}}";
      assertEquals("it has no open license", GitHubListing.entries(s, other, TREE).refused());
      String allRights = "{\"license\": {\"spdx_id\": \"CC-BY-NC-4.0\"}}";
      assertTrue(GitHubListing.entries(s, allRights, TREE).refused().contains("CC-BY-NC-4.0"));
   }

   @Test
   void circlesGetTheirSizeFromTheName() {
      GitHubSource circles = SourcesConfig.community().get(1);
      String repo = "{\"default_branch\": \"main\", \"license\": {\"spdx_id\": \"CC0-1.0\"}, \"owner\": {\"login\": \"Greaby\"}}";
      String tree = "{\"tree\": [{\"path\": \"schematics/circle-15x15.litematic\", \"type\": \"blob\", \"size\": 518}], \"truncated\": true}";
      GitHubListing.Result r = GitHubListing.entries(circles, repo, tree);
      assertTrue(r.truncated());
      CatalogEntry c = r.entries().get(0);
      assertEquals("Circle 15x15", c.name);
      assertEquals("decoration", c.category);
      assertArrayEquals(new int[]{15, 1, 15}, c.size);
      assertEquals(List.of("circle", "guide"), c.tags);
      assertEquals(SizeClass.SMALL, c.sizeClass());
   }

   @Test
   void urlsAndDefaultBranch() {
      GitHubSource s = new GitHubSource("a/b", "", "", "build");
      assertEquals("https://api.github.com/repos/a/b", GitHubListing.repoUrl(s));
      assertEquals("trunk", GitHubListing.branch(s, "{\"default_branch\": \"trunk\"}"));
      assertEquals("main", GitHubListing.branch(s, "broken"));
      assertEquals("https://api.github.com/repos/a/b/git/trees/trunk?recursive=1", GitHubListing.treeUrl(s, "trunk"));
      assertTrue(s.valid());
      assertTrue(!new GitHubSource("a/b/c", "", "", "x").valid());
      assertEquals("github:a/b", s.id());
   }

   @Test
   void sourcesFileRoundTripAndNewCommunityRepos() throws Exception {
      ObjectMapper m = new ObjectMapper();
      SourcesConfig d = SourcesConfig.defaults();
      String json = m.writeValueAsString(d);
      SourcesConfig back = m.readValue(json.replace("\"format\":1", "\"format\":1,\"later\":true"), SourcesConfig.class);
      assertEquals(1, back.lists.size());
      assertEquals("altoclef/catalog-example/index.json", back.lists.get(0).url);
      assertEquals(2, back.github.size());
      assertEquals(List.of("Need Testing/"), back.github.get(0).exclude);
      // Deleted by the player: stays deleted.
      back.github.remove(1);
      assertTrue(!back.addMissingCommunity());
      assertEquals(1, back.github.size());
      // A file from before 'offered' existed gets the repositories it never saw.
      SourcesConfig old = m.readValue("{\"format\":1,\"github\":[]}", SourcesConfig.class);
      assertTrue(old.addMissingCommunity());
      assertEquals(2, old.github.size());
      assertTrue(!old.addMissingCommunity());
      back.github.get(0).enabled = false;
      assertTrue(!back.addMissingCommunity());
      assertTrue(!back.github.get(0).enabled);
   }
}

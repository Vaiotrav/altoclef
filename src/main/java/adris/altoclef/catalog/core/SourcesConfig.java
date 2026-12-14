package adris.altoclef.catalog.core;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.ArrayList;
import java.util.List;

/**
 * {@code altoclef/catalog-sources.json}: more catalog lists ({@code index.json} files in the same format as the
 * built-in library), and the community GitHub repositories (which can be switched off here).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class SourcesConfig {
   @JsonIgnoreProperties(ignoreUnknown = true)
   public static final class ListSource {
      public String name = "";
      /** https URL of an index.json, or a path on this computer (relative to the game folder). */
      public String url = "";
      public boolean enabled = true;

      public ListSource() {
      }

      public ListSource(String name, String url, boolean enabled) {
         this.name = name;
         this.url = url;
         this.enabled = enabled;
      }

      public String id() {
         return "list:" + Names.slug(this.url);
      }
   }

   public int format = 1;
   public List<String> help = new ArrayList<>();
   /** Use the built-in library (and check it online for updates). */
   public boolean library = true;
   public List<ListSource> lists = new ArrayList<>();
   public List<GitHubSource> github = new ArrayList<>();
   /** Community repositories already offered once, so one you delete from the list stays deleted. */
   public List<String> offered = new ArrayList<>();

   /** The file written on first start: one example list, and the community repositories. */
   public static SourcesConfig defaults() {
      SourcesConfig c = new SourcesConfig();
      c.help.add("Catalog sources for AltoClef Autopilot. 'lists' are index.json files in the catalog format (format 1):");
      c.help.add("an https URL, or a path on this computer relative to the game folder. Paths inside a list are relative to the list.");
      c.help.add("'github' repositories are only used when GitHub shows an open license for them; set enabled to false to hide one, or delete it.");
      c.lists.add(new ListSource("Example list (round build guides)", "altoclef/catalog-example/index.json", true));
      c.github.addAll(community());
      c.github.forEach(g -> c.offered.add(g.repo.toLowerCase(java.util.Locale.ROOT)));
      return c;
   }

   /** The community repositories this AltoClef knows (open licenses checked again on every refresh). */
   public static List<GitHubSource> community() {
      List<GitHubSource> out = new ArrayList<>();
      GitHubSource scorpio = new GitHubSource("DuskScorpio/Scorpio-File-Downloads", "main", "Files/", "farm");
      scorpio.exclude.add("Need Testing/");
      scorpio.tags.add("technical");
      for (String w : java.util.List.of("tnt duper", "cage", "mob switch", "loader", "retract", "mis", "sorter")) {
         scorpio.categoryWords.put(w, "utility");
      }

      scorpio.description = "{name}: a technical design shared by Scorpio ({folder}).";
      out.add(scorpio);
      GitHubSource circles = new GitHubSource("Greaby/minecraft-circles-schematics", "main", "schematics/", "decoration");
      circles.tags.add("circle");
      circles.tags.add("guide");
      circles.description = "{name}: a flat ring of blocks, a guide for round towers, domes and walls.";
      circles.flatSizeFromName = true;
      out.add(circles);
      return out;
   }

   /**
    * Add community repositories a newer AltoClef knows that this (older) file was never offered. One the player deleted
    * is not added back.
    */
   public boolean addMissingCommunity() {
      boolean changed = false;
      for (GitHubSource s : community()) {
         String key = s.repo.toLowerCase(java.util.Locale.ROOT);
         boolean listed = this.github.stream().anyMatch(g -> g.repo != null && g.repo.equalsIgnoreCase(s.repo));
         if (!listed && !this.offered.contains(key)) {
            this.github.add(s);
            changed = true;
         }

         if (!this.offered.contains(key)) {
            this.offered.add(key);
            changed = true;
         }
      }

      return changed;
   }
}

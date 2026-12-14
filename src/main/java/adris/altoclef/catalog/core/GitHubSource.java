package adris.altoclef.catalog.core;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.ArrayList;
import java.util.List;

/**
 * A GitHub repository whose schematic files become catalog entries (one per file). Only used when GitHub reports an
 * open license for it ({@link Licenses}); files are downloaded from GitHub when you press Get it, never bundled.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class GitHubSource {
   /** "owner/name". */
   public String repo;
   /** Branch to read; empty = the repository's default branch. */
   public String branch = "";
   /** Only files under this folder ("" = whole repository). */
   public String path = "";
   /** Folders to leave out (e.g. "Need Testing/"). */
   public List<String> exclude = new ArrayList<>();
   public String category = "build";
   /**
    * Words in a file's path that give it another category, checked in order (whole words, any case), e.g.
    * {"cage": "utility"}. Files with none of the words get {@link #category}.
    */
   public java.util.Map<String, String> categoryWords = new java.util.LinkedHashMap<>();
   public List<String> tags = new ArrayList<>();
   /** Description for every entry; "{name}" and "{folder}" are filled in. */
   public String description = "";
   /** Read a flat footprint from names like "circle-15x15". */
   public boolean flatSizeFromName;
   public boolean enabled = true;

   public GitHubSource() {
   }

   public GitHubSource(String repo, String branch, String path, String category) {
      this.repo = repo;
      this.branch = branch;
      this.path = path;
      this.category = category;
   }

   public String id() {
      return "github:" + this.repo.toLowerCase(java.util.Locale.ROOT);
   }

   public String owner() {
      int slash = this.repo.indexOf('/');
      return slash > 0 ? this.repo.substring(0, slash) : this.repo;
   }

   public String name() {
      int slash = this.repo.indexOf('/');
      return slash > 0 ? this.repo.substring(slash + 1) : this.repo;
   }

   /** The category for a file at this path (relative to the repository). */
   public String categoryFor(String path) {
      String words = " " + (path == null ? "" : path).replaceAll("[/_.()\\[\\]-]+", " ").toLowerCase(java.util.Locale.ROOT) + " ";
      for (java.util.Map.Entry<String, String> rule : this.categoryWords.entrySet()) {
         String w = rule.getKey() == null ? "" : rule.getKey().strip().toLowerCase(java.util.Locale.ROOT);
         if (!w.isEmpty() && words.contains(" " + w + " ") && rule.getValue() != null && !rule.getValue().isBlank()) {
            return rule.getValue().strip().toLowerCase(java.util.Locale.ROOT);
         }
      }

      return this.category == null || this.category.isBlank() ? "build" : this.category.strip().toLowerCase(java.util.Locale.ROOT);
   }

   public boolean valid() {
      return this.repo != null && this.repo.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+");
   }
}

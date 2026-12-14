package adris.altoclef.catalog.core;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Turns GitHub's REST answers for a repository ({@code GET /repos/{owner}/{repo}}) and its file tree
 * ({@code GET /repos/{owner}/{repo}/git/trees/{branch}?recursive=1}) into catalog entries. Pure: no network here.
 */
public final class GitHubListing {
   public static final String API = "https://api.github.com";
   private static final ObjectMapper JSON = new ObjectMapper();
   private static final Set<String> KINDS = Set.of("litematic", "schem", "schematic");

   /** Entries, or the reason the repository is not used (no open license, ...). */
   public record Result(List<CatalogEntry> entries, String refused, String license, String branch, boolean truncated) {
   }

   private GitHubListing() {
   }

   public static String repoUrl(GitHubSource s) {
      return API + "/repos/" + s.repo;
   }

   public static String treeUrl(GitHubSource s, String branch) {
      return API + "/repos/" + s.repo + "/git/trees/" + encode(branch) + "?recursive=1";
   }

   /** The branch to list: the configured one, else the repository's default branch. */
   public static String branch(GitHubSource s, String repoJson) {
      if (s.branch != null && !s.branch.isBlank()) {
         return s.branch;
      }

      try {
         String b = JSON.readTree(repoJson).path("default_branch").asText("");
         return b.isBlank() ? "main" : b;
      } catch (Exception e) {
         return "main";
      }
   }

   /** The license GitHub detected (SPDX id), or "" if none. */
   public static String license(String repoJson) {
      try {
         JsonNode lic = JSON.readTree(repoJson).path("license");
         String id = lic.path("spdx_id").asText("");
         return "NOASSERTION".equalsIgnoreCase(id) ? "" : id;
      } catch (Exception e) {
         return "";
      }
   }

   public static Result entries(GitHubSource s, String repoJson, String treeJson) {
      List<CatalogEntry> out = new ArrayList<>();
      String license = license(repoJson);
      String branch = branch(s, repoJson);
      if (!Licenses.isOpen(license)) {
         return new Result(out, license.isEmpty() ? "it has no open license" : "its license (" + license + ") is not an open one", license, branch, false);
      }

      JsonNode tree;
      try {
         tree = JSON.readTree(treeJson);
      } catch (Exception e) {
         return new Result(out, "GitHub's file list could not be read", license, branch, false);
      }

      String prefix = s.path == null ? "" : s.path.replace('\\', '/');
      Set<String> ids = new HashSet<>();
      for (JsonNode item : tree.path("tree")) {
         if (!"blob".equals(item.path("type").asText())) {
            continue;
         }

         String path = item.path("path").asText("");
         String fileName = path.substring(path.lastIndexOf('/') + 1);
         String kind = Names.extension(fileName);
         if (!KINDS.contains(kind) || !path.startsWith(prefix) || excluded(s, path)) {
            continue;
         }

         // Very large files are left out: they are usually whole worlds or huge machines.
         if (item.path("size").asLong(0) > 16L * 1024 * 1024) {
            continue;
         }

         CatalogEntry e = new CatalogEntry();
         e.id = Names.slug(path.substring(prefix.length()));
         if (!ids.add(e.id)) {
            continue;
         }

         String base = Names.base(fileName);
         String folder = folderOf(path.substring(prefix.length()));
         e.name = Names.pretty(base);
         e.category = s.categoryFor(path.substring(prefix.length()));
         e.tags.addAll(s.tags);
         // The first folder names the design ("Ghast Cobble"); folders like "Litematics (1.21+)" only sort files.
         if (!folder.isEmpty()) {
            String t = folder.split("/")[0].replaceAll("[_]+", " ").strip().toLowerCase(Locale.ROOT);
            if (!t.isEmpty() && !t.contains("litematic") && !t.contains("schematic") && !e.tags.contains(t)) {
               e.tags.add(t);
            }
         }

         String template = s.description == null || s.description.isBlank() ? "{name}, shared in " + s.repo + "." : s.description;
         e.description = template.replace("{name}", e.name).replace("{folder}", folder.isEmpty() ? s.repo : folder);
         e.files.put(kind, rawUrl(s.repo, branch, path));
         // "TNT Duper by Mercury" was made by Mercury and shared by the repository owner.
         String by = Names.madeBy(e.name);
         String owner = s.owner().toLowerCase(Locale.ROOT);
         boolean ownWork = by.isEmpty() || owner.contains(by.toLowerCase(Locale.ROOT)) || by.toLowerCase(Locale.ROOT).contains(owner);
         e.author = ownWork ? s.owner() : by + " (shared by " + s.owner() + ")";
         e.license = license;
         e.minecraft = Names.versionIn(base).isEmpty() ? Names.versionIn(folder) : Names.versionIn(base);
         e.sourceUrl = "https://github.com/" + s.repo + "/blob/" + encode(branch) + "/" + encodePath(path);
         e.verified = "untested";
         if (s.flatSizeFromName) {
            e.size = Names.flatSizeIn(base);
         }

         out.add(e);
      }

      return new Result(out, null, license, branch, tree.path("truncated").asBoolean(false));
   }

   private static boolean excluded(GitHubSource s, String path) {
      for (String x : s.exclude) {
         if (x != null && !x.isBlank() && path.contains(x)) {
            return true;
         }
      }

      return false;
   }

   private static String folderOf(String relPath) {
      int slash = relPath.lastIndexOf('/');
      return slash > 0 ? relPath.substring(0, slash) : "";
   }

   public static String rawUrl(String repo, String branch, String path) {
      return "https://raw.githubusercontent.com/" + repo + "/" + encode(branch) + "/" + encodePath(path);
   }

   private static String encodePath(String path) {
      StringBuilder sb = new StringBuilder();
      for (String seg : path.split("/")) {
         if (sb.length() > 0) {
            sb.append('/');
         }

         sb.append(encode(seg));
      }

      return sb.toString();
   }

   private static String encode(String s) {
      return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
   }
}

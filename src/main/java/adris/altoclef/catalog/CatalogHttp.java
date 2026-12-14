package adris.altoclef.catalog;

import adris.altoclef.autopilot.core.state.JsonStore;
import adris.altoclef.catalog.core.Locations;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Downloads for the catalog: https only, a generic User-Agent (nothing about the player), and a saved copy of every
 * answer in {@code altoclef/catalog-cache/http/}. Saved copies are asked for again with their ETag, so an unchanged
 * file costs almost nothing (and GitHub does not count it against its 60-an-hour limit). When a site says "too many
 * requests", the catalog waits as long as it asks and uses the saved copy meanwhile.
 */
final class CatalogHttp {
   static final String USER_AGENT = "AltoClef-Autopilot-Catalog/1";
   private static final int TIMEOUT_MS = 20_000;
   /** After a failure, a normal (not forced) check waits this long before asking again. */
   private static final long RETRY_AFTER_FAILURE_MS = 30 * 60_000L;
   private static final long MAX_WAIT_MS = 2 * 3600_000L;

   enum Mode {
      /** Use the saved copy while it is younger than maxAge, else ask the site (with the ETag). */
      NORMAL,
      /** Ask the site now (still waiting when a site asked us to). */
      FORCE,
      /** Never go online: only saved copies. */
      CACHE_ONLY
   }

   /** An answer: the body (fresh or saved), when it was saved, and what went wrong online, if anything. */
   record Result(byte[] body, boolean live, long savedAt, String error) {
      boolean ok() {
         return this.body != null;
      }

      String text() {
         return this.body == null ? null : new String(this.body, StandardCharsets.UTF_8);
      }
   }

   @JsonIgnoreProperties(ignoreUnknown = true)
   public static final class Meta {
      public String url;
      public String etag;
      public String lastModified;
      public long fetchedAt;
      public long bytes;
   }

   private final File dir;
   private final Map<String, Long> waitUntil = new ConcurrentHashMap<>();
   private final Map<String, String> waitWhy = new ConcurrentHashMap<>();
   private final Map<String, Long> failedAt = new ConcurrentHashMap<>();

   CatalogHttp(File dir) {
      this.dir = dir;
   }

   Result get(String url, int maxBytes, long maxAgeMs, Mode mode) {
      if (!Locations.isRemote(url)) {
         return new Result(null, false, 0, "Only https links are used.");
      }

      File bodyFile = this.file(url, ".bin");
      File metaFile = this.file(url, ".json");
      Meta meta = readMeta(metaFile);
      byte[] saved = meta == null ? null : readFile(bodyFile, maxBytes);
      if (saved == null) {
         meta = null;
      }

      long savedAt = meta == null ? 0 : meta.fetchedAt;
      long now = System.currentTimeMillis();
      if (mode == Mode.CACHE_ONLY) {
         return new Result(saved, false, savedAt, saved == null ? "Not downloaded yet." : null);
      }

      if (mode == Mode.NORMAL && saved != null && now - savedAt < maxAgeMs) {
         return new Result(saved, false, savedAt, null);
      }

      String host = host(url);
      Long until = this.waitUntil.get(host);
      if (until != null && now < until) {
         return new Result(saved, false, savedAt, this.waitWhy.getOrDefault(host, "Waiting before asking " + host + " again."));
      }

      Long failed = this.failedAt.get(url);
      if (mode == Mode.NORMAL && failed != null && now - failed < RETRY_AFTER_FAILURE_MS) {
         return new Result(saved, false, savedAt, saved == null ? "Could not download it a moment ago; trying again later." : null);
      }

      HttpURLConnection c = null;
      try {
         c = (HttpURLConnection) URI.create(url).toURL().openConnection();
         c.setConnectTimeout(TIMEOUT_MS);
         c.setReadTimeout(TIMEOUT_MS);
         c.setInstanceFollowRedirects(true);
         c.setUseCaches(false);
         c.setRequestProperty("User-Agent", USER_AGENT);
         if ("api.github.com".equals(host)) {
            c.setRequestProperty("Accept", "application/vnd.github+json");
            c.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
         }

         if (saved != null && meta.etag != null && !meta.etag.isBlank()) {
            c.setRequestProperty("If-None-Match", meta.etag);
         } else if (saved != null && meta.lastModified != null && !meta.lastModified.isBlank()) {
            c.setRequestProperty("If-Modified-Since", meta.lastModified);
         }

         int code = c.getResponseCode();
         if (code == 304 && saved != null) {
            meta.fetchedAt = now;
            writeMeta(metaFile, meta);
            this.failedAt.remove(url);
            return new Result(saved, true, now, null);
         }

         if (code == 200) {
            long length = c.getContentLengthLong();
            if (length > maxBytes) {
               return this.fail(url, saved, savedAt, tooBig(maxBytes));
            }

            byte[] data;
            try (InputStream in = c.getInputStream()) {
               data = readCapped(in, maxBytes);
            }

            if (data == null) {
               return this.fail(url, saved, savedAt, tooBig(maxBytes));
            }

            Meta m = new Meta();
            m.url = url;
            m.etag = c.getHeaderField("ETag");
            m.lastModified = c.getHeaderField("Last-Modified");
            m.fetchedAt = now;
            m.bytes = data.length;
            writeAtomic(bodyFile, data);
            writeMeta(metaFile, m);
            this.failedAt.remove(url);
            return new Result(data, true, now, null);
         }

         if (code == 403 || code == 429) {
            long wait = waitMs(c, code, now);
            if (wait > 0) {
               this.waitUntil.put(host, now + wait);
               this.waitWhy.put(host, siteName(host) + " asked to wait until " + clock(now + wait) + " (too many requests).");
               return new Result(saved, false, savedAt, this.waitWhy.get(host));
            }
         }

         return this.fail(url, saved, savedAt, switch (code) {
            case 404 -> "Not found (404).";
            case 403 -> "Not allowed (403).";
            case 410 -> "Removed by its owner (410).";
            default -> "The site answered " + code + ".";
         });
      } catch (IOException | RuntimeException e) {
         return this.fail(url, saved, savedAt, "No connection (" + e.getClass().getSimpleName() + ").");
      } finally {
         if (c != null) {
            closeQuietly(c);
         }
      }
   }

   /** Forget a saved copy (a file that turned out to be broken). */
   void forget(String url) {
      this.file(url, ".bin").delete();
      this.file(url, ".json").delete();
   }

   private Result fail(String url, byte[] saved, long savedAt, String why) {
      this.failedAt.put(url, System.currentTimeMillis());
      return new Result(saved, false, savedAt, why);
   }

   private File file(String url, String ext) {
      return new File(this.dir, sha1(url) + ext);
   }

   static String host(String url) {
      try {
         String h = URI.create(url).getHost();
         return h == null ? "" : h.toLowerCase(Locale.ROOT);
      } catch (RuntimeException e) {
         return "";
      }
   }

   private static String siteName(String host) {
      return host.endsWith("github.com") || host.endsWith("githubusercontent.com") ? "GitHub" : host;
   }

   private static String tooBig(int maxBytes) {
      String limit = maxBytes >= 1 << 20 ? (maxBytes >> 20) + " MB" : Math.max(1, maxBytes >> 10) + " KB";
      return "Bigger than " + limit + ", so it is not downloaded.";
   }

   static String clock(long ms) {
      return DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(ms));
   }

   private static long waitMs(HttpURLConnection c, int code, long now) {
      String remaining = c.getHeaderField("X-RateLimit-Remaining");
      String reset = c.getHeaderField("X-RateLimit-Reset");
      String retryAfter = c.getHeaderField("Retry-After");
      try {
         if (retryAfter != null) {
            return clampWait(Long.parseLong(retryAfter.strip()) * 1000L);
         }

         if ("0".equals(remaining == null ? null : remaining.strip()) && reset != null) {
            return clampWait(Long.parseLong(reset.strip()) * 1000L - now);
         }
      } catch (NumberFormatException ignored) {
      }

      return code == 429 ? 10 * 60_000L : 0;
   }

   private static long clampWait(long ms) {
      return Math.max(60_000L, Math.min(MAX_WAIT_MS, ms));
   }

   private static void closeQuietly(HttpURLConnection c) {
      try {
         InputStream err = c.getErrorStream();
         if (err != null) {
            err.close();
         }
      } catch (IOException | RuntimeException ignored) {
      }
   }

   /** Reads at most {@code max} bytes; null when there is more. */
   static byte[] readCapped(InputStream in, int max) throws IOException {
      ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(max, 1 << 16));
      byte[] buf = new byte[1 << 14];
      int total = 0;
      int n;
      while ((n = in.read(buf)) != -1) {
         total += n;
         if (total > max) {
            return null;
         }

         out.write(buf, 0, n);
      }

      return out.toByteArray();
   }

   static byte[] readFile(File f, int max) {
      try {
         if (!f.isFile() || f.length() > max) {
            return null;
         }

         return Files.readAllBytes(f.toPath());
      } catch (IOException | RuntimeException e) {
         return null;
      }
   }

   static void writeAtomic(File f, byte[] data) throws IOException {
      File parent = f.getAbsoluteFile().getParentFile();
      if (parent != null) {
         parent.mkdirs();
      }

      File tmp = new File(parent, f.getName() + ".tmp");
      Files.write(tmp.toPath(), data);
      try {
         Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      } catch (IOException e) {
         Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING);
      }
   }

   private static Meta readMeta(File f) {
      try {
         return f.isFile() ? JsonStore.mapper().readValue(f, Meta.class) : null;
      } catch (IOException | RuntimeException e) {
         return null;
      }
   }

   private static void writeMeta(File f, Meta m) {
      try {
         writeAtomic(f, JsonStore.mapper().writeValueAsBytes(m));
      } catch (IOException | RuntimeException ignored) {
      }
   }

   static String sha1(String s) {
      return digest("SHA-1", s.getBytes(StandardCharsets.UTF_8));
   }

   static String sha256(byte[] data) {
      return digest("SHA-256", data);
   }

   private static String digest(String algorithm, byte[] data) {
      try {
         return HexFormat.of().formatHex(MessageDigest.getInstance(algorithm).digest(data));
      } catch (Exception e) {
         return Integer.toHexString(java.util.Arrays.hashCode(data));
      }
   }
}

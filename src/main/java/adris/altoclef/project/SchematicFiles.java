package adris.altoclef.project;

import adris.altoclef.Debug;
import adris.altoclef.design.BlockGrid;
import adris.altoclef.design.SchematicFormats;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import net.fabricmc.loader.api.FabricLoader;

/**
 * The schematic files in {@code .minecraft/schematics/} (subfolders included): {@code .schem}, {@code .litematic},
 * {@code .schematic} and structure {@code .nbt}. Files are read on a background thread; their size and block count
 * are remembered for listing.
 */
public final class SchematicFiles {
   /** Bigger files are not read just to be listed. */
   private static final long LIST_LIMIT_BYTES = 24L * 1024 * 1024;
   private static final ExecutorService LOADER = Executors.newSingleThreadExecutor(r -> {
      Thread t = new Thread(r, "AltoClef schematic loader");
      t.setDaemon(true);
      return t;
   });
   private static final Map<String, Info> INFO = new LinkedHashMap<>();
   private static volatile int version;

   private SchematicFiles() {
   }

   /** What listing shows about a file. {@code error} is set if it couldn't be read. */
   public record Info(int w, int h, int l, int blocks, String error) {
      public String describe() {
         return this.error != null ? "can't read: " + this.error : this.w + "x" + this.h + "x" + this.l + ", " + this.blocks + " blocks";
      }
   }

   public static Path dir() {
      return FabricLoader.getInstance().getGameDir().resolve("schematics");
   }

   /** Schematic files, by name (relative path, "/" separated). */
   public static List<File> list() {
      List<File> out = new ArrayList<>();
      File root = dir().toFile();
      collect(root, out, 0);
      out.sort((a, b) -> name(a).compareToIgnoreCase(name(b)));
      return out;
   }

   private static void collect(File dir, List<File> out, int depth) {
      File[] files = dir.listFiles();
      if (files == null || depth > 3) {
         return;
      }

      for (File f : files) {
         if (f.isDirectory()) {
            collect(f, out, depth + 1);
         } else if (SchematicFormats.isSchematicFile(f.getName())) {
            out.add(f);
         }
      }
   }

   /** Relative name without extension, e.g. "castles/keep". */
   public static String name(File f) {
      String rel = dir().toFile().toPath().relativize(f.toPath()).toString().replace(File.separatorChar, '/');
      int dot = rel.lastIndexOf('.');
      return dot > 0 ? rel.substring(0, dot) : rel;
   }

   /** Find a file by name: exact (with or without extension), then a unique prefix. Null if none or ambiguous. */
   public static File find(String query) {
      String q = query.replace('\\', '/').toLowerCase(Locale.ROOT);
      List<File> files = list();
      for (File f : files) {
         String n = name(f).toLowerCase(Locale.ROOT);
         String full = n + "." + SchematicFormats.extension(f.getName());
         if (n.equals(q) || full.equals(q) || f.getName().equalsIgnoreCase(query)) {
            return f;
         }
      }

      File match = null;
      for (File f : files) {
         String n = name(f).toLowerCase(Locale.ROOT);
         String base = n.substring(n.lastIndexOf('/') + 1);
         if (n.startsWith(q) || base.startsWith(q)) {
            if (match != null) {
               return null;
            }

            match = f;
         }
      }

      return match;
   }

   /** Files whose name starts with the query (for "did you mean"). */
   public static List<String> suggestions(String query) {
      String q = query.toLowerCase(Locale.ROOT);
      List<String> out = new ArrayList<>();
      for (File f : list()) {
         String n = name(f);
         if (n.toLowerCase(Locale.ROOT).contains(q)) {
            out.add(n);
         }
      }

      return out;
   }

   /** Read a file on the loader thread. */
   public static CompletableFuture<BlockGrid> load(File f) {
      return CompletableFuture.supplyAsync(() -> {
         try {
            BlockGrid g = read(f);
            remember(f, g, null);
            return g;
         } catch (Exception e) {
            remember(f, null, e.getMessage());
            throw new RuntimeException(e.getMessage() == null ? e.toString() : e.getMessage(), e);
         }
      }, LOADER);
   }

   /** Run work on the loader thread (the one that reads and writes schematic files). */
   public static <T> CompletableFuture<T> submit(Supplier<T> work) {
      return CompletableFuture.supplyAsync(work, LOADER);
   }

   /** A file name made safe: letters, digits, '-', '_' and '.' only, at most 48 characters. */
   public static String safeName(String name) {
      String s = name.strip().replace(' ', '_').replaceAll("[^A-Za-z0-9_.-]+", "_");
      while (s.startsWith(".")) {
         s = s.substring(1);
      }

      if (s.length() > 48) {
         s = s.substring(0, 48);
      }

      return s.isEmpty() ? "design" : s;
   }

   /**
    * Write a design into the schematics folder as {@code .litematic} or {@code .schem} on the loader thread, never
    * over an existing file ("castle", "castle-2", ...). Completes with the file written.
    */
   public static CompletableFuture<File> save(BlockGrid grid, String name, boolean litematic) {
      return CompletableFuture.supplyAsync(() -> {
         try {
            File dir = dir().toFile();
            if (!dir.isDirectory() && !dir.mkdirs()) {
               throw new IOException("can't create the folder " + dir);
            }

            String base = safeName(name);
            String ext = litematic ? "litematic" : "schem";
            File f = new File(dir, base + "." + ext);
            for (int i = 2; f.exists(); i++) {
               f = new File(dir, base + "-" + i + "." + ext);
            }

            try (OutputStream out = new FileOutputStream(f)) {
               if (litematic) {
                  SchematicFormats.writeLitematic(grid, out, base, McStates.dataVersion());
               } else {
                  SchematicFormats.writeSponge(grid, out, base, McStates.dataVersion());
               }
            }

            remember(f, grid, null);
            return f;
         } catch (IOException e) {
            throw new UncheckedIOException(e.getMessage(), e);
         }
      }, LOADER);
   }

   /** Read a file now (any thread). */
   public static BlockGrid read(File f) throws java.io.IOException {
      try (InputStream in = new FileInputStream(f)) {
         return SchematicFormats.read(in, f.getName(), McStates::legacy);
      }
   }

   private static String key(File f) {
      return f.getAbsolutePath() + "|" + f.length() + "|" + f.lastModified();
   }

   private static synchronized void remember(File f, BlockGrid g, String error) {
      INFO.put(key(f), g == null ? new Info(0, 0, 0, 0, error == null ? "unknown error" : error) : new Info(g.width(), g.height(), g.length(), g.solidCount(), null));
      version++;
   }

   /** Size and block count if known (null until read; see {@link #scan}). */
   public static synchronized Info info(File f) {
      return INFO.get(key(f));
   }

   /** Changes whenever more file info is known. */
   public static int version() {
      return version;
   }

   /** Read every not-yet-known file in the background (to list sizes); done when all are known. */
   public static CompletableFuture<Void> scan() {
      List<File> todo = new ArrayList<>();
      for (File f : list()) {
         if (info(f) == null) {
            todo.add(f);
         }
      }

      return CompletableFuture.runAsync(() -> {
         for (File f : todo) {
            if (f.length() > LIST_LIMIT_BYTES) {
               remember(f, null, "over 24 MB, not read for the list");
               continue;
            }

            try {
               remember(f, read(f), null);
            } catch (Throwable e) {
               Debug.logInternal("schematic " + f + ": " + e);
               remember(f, null, e.getMessage() == null ? e.toString() : e.getMessage());
            }
         }
      }, LOADER);
   }
}

package adris.altoclef.ui.autopilot.layout;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Reads Minecraft's own font and item pictures (from the game jar on the test class path, or Loom's cache) for the mockups. */
final class MockAssets {
   private static ZipFile jar;
   private static boolean searched;

   private MockAssets() {
   }

   static byte[] read(String path) {
      try (InputStream in = MockAssets.class.getResourceAsStream("/" + path)) {
         if (in != null) {
            return in.readAllBytes();
         }
      } catch (IOException ignored) {
      }

      ZipFile z = jar();
      if (z == null) {
         return null;
      }

      ZipEntry e = z.getEntry(path);
      if (e == null) {
         return null;
      }

      try (InputStream in = z.getInputStream(e)) {
         return in.readAllBytes();
      } catch (IOException ex) {
         return null;
      }
   }

   private static synchronized ZipFile jar() {
      if (!searched) {
         searched = true;
         Path cache = Path.of(System.getProperty("user.dir"), ".gradle", "loom-cache", "minecraftMaven");
         if (Files.isDirectory(cache)) {
            try (Stream<Path> files = Files.walk(cache)) {
               Optional<Path> found = files.filter(p -> {
                  String n = p.getFileName().toString();
                  return n.startsWith("minecraft-merged") && n.endsWith(".jar") && !n.contains("sources");
               }).findFirst();
               if (found.isPresent()) {
                  jar = new ZipFile(new File(found.get().toString()));
               }
            } catch (IOException ignored) {
            }
         }
      }

      return jar;
   }
}

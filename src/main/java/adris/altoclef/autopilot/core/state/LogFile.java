package adris.altoclef.autopilot.core.state;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * {@code altoclef/autopilot.log}: one timestamped line per event, for finding out later what happened. Rotates to
 * {@code autopilot.log.1} past {@link #MAX_BYTES}. Never throws.
 */
public final class LogFile {
   public static final long MAX_BYTES = 1_000_000L;
   private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());
   private final File file;

   public LogFile(File file) {
      this.file = file;
   }

   public File file() {
      return this.file;
   }

   public synchronized void write(long time, String level, String text) {
      try {
         File parent = this.file.getAbsoluteFile().getParentFile();
         if (parent != null) {
            parent.mkdirs();
         }

         if (this.file.exists() && this.file.length() > MAX_BYTES) {
            Files.move(this.file.toPath(), new File(parent, this.file.getName() + ".1").toPath(), StandardCopyOption.REPLACE_EXISTING);
         }

         String line = FORMAT.format(Instant.ofEpochMilli(time)) + " [" + level + "] " + text.replace('\n', ' ') + System.lineSeparator();
         Files.writeString(this.file.toPath(), line, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
      } catch (IOException | RuntimeException ignored) {
         // Logging must never break the game.
      }
   }
}

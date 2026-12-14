package adris.altoclef.autopilot.core.state;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.function.Supplier;

/**
 * Reads and writes one JSON file. Writes go to a temp file that is then moved over the real one, so a crash or a
 * disconnect in the middle of a write never leaves half a file. A broken file is kept as {@code .broken} and a fresh
 * default is used, so a bad edit never stops the game.
 */
public final class JsonStore<T> {
   private static final ObjectMapper MAPPER = new ObjectMapper()
      .enable(SerializationFeature.INDENT_OUTPUT)
      .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
      .disable(SerializationFeature.FAIL_ON_EMPTY_BEANS);
   private final File file;
   private final Class<T> type;
   private final Supplier<T> fresh;
   private String lastError;

   public JsonStore(File file, Class<T> type, Supplier<T> fresh) {
      this.file = file;
      this.type = type;
      this.fresh = fresh;
   }

   public static ObjectMapper mapper() {
      return MAPPER;
   }

   public File file() {
      return this.file;
   }

   /** The last read/write problem, or null. */
   public String lastError() {
      return this.lastError;
   }

   public T load() {
      if (!this.file.exists()) {
         return this.fresh.get();
      }

      try {
         T value = MAPPER.readValue(this.file, this.type);
         this.lastError = null;
         return value == null ? this.fresh.get() : value;
      } catch (IOException | RuntimeException e) {
         this.lastError = "Could not read " + this.file.getName() + ": " + e.getMessage();
         try {
            Files.copy(this.file.toPath(), new File(this.file.getParentFile(), this.file.getName() + ".broken").toPath(),
               StandardCopyOption.REPLACE_EXISTING);
         } catch (IOException | RuntimeException ignored) {
         }

         return this.fresh.get();
      }
   }

   public boolean save(T value) {
      try {
         File parent = this.file.getAbsoluteFile().getParentFile();
         if (parent != null) {
            parent.mkdirs();
         }

         File tmp = new File(parent, this.file.getName() + ".tmp");
         MAPPER.writeValue(tmp, value);
         try {
            Files.move(tmp.toPath(), this.file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
         } catch (IOException e) {
            Files.move(tmp.toPath(), this.file.toPath(), StandardCopyOption.REPLACE_EXISTING);
         }

         this.lastError = null;
         return true;
      } catch (IOException | RuntimeException e) {
         this.lastError = "Could not write " + this.file.getName() + ": " + e.getMessage();
         return false;
      }
   }
}

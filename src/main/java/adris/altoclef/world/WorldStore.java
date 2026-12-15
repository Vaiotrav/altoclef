package adris.altoclef.world;

import java.io.File;
import java.util.List;
import java.util.Set;

/** A file that keeps data per world key (depot, projects, job journal, furnace bank, creeper farm). */
public interface WorldStore {
   /** "depot", "projects"... */
   String name();

   /** Files to back up before this store is changed by a link, migration or forget. */
   List<File> files();

   /** Keys that have data. */
   Set<String> keys();

   /** What the key holds here, for lists ("depot in overworld", "3 projects"), or null when nothing. */
   String summary(String key);

   /** Data that tells a world apart (depot, projects, bank, farm): a key with only a job journal entry is still "new". */
   default boolean counts() {
      return true;
   }

   /** Newest change time under the key (ms), 0 if unknown. */
   long lastChange(String key);

   /** Merge {@code from} into {@code to}; returns how many things moved (for messages). Never deletes. */
   int merge(String from, String to);

   /** Delete what the key holds here. */
   void forget(String key);
}

package adris.altoclef.ui.notify;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * One line of the activity history: when, how important, what. Created by {@link ActivityLog}; colour codes are
 * already stripped.
 *
 * <p>{@code title} is set for grouped messages (a command and its reply, "Done: @get furnace 1"); {@code text} may hold
 * several lines separated by '\n'. {@code details} holds a stack trace for errors. Repeats of the newest entry are
 * counted instead of added again.</p>
 */
public final class ActivityEntry {
   private final long id;
   private final Level level;
   private final String title;
   private final String text;
   private final String details;
   private final long firstTime;
   private volatile long lastTime;
   private volatile int count = 1;
   private volatile boolean toasted;

   ActivityEntry(long id, Level level, String title, String text, String details, long time) {
      this.id = id;
      this.level = level;
      this.title = title;
      this.text = text;
      this.details = details;
      this.firstTime = time;
      this.lastTime = time;
   }

   public long id() {
      return this.id;
   }

   public Level level() {
      return this.level;
   }

   /** Heading of a grouped entry ("@depot status", "Done: @get furnace 1"), or null. */
   public String title() {
      return this.title;
   }

   /** The message; may be several lines separated by '\n'. Never null. */
   public String text() {
      return this.text;
   }

   /** Stack trace or other long detail (errors), or null. */
   public String details() {
      return this.details;
   }

   /** When it first happened (epoch millis). */
   public long time() {
      return this.firstTime;
   }

   /** When it last happened (differs from {@link #time()} when it repeated). */
   public long lastTime() {
      return this.lastTime;
   }

   /** How many times in a row it happened. */
   public int count() {
      return this.count;
   }

   /** Whether it popped up as a toast. */
   public boolean toasted() {
      return this.toasted;
   }

   /** Title (if any) followed by the text, one string per line. */
   public List<String> lines() {
      if (this.title == null) {
         return Arrays.asList(this.text.split("\n", -1));
      }

      if (this.text.isEmpty()) {
         return List.of(this.title);
      }

      String[] body = this.text.split("\n", -1);
      String[] all = new String[body.length + 1];
      all[0] = this.title;
      System.arraycopy(body, 0, all, 1, body.length);
      return Arrays.asList(all);
   }

   /** The first line (title, or the text's first line). */
   public String headline() {
      return this.lines().get(0);
   }

   /** Everything on one line, for logs and searching. */
   public String flat() {
      String body = this.text.replace('\n', ' ');
      return this.title == null ? body : body.isEmpty() ? this.title : this.title + ": " + body;
   }

   /** Case-insensitive search over title, text and details. Blank matches everything. */
   public boolean matches(String query) {
      if (query == null || query.isBlank()) {
         return true;
      }

      String q = query.strip().toLowerCase(Locale.ROOT);
      return this.text.toLowerCase(Locale.ROOT).contains(q)
         || this.title != null && this.title.toLowerCase(Locale.ROOT).contains(q)
         || this.details != null && this.details.toLowerCase(Locale.ROOT).contains(q)
         || this.level.label.toLowerCase(Locale.ROOT).contains(q);
   }

   boolean sameMessage(Level level, String title, String text, String details) {
      return this.level == level && java.util.Objects.equals(this.title, title) && this.text.equals(text) && java.util.Objects.equals(this.details, details);
   }

   void repeat(long time) {
      this.count++;
      this.lastTime = time;
   }

   void markToasted() {
      this.toasted = true;
   }

   @Override
   public String toString() {
      return this.level + " " + this.flat() + (this.count > 1 ? " (x" + this.count + ")" : "");
   }
}

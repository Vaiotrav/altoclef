package adris.altoclef.ui.notify;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.LongSupplier;

/**
 * The activity history behind the H screen's Activity tab: the last {@value #CAPACITY} messages, newest first, with
 * time, level and text (colour codes stripped). Thread-safe; pure Java so it can be unit tested.
 *
 * <p>A message equal to the newest entry (same level, title, text and details) is counted on that entry instead of
 * added again, so a warning repeated every tick takes one line, not the whole history.</p>
 */
public final class ActivityLog {
   public static final int CAPACITY = 200;
   private final int capacity;
   private final LongSupplier clock;
   /** Oldest first. */
   private final ArrayDeque<ActivityEntry> entries = new ArrayDeque<>();
   private long nextId = 1;
   private int version;

   public ActivityLog() {
      this(CAPACITY, System::currentTimeMillis);
   }

   public ActivityLog(int capacity, LongSupplier clock) {
      if (capacity < 1) {
         throw new IllegalArgumentException("capacity must be at least 1");
      }

      this.capacity = capacity;
      this.clock = clock;
   }

   /** Remove Minecraft colour/format codes ("§a", "§l", ...) and a trailing lone '§'. Null becomes "". */
   public static String stripColors(String s) {
      if (s == null) {
         return "";
      }

      if (s.indexOf('§') < 0) {
         return s;
      }

      StringBuilder sb = new StringBuilder(s.length());
      for (int i = 0; i < s.length(); i++) {
         char c = s.charAt(i);
         if (c == '§') {
            i++;
         } else {
            sb.append(c);
         }
      }

      return sb.toString();
   }

   /** Strip colours, unify line ends, drop trailing spaces and blank lines at either end. */
   static String clean(String s) {
      String text = stripColors(s).replace("\r\n", "\n").replace('\r', '\n').replace('\t', ' ');
      String[] lines = text.split("\n", -1);
      int first = 0;
      int last = lines.length - 1;
      while (first <= last && lines[first].isBlank()) {
         first++;
      }

      while (last >= first && lines[last].isBlank()) {
         last--;
      }

      StringBuilder sb = new StringBuilder();
      for (int i = first; i <= last; i++) {
         if (sb.length() > 0) {
            sb.append('\n');
         }

         sb.append(lines[i].stripTrailing());
      }

      return sb.toString();
   }

   private static String cleanOrNull(String s) {
      if (s == null) {
         return null;
      }

      String c = clean(s);
      return c.isEmpty() ? null : c;
   }

   /** Add a message (or count a repeat of the newest one). Returns the entry it ended up in. */
   public ActivityEntry add(Level level, String text) {
      return this.add(level, null, text, null);
   }

   /**
    * Add a message (or count a repeat of the newest one). {@code title} groups several lines under a heading;
    * {@code details} is extra text such as a stack trace. Returns the entry it ended up in.
    */
   public synchronized ActivityEntry add(Level level, String title, String text, String details) {
      Level lvl = level == null ? Level.INFO : level;
      String t = cleanOrNull(title);
      String body = clean(text);
      String extra = cleanOrNull(details);
      if (t == null && body.isEmpty()) {
         body = "(empty message)";
      }

      long now = this.clock.getAsLong();
      ActivityEntry newest = this.entries.peekLast();
      if (newest != null && newest.sameMessage(lvl, t, body, extra)) {
         newest.repeat(now);
         this.version++;
         return newest;
      }

      ActivityEntry entry = new ActivityEntry(this.nextId++, lvl, t, body, extra, now);
      this.entries.addLast(entry);
      while (this.entries.size() > this.capacity) {
         this.entries.removeFirst();
      }

      this.version++;
      return entry;
   }

   /** Note that an entry popped up as a toast (the Activity tab marks it). */
   public synchronized void markToasted(ActivityEntry entry) {
      if (entry != null) {
         entry.markToasted();
         this.version++;
      }
   }

   /** Every entry, newest first. */
   public List<ActivityEntry> newestFirst() {
      return this.newestFirst(Level.DETAIL, null);
   }

   /** Entries of at least {@code minLevel}, newest first. */
   public List<ActivityEntry> newestFirst(Level minLevel) {
      return this.newestFirst(minLevel, null);
   }

   /** Entries of at least {@code minLevel} that match {@code query} (case-insensitive; blank = all), newest first. */
   public synchronized List<ActivityEntry> newestFirst(Level minLevel, String query) {
      Level min = minLevel == null ? Level.DETAIL : minLevel;
      List<ActivityEntry> out = new ArrayList<>(this.entries.size());
      Iterator<ActivityEntry> it = this.entries.descendingIterator();
      while (it.hasNext()) {
         ActivityEntry e = it.next();
         if (e.level().atLeast(min) && e.matches(query)) {
            out.add(e);
         }
      }

      return out;
   }

   public synchronized ActivityEntry newest() {
      return this.entries.peekLast();
   }

   public synchronized int size() {
      return this.entries.size();
   }

   /** Number of entries of exactly this level. */
   public synchronized int count(Level level) {
      int n = 0;
      for (ActivityEntry e : this.entries) {
         if (e.level() == level) {
            n++;
         }
      }

      return n;
   }

   /** Number of entries newer than {@code id} with at least {@code minLevel} (for "unseen" counts). */
   public synchronized int countNewerThan(long id, Level minLevel) {
      int n = 0;
      for (ActivityEntry e : this.entries) {
         if (e.id() > id && e.level().atLeast(minLevel)) {
            n++;
         }
      }

      return n;
   }

   public synchronized void clear() {
      if (!this.entries.isEmpty()) {
         this.entries.clear();
         this.version++;
      }
   }

   /** Bumped on every change (add, repeat, clear), so screens can refresh cheaply. */
   public synchronized int version() {
      return this.version;
   }

   public int capacity() {
      return this.capacity;
   }
}

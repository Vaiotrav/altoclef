package adris.altoclef.autopilot.core.state;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** One plain sentence in the Autopilot history ("Made iron tools.", "Skipped ... because ..."). */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class HistoryEntry {
   public enum Kind {
      /** Something started or changed. */
      INFO,
      /** Something got done. */
      GOOD,
      /** A problem, with the fix that is being tried. */
      WARN,
      /** A step was skipped or something failed. */
      BAD
   }

   public long time;
   public Kind kind = Kind.INFO;
   public String text;

   public HistoryEntry() {
   }

   public HistoryEntry(long time, Kind kind, String text) {
      this.time = time;
      this.kind = kind;
      this.text = text;
   }
}

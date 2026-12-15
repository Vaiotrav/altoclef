package adris.altoclef.commands;

import adris.altoclef.AltoClef;
import adris.altoclef.commandsystem.RawLineCommand;
import adris.altoclef.world.WorldKey;
import adris.altoclef.world.WorldKeys;
import adris.altoclef.world.WorldRegistry;
import java.util.List;
import java.util.Locale;

/**
 * {@code @world} / {@code @world list} / {@code @world link <key|#>} / {@code @world forget <key|#>}: which saved world
 * this is. AltoClef keys data by world (Realm id, server address, singleplayer name) and recognises a world by its depot;
 * these are the manual fallback.
 */
public class WorldCommand extends RawLineCommand {
   public WorldCommand() {
      super("world", "Saved worlds: @world (this one), @world list, @world link <key|number> (its depot and projects become this world's), "
         + "@world forget <key|number>", "list | link <key|number> | forget <key|number>");
   }

   private static String prefix(AltoClef mod) {
      return mod.getModSettings().getCommandPrefix();
   }

   @Override
   protected void callWords(AltoClef mod, List<String> words) {
      String action = words.isEmpty() ? "info" : words.get(0).toLowerCase(Locale.ROOT);
      String arg = words.size() > 1 ? String.join(" ", words.subList(1, words.size())) : "";
      switch (action) {
         case "list", "ls" -> list(mod);
         case "link", "merge", "adopt" -> link(mod, arg);
         case "forget", "delete", "unlink" -> forget(mod, arg);
         default -> info(mod);
      }

      this.done();
   }

   /** A key, or a number from @world list. */
   static String keyFor(String arg) {
      String a = arg.strip();
      if (a.startsWith("#")) {
         a = a.substring(1);
      }

      if (a.matches("\\d{1,3}")) {
         List<WorldRegistry.Entry> entries = WorldRegistry.get().entries();
         int i = Integer.parseInt(a) - 1;
         return i >= 0 && i < entries.size() ? entries.get(i).key() : null;
      }

      return a.isEmpty() ? null : a;
   }

   public static void info(AltoClef mod) {
      String k = WorldKey.current();
      WorldRegistry reg = WorldRegistry.get();
      String label = reg.label(k);
      mod.log("This world: " + (label != null ? label + " (" + k + ")" : WorldKeys.describe(k) + " (" + k + ")"));
      for (WorldRegistry.Entry e : reg.entries()) {
         if (e.current()) {
            mod.log("Saved here: " + (e.summary().isEmpty() ? "nothing yet" : e.summary()));
         } else if (k.equals(e.aliasOf())) {
            mod.log("Also known as " + e.key());
         }
      }

      mod.log(prefix(mod) + "world list shows every saved world; " + prefix(mod) + "world link <number> makes one of them this world.");
   }

   public static void list(AltoClef mod) {
      List<WorldRegistry.Entry> entries = WorldRegistry.get().entries();
      if (entries.isEmpty()) {
         mod.log("No saved worlds yet.");
         return;
      }

      mod.log(entries.size() + " saved world" + (entries.size() == 1 ? "" : "s") + " (" + prefix(mod) + "world link <number> / forget <number>):");
      int i = 1;
      for (WorldRegistry.Entry e : entries) {
         String text = i++ + ". " + e.key() + (e.current() ? " (this world)" : "");
         if (e.aliasOf() != null) {
            text += " -> same world as " + e.aliasOf() + (e.summary().isEmpty() ? "" : "; older leftovers: " + e.summary());
         } else {
            text += ": " + (e.summary().isEmpty() ? "nothing" : e.summary());
         }

         if (e.label() != null && !e.label().equals(WorldKeys.describe(e.key()))) {
            text += " [" + e.label() + "]";
         }

         mod.log(text);
      }
   }

   public static void link(AltoClef mod, String arg) {
      String from = keyFor(arg);
      String here = WorldKey.current();
      if (from == null) {
         mod.log("Say which saved world: " + prefix(mod) + "world link <number from " + prefix(mod) + "world list>");
         return;
      }

      if (WorldKeys.UNKNOWN.equals(here)) {
         mod.log("Join a world first.");
         return;
      }

      WorldRegistry reg = WorldRegistry.get();
      if (reg.resolve(from).equals(here)) {
         mod.log(from + " already is this world.");
         return;
      }

      WorldRegistry.LinkResult r = reg.link(from, here, "@world link");
      if (r == null) {
         mod.log("Could not link " + from + ".");
         return;
      }

      String text = WorldKeys.restoredText(r.count("depot"), r.count("projects"), r.any());
      mod.log("Linked " + r.from() + " to this world: " + (text == null ? "it had nothing to move (it is remembered as this world)." : text + ".")
         + " Backups: altoclef/*.bak-world-key.");
   }

   public static void forget(AltoClef mod, String arg) {
      String key = keyFor(arg);
      if (key == null) {
         mod.log("Say which saved world: " + prefix(mod) + "world forget <number from " + prefix(mod) + "world list>");
         return;
      }

      String result = WorldRegistry.get().forget(key);
      if (result == null) {
         mod.log("Nothing saved under " + key + ".");
      } else if (result.equals("unlinked")) {
         mod.log(key + " is no longer linked to another world (its data was already moved).");
      } else {
         mod.log("Forgot " + key + " (depot, projects and the rest; backups in altoclef/*.bak-world-key, design files stay on disk).");
      }
   }
}

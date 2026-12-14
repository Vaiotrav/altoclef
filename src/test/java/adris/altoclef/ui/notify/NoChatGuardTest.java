package adris.altoclef.ui.notify;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Guard for docs/NO-CHAT.md: AltoClef never writes to chat itself. Every message goes through the notifier
 * ({@code adris.altoclef.ui.notify}), which shows it in the H screen's Activity tab and, when it matters, as a toast.
 *
 * <p>Scans src/main/java (comments and string literals ignored) for calls that put text in chat or show vanilla toasts.
 * The notifier package is exempt. A line that really must send chat (the player speaking to the server: butler replies,
 * the deathCommand setting) carries a {@code // chat-ok: <reason>} comment.</p>
 */
class NoChatGuardTest {
   static final String MESSAGE = "Use the notifier (docs/NO-CHAT.md), not chat";
   private static final Path SOURCES = Paths.get("src/main/java");
   private static final String EXEMPT = "adris/altoclef/ui/notify/";
   private static final Pattern CHAT_OK = Pattern.compile("//\\s*chat-ok:\\s*\\S");
   static final Pattern[] FORBIDDEN = {
      // Chat output (vanilla 26.4 names).
      Pattern.compile("\\.handleSystemMessage\\s*\\("),
      Pattern.compile("\\.sendSystemMessage\\s*\\("),
      Pattern.compile("\\.displayClientMessage\\s*\\("),
      Pattern.compile("\\.addClientSystemMessage\\s*\\("),
      Pattern.compile("\\.addServerSystemMessage\\s*\\("),
      Pattern.compile("\\.addPlayerMessage\\s*\\("),
      Pattern.compile("\\.addMessage\\s*\\("),
      Pattern.compile("\\.showDebugChat\\s*\\("),
      Pattern.compile("\\.getChat\\s*\\(\\s*\\)"),
      Pattern.compile("\\.chatListener\\s*\\(\\s*\\)"),
      Pattern.compile("\\bChatComponent\\b"),
      // Sending chat or commands to the server (allowed only with a chat-ok reason).
      Pattern.compile("\\.sendChat(Message|Command)?\\s*\\("),
      Pattern.compile("\\.sendCommand\\s*\\("),
      // Baritone's and Fabric's chat helpers.
      Pattern.compile("\\blogDirect\\s*\\("),
      Pattern.compile("\\.sendFeedback\\s*\\("),
      Pattern.compile("\\.sendError\\s*\\("),
      // Vanilla toasts: use the notifier's compact toasts (at most 3, one style).
      Pattern.compile("\\bSystemToast\\b"),
      Pattern.compile("\\.addToast\\s*\\("),
   };

   @Test
   void nothingWritesToChatOutsideTheNotifier() throws IOException {
      List<String> offenders = new ArrayList<>();
      int[] files = {0};
      try (Stream<Path> paths = Files.walk(SOURCES)) {
         for (Path file : paths.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
            String rel = SOURCES.relativize(file).toString().replace('\\', '/');
            if (rel.startsWith(EXEMPT)) {
               continue;
            }

            files[0]++;
            offenders.addAll(violations(rel, Files.readString(file, StandardCharsets.UTF_8)));
         }
      }

      assertTrue(files[0] > 100, "scanned only " + files[0] + " files: is the working directory the project root?");
      if (!offenders.isEmpty()) {
         fail(MESSAGE + ":\n  " + String.join("\n  ", offenders));
      }
   }

   /** "file:line: code" for each forbidden call in {@code source}. */
   static List<String> violations(String file, String source) {
      List<String> out = new ArrayList<>();
      String[] raw = source.split("\n", -1);
      String[] code = stripCommentsAndStrings(source).split("\n", -1);
      for (int i = 0; i < code.length; i++) {
         if (i < raw.length && CHAT_OK.matcher(raw[i]).find()) {
            continue;
         }

         for (Pattern p : FORBIDDEN) {
            if (p.matcher(code[i]).find()) {
               out.add(file + ":" + (i + 1) + ": " + raw[i].strip());
               break;
            }
         }
      }

      return out;
   }

   /** Blank out comments, string/char literals and text blocks, keeping the line breaks (so line numbers stay right). */
   static String stripCommentsAndStrings(String s) {
      StringBuilder out = new StringBuilder(s.length());
      int i = 0;
      int n = s.length();
      while (i < n) {
         char c = s.charAt(i);
         char next = i + 1 < n ? s.charAt(i + 1) : '\0';
         if (c == '/' && next == '/') {
            while (i < n && s.charAt(i) != '\n') {
               i++;
            }
         } else if (c == '/' && next == '*') {
            i += 2;
            while (i < n && !(s.charAt(i) == '*' && i + 1 < n && s.charAt(i + 1) == '/')) {
               out.append(s.charAt(i) == '\n' ? '\n' : ' ');
               i++;
            }

            i += 2;
         } else if (c == '"' && s.startsWith("\"\"\"", i)) {
            out.append("\"\"");
            i += 3;
            while (i < n && !s.startsWith("\"\"\"", i)) {
               if (s.charAt(i) == '\\') {
                  i++;
               } else if (s.charAt(i) == '\n') {
                  out.append('\n');
               }

               i++;
            }

            i += 3;
         } else if (c == '"' || c == '\'') {
            out.append(c).append(c);
            i++;
            while (i < n && s.charAt(i) != c && s.charAt(i) != '\n') {
               if (s.charAt(i) == '\\') {
                  i++;
               }

               i++;
            }

            i++;
         } else {
            out.append(c);
            i++;
         }
      }

      return out.toString();
   }

   @Test
   void theGuardSeesRealCallsOnly() {
      String source = String.join("\n",
         "class A {",
         "  // mc.gui.chatListener().handleSystemMessage(text, false);",
         "  /* player.displayClientMessage(text, false); */",
         "  String s = \"getChat().addMessage(x)\";",
         "  String t = \"\"\"",
         "     .sendSystemMessage(",
         "     \"\"\";",
         "  void a() { mc.gui.chatListener().handleSystemMessage(text, false); }",
         "  void b() { player.connection.sendChat(\"hi\"); // chat-ok: the player's own words",
         "  void c() { this.sendChatInstant(msg); SystemToast.addOrUpdate(m, id, a, b); }",
         "  void d() { mc.gui.toastManager().addToast(t); baritone.logDirect(\"x\"); }",
         "  void e() { player.sendOverlayMessage(text); }",
         "}");
      List<String> found = violations("A.java", source);
      assertEquals(3, found.size(), String.join("\n", found));
      assertTrue(found.get(0).startsWith("A.java:8:"), found.get(0));
      assertTrue(found.get(1).startsWith("A.java:10:"), found.get(1));
      assertTrue(found.get(2).startsWith("A.java:11:"), found.get(2));
   }
}

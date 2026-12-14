# quiet-ui: decisions

Choices made without asking, with the reason for each. The pictures in this folder come from `QuietUiMockTest`.
That test draws with the game's own font and sprites and uses the same layout code as the game. They show GUI scales
2, 3, 4 and 6 (6 is what "Auto" picks on a 2560x1440 screen).

## Where messages go

1. **One router.** `Router` holds every rule about where a message goes. It is plain Java and unit-tested. `Notifier`
   connects it to Minecraft (toasts, chat, game log), and `Debug` forwards to `Notifier`. Other code changed only in
   small hooks marked `// quiet-ui`, so merges with the other branches stay easy.
2. **Six levels:** Detail (grey), Info (white), Done (green), Warning (orange), Needs you (yellow), Error (red).
3. **Toasts only for what matters now:**
   - the reply to a command you ran yourself (typed, H screen, J popup, `/altoclef`);
   - a task you started ending ("Done: @get furnace 1 / Finished in 20 s", "Stopped: ...", "Needs you: ...");
   - things the bot needs from you (unfinished job, depot full, missing goto target);
   - errors.
   Messages from tasks while they run are history only, warnings included, because a long job would otherwise
   flood the screen. What a task says as it ends (in the last 1.5 s, or in its finish step) becomes the detail of
   its "Done"/"Stopped" toast; otherwise the detail is how long it took.
4. **One reply per command.** Everything a command says while it runs becomes one history entry titled with the
   command, and one toast: the command, the first line, and "+N more" on the right. A command that starts a task
   toasts "Started", so you know it was accepted. Commands run by other commands, the queue or the idle command
   toast only when they warn or fail.
5. **Outcome window: 1.5 s.** When a task ends right after a toast about it (for example "Depot full (12 items
   left)" just before the store task gives up), that toast stands in for the end toast, so the same news does not
   toast twice. The end is still in the history.
6. **Errors:** a short toast reading "Something went wrong" / "See Activity on the H screen", with "x3" when it
   repeats. The full text and stack trace go to the Activity tab and `logs/latest.log`. The same error text toasts at
   most once a minute. Even with `chatMessages` on, chat gets only the one-line message, never the stack trace. An
   error inside a command you ran answers for that command: no "@cmd / Done" toast follows it.

## Toasts

7. **A custom compact toast on the vanilla toast manager.** It is 180x26 GUI pixels: a title line in the level colour,
   one grey detail line, an optional dim hint on the right, a colour bar on the left and a flat dark card. It slides
   and plays its sound like every vanilla toast, and fades with the slide.
   - It stays on screen 4 s (Info), 5 s (Done), 6 s (Warning) or 8 s (Needs you, Error), times Minecraft's
     "Notification Time" setting.
   - At most 3 AltoClef toasts show at once; a newer one pushes out the oldest.
   - A new message of a kind that is still showing (command, task, needs you, error, info) replaces its text and
     restarts its timer instead of stacking.
   - Each toast has a unique token, so the notifier can tell whether it is still on screen.
8. **Toasts hide when the Activity tab opens.** The whole history is on screen then, and toasts would cover it.
9. **The H key** opens the Commands tab when an unfinished job can be resumed, because the Resume banner is there.
   It opens the Activity tab after an error you have not seen, because the error toast says "See Activity on the H
   screen". Otherwise it opens the tab used last.
10. **The resume prompt** is a "Needs you" toast: "Unfinished job: <job>" / "Press H to resume", plus "or wait N s"
    when `autoResumeSeconds` is set. In another dimension it reads "Go to the Nether to resume it", and the Activity
    entry adds `@resume anyway` and `@resume dismiss`. An automatic resume shows an Info toast.
11. **Depot full** is an Info toast when `depotAutoExpand` adds a chest by itself. When it doesn't, it is a "Needs
    you" toast ("Run @depot expand 2").
12. **Hunt refusals from the J key** ("Won't hunt Alex") are Warning toasts.
13. **`/altoclef` with no command** answers with a toast ("Type a command after /altoclef"), not Brigadier's error
    in chat.

## Activity tab

14. **Name:** "Activity", shortened to "Log" on narrow screens. It is the fifth tab, after Generate.
15. **History:** the last 200 entries; the oldest are dropped. A message equal to the newest entry is counted on it
    ("(x3)") instead of added again. Colour codes are removed.
16. **Default filter: "No details".** Routine chatter (inventory refreshes, Baritone's path lines, "User Task Set")
    is one click away under **All**. The other filters are **Important** (warnings, needs you, errors) and **Errors**.
17. **Long entries** (more than 4 rows) show 3 rows and "+N more lines - click to show". Errors open to show up to 40
    stack lines. Right-click copies an entry with its stack trace. The search text and filter are kept until the
    game closes.
18. **Clear** empties the in-game history only; `logs/latest.log` keeps everything.
19. **Times** are shown as HH:mm:ss in the computer's time zone.
20. **Stack frames wrap after a `.` or `(`** near the end of a line, so "at" never ends up alone on a row. Plain
    words are never broken.

## Chat, game log, Baritone

21. **`chatMessages` (default `false`)** in `altoclef_settings.json` brings back the old chat lines: the `[Alto Clef]`
    prefix and colours, warnings, the one-line errors, Baritone's lines, the journal's clickable buttons and
    "Running @x". The toasts and the Activity tab stay on either way.
22. **Game log:** every entry also goes to `logs/latest.log` (logger "AltoClef"). A repeated message is logged at its
    1st, 10th, 100th... repeat. `logLevel: "NONE"` silences it. `Debug` no longer prints warnings and errors to the
    console itself; this copy does it.
23. **Baritone:** its `logger` and `toaster` settings point at the Activity tab. They are put back on every tick in
    case another mod replaces them. `chatDebug` and `logAsToast` are turned off at start. Baritone's desktop
    notifications (`desktopNotifications`, off by default) are OS notifications, not chat, and are left alone.
24. **The action bar is allowed.** Hunt and smelt progress lines are not chat and disappear by themselves.
25. **Outgoing chat stays:** butler replies to other players and the `deathCommand` setting send real chat. Those
    lines carry `// chat-ok: <reason>` for the guard test.
26. **Guard test:** `NoChatGuardTest` reads the Java sources (comments and strings skipped) for chat calls, Baritone's
    `logDirect`, `SystemToast` and `addToast` outside `ui/notify/`.
27. **The Projects tab's "Materials in chat" button** is now "List materials"; its list goes to the Activity tab.

## Build and mocks

28. **No new mixins.** It uses AltoClef's existing chat-send event, Baritone's settings and the vanilla toast manager.
29. **No build.gradle change.** The mocks are a JUnit test that writes to `build/quiet-ui-mocks`, copied here by
    hand. The test is skipped when Loom's Minecraft jar is not in the Gradle cache.
30. **Meteor Client is untouched**, and no keybind was added.

## What can still reach chat

- Butler replies and the `deathCommand` setting: the player speaking, on purpose.
- Everything listed in item 21, when `chatMessages` is `true`.
- Vanilla and other mods' messages: errors from other slash commands, server messages, Meteor Client's own lines.
- A Baritone line in the tick after another mod swaps Baritone's logger, before AltoClef puts it back.

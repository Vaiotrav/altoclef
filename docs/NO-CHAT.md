# No chat: AltoClef talks through the notifier

AltoClef never puts text in the chat. Every message goes through one place, `adris.altoclef.ui.notify.Notifier`. The
notifier keeps it in the **Activity** tab of the H screen and, when the player should see it now, shows a small toast
at the top right. Chat is left to the player and the server.

`NoChatGuardTest` fails with **"Use the notifier (docs/NO-CHAT.md), not chat"** when code outside
`adris/altoclef/ui/notify/` calls something that writes to chat or shows a vanilla toast.

## Toast or history only

| Shown as a toast (and kept in history)                         | History only (Activity tab)                                   |
| -------------------------------------------------------------- | ------------------------------------------------------------- |
| The reply to a command you ran: `@depot status` + first line, "+6 more" | Routine detail: "Refreshed inventory...", "Found better tool", "User Task Set", "Stopped" |
| A task you started ended: "Done: @get furnace 1 / Finished in 20 s", "Stopped: ...", "Needs you: ..." | Baritone's lines (path calculation, goals)                   |
| The bot needs something: "Unfinished job: @build house / Press H to resume", "Depot full", "Type a goto target first" | Messages from tasks while they run (progress, retries, warnings) |
| Errors: "Something went wrong / See Activity on the H screen" (the text and stack trace are in the Activity tab and `logs/latest.log`) | The rest of a long reply (the toast shows its first line) |

At most three AltoClef toasts are on screen at once. A new toast of the same kind replaces the text of the one showing.
Errors with the same text toast once a minute; repeats are counted in the history ("(x3)").

## Writing a message

| Call | Goes to |
| ---- | ------- |
| `Debug.logDetail(text)` | history, grey, hidden by the default filter ("No details") |
| `Debug.logMessage(text)`, `mod.log(text)` | history; inside a command it is part of the command's reply toast |
| `Debug.logWarning(text)`, `mod.logWarning(text)` | history (orange); inside a command it is part of the reply toast |
| `Debug.logError(text)`, `Debug.logError(text, throwable)` | error toast; full text and stack in the history and the game log |
| `Notifier.needsYou(title, detail)` | yellow toast: the player has to do something |
| `Notifier.toast(level, title, detail)` | a toast of that level |
| `Notifier.notice(level, text)` | a reply line inside a command; otherwise a toast (text split into title and detail) |

Inside a command (typed in chat, the H screen, the J popup or `/altoclef ...`), everything the command says is collected
into one reply: one history entry titled with the command, and one toast. Keep the first line short: it is what the toast
shows. Colour codes (`§a`) are removed.

## Allowed exceptions

- **Sending chat as the player** (butler whisper replies, the `deathCommand` setting, `PlayerVer.sendChat`): mark the
  line with `// chat-ok: <reason>`.
- **The action bar** (`player.sendOverlayMessage`, used for hunt and smelt progress) is not chat and is allowed.
- **`chatMessages: true`** in `altoclef/altoclef_settings.json` prints the old chat lines again, next to the toasts.
  The notifier does that (`Notifier.legacyChat`), so other code never needs to.

## Baritone

AltoClef points Baritone's `logger` and `toaster` settings at the notifier (`BaritoneOutput`), turns off `chatDebug`
and `logAsToast`, and puts them back every tick if anything replaces them. Baritone's lines land in the history as
details (red ones as warnings).

# Punto 0.7.1 handoff

## Current milestone

A distraction-free handwriting notebook for Supernote Nomad. One screen wide, vertical scroll only. Two fingers move the canvas. Diagonal drags cannot shift it sideways. Writing remains usable offline. The only assistant surface on the canvas is the black list button. It opens the current note's summary and checklist. Keep the canvas free of chat, answer overlays, calculator, tables and sharing controls.

| Handwritten mark | Intended result |
| --- | --- |
| Circle around a phrase | Highlight that phrase under Summary |
| Star beside an unfinished task | Put it first among open actions |
| Star beside a fact | Emphasize it without creating a task |
| Direct question | Show a short answer in Markdown only when supported |

Check off a task to move it below open actions. Tap its text or a highlight to revisit the source region. More opens Markdown or History for viewing, copying or saving. Existing question history and saved results from earlier versions stay local.

## Last verified

- The signed 0.7.1 APK, version code 15, installed in place on a Supernote Nomad. The installed SHA-256 matched the local artifact. The app launched and the firmware accepted the pen overlay requests.
- Legacy wide notes retain their stroke coordinates. Repeated Find ink jumps across occupied strips. The desktop checks passed for input filtering, vector erasing, undo and redo, scrolling, save and restore, corruption handling, crop coverage and update deadlines. Both packaged ARM libraries matched the host filter on 1,200 samples each.
- All four isolated device stages passed. They covered horizontal swipe rejection, diagonal drags with a fixed horizontal origin, pen gestures, deletion and restoration, a dense 10,000-stroke fixture, two separate notes, cropped off-screen ink, offline handling, automatic scheduling, marked items, priority, Markdown-only answers, archive behavior and checkbox persistence.
- Device tests used synthetic ink and simulated recognition replies. They do not establish handwriting accuracy, account-specific model availability or actual response time. The five-second pause precedes network processing.

## Next field test

1. In a disposable note, write “Enviar el presupuesto el viernes” and star it. Add an ordinary task, circle a short fact, and write a direct question. Wait for an update or open the list.
2. Check that the summary follows the handwritten language, the starred task sorts first, the circled fact appears once, and the question is answered only under More → Markdown.
3. Check off a task, edit another line, then verify the checkmark survives. Look for the previous document under More → History.
4. Try a second note, reconnect after offline writing, and erase a star. Verify that the two documents stay separate and the next successful scan reflects the change.

Record missed marks, incorrect task matches and elapsed time without including personal handwriting or credentials. If recognition is unreliable, inspect the image crop and prompt in ActionPages before adding controls.

## Continuing development

Start with [the engineering notes](NOTES.md) and [stroke format](FORMAT.md). Review the working tree and release tags before editing. Keep the package name and signing identity stable. The repository contains source only. Store private keys, device files, account data and signed build outputs outside Git. See [the user guide](README.md) for data sharing and recovery limits.

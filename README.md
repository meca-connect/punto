# Punto 0.7.1 · Handwriting for the Supernote Nomad

Punto is a handwriting app for the Supernote Nomad. It uses a Rust pen filter and a native Android interface. Write offline, or connect a ChatGPT plan to turn a note into a short summary and a checklist.

**Circle a phrase** to highlight it. **Star an action** to put it first. Tap the black list icon in the toolbar to see the results. Tap a highlight or an action to jump back to its part of the canvas.

## Getting started

Punto is an independent prototype. It keeps its own notebooks, separate from the built-in Supernote Notes app. [Build and install on Windows](NOTES.md#build). A build signed with a different key cannot update an existing installation. Keep the original signing key if you intend to ship updates.

Open the list icon and choose **Connect** for automatic summaries. Handwriting works without a login. A connected account uses your ChatGPT allowance. See [data and privacy](#data-and-privacy) before connecting.

## Canvas

Each new note is one screen wide. Write down the canvas and scroll vertically with two fingers. Punto remembers your position and uses a fixed scale. On older wide notes, use **Find ink** repeatedly to reach writing from earlier horizontal positions. The saved strokes keep their original coordinates.

## Controls

| Gesture or button | Result |
| --- | --- |
| Pen | Write with a pressure-sensitive fine tip. |
| Two fingers together | Scroll up or down. Diagonal drags move only vertically. Pinching leaves scale unchanged. |
| Miniature overview | Appears while scrolling. Gray marks show the ink in the note. The black outline follows your screen. Lift to hide it. |
| Eraser | Remove entire strokes you cross. Tap Pen to return. A reported eraser tip or held stylus button also works. |
| Quick one-finger rub | Move back, forward and back across the ink within 0.65 seconds. Lift to commit. A second finger cancels it. One Undo restores the entire pass. |
| Curved arrows | Undo and redo. Writing after Undo replaces the redo branch. |
| Note title | Open the gallery. Tap a thumbnail to open it or hold it to rename the note. |
| Crossed-out Wi-Fi | The radio is off, disconnected or internet access is unverified. Tap the icon to open Wi-Fi settings. |
| List icon or Gallery → Summary | Open this note’s summary and action items. |
| Gallery → Start | Jump back to the upper-left corner of the current note. |
| Gallery → Find ink | Jump to the last visible pen stroke in the current note, even if it is far from your position. |
| Gallery → Finger erase | Toggle rub erasing. It is on by default, with a guard during pen hover and for 300 ms after writing. |
| Trash can | Confirm the named note to move it to Trash. If it was your only note, a new blank one opens. |
| Gallery → Trash | Tap a thumbnail to restore and open it. Trash retains the original file. |
| Rectangle, dots, squares | Change the paper without modifying ink. |
| Plus | Start a new note using the current paper pattern. |
| Hold title for 0.65 seconds | Export a PNG of the visible area with Android's file picker, when available. |
| Hold pen for 0.65 seconds | Toggle the Nomad overlay if you see trails or double ink. Android drawing remains available. |

## One document per note

Punto updates after five seconds without edits while the app is open. The list icon opens the current note's summary and checkable actions. **Update** forces a fresh scan. You can ignore the panel and keep writing.

- Circle a short phrase or star a key fact to highlight it under the summary. A mark on its own creates no task.
- Star an unfinished commitment to prioritize it. Completed items move to the bottom. The app matches checkmarks using the task text or the supporting handwritten phrase.
- **More → Markdown** shows a plain-text snapshot with highlights, checkboxes and a Questions appendix when applicable. Answers appear only in Markdown. Copy it or save a .md file through the Android file picker.
- **More → History** holds earlier changed snapshots and previously saved results. **More → Pause this note** stops updates until you resume.
- The model interprets circles and stars visually. Marks remain editable ink. A scan can miss or misread a mark, number or deadline. Check important details against the original.

## Data and privacy

When connected, editing a note or requesting its summary can send cropped images of the note's entire active ink to OpenAI, including handwriting off screen. Long notes use multiple requests. Opening the gallery alone does not scan an entire library. Offline edits wait for connectivity. Leaving the app pauses updates. A request already submitted may still count. Do not connect if you need fully offline notes.

Punto uses [ChatGPT plan sign-in](https://developers.openai.com/siwc/token-sharing-open-source/sign-in) and [streamed Responses](https://developers.openai.com/siwc/token-sharing-open-source/models-and-inference) with storage disabled for the request. It selects an image-capable model offered to the account, preferring [GPT-6 Luna](https://developers.openai.com/api/docs/models/gpt-6-luna). Availability depends on the account. No API key is needed.

Ink, checkmarks and snapshot history stay in private app storage. Earlier versions may retain text after you erase its ink. Signing out preserves local data. The app uses Android Keystore to protect account credentials. Network and Wi-Fi permissions support sign-in, recognition and the offline indicator. There is no microphone, USB sharing service or desktop relay.

## Saving and recovery

Autosave queues completed strokes after 220 ms of inactivity and on pause or note change. Sudden shutdown can lose pending edits. If **SAVE !** appears, keep Punto open, check storage and tap the title to retry a failed write. An unreadable note stays protected. A signed update from this original project keeps app storage.

## Windows

* **Install on Nomad.cmd** checks the APK checksum and device model, then updates and opens Punto. Connect only the Nomad by USB and enable Sideloading in Settings. Use the original project with its signing key for updates.
* **Try on Windows.cmd** runs a disposable scratchpad. Drag to write, right-drag to erase, and use the wheel for vertical travel. Its tests use the same Rust input code and Java model. Closing discards the scratchpad.

See [the handoff](HANDOFF.md) for the current milestone and [engineering notes](NOTES.md) for source builds, device tests and limits. The source archive excludes the toolchain and local signing credentials.

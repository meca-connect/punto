# Hitch Scroll 0.8.13

A continuous dot-grid notebook for the Supernote Nomad. Write with the pen, smudge to erase, and scroll vertically with two fingers. Typed text works offline. Connecting a ChatGPT plan adds summaries, dates, tasks and question cards.

## First scroll

Tap **+**. Write in the title box or tap it with a finger to type a name. A written line such as **Title: Studio visit** or **Título: Visita al taller** names the scroll when recognized. Typed title lines work locally. A manual rename holds until an explicit title changes. A blank scroll starts with a number.

Tap the title in the toolbar for **Scrolls** and **Markdown**. The second tab collects active documents, newest scroll first. Tap a document to open its scroll. Archived and empty scrolls stay out of this view.

- Tap **Aa** in Markdown, History or Summary to choose a reading size from 100% to 200%. The setting is shared and remembered. The toolbar, pen strokes and exported text keep their original sizes.
- **Original ink** shows the pen layer below each Markdown document, even when a scroll contains only a sketch. Handwritten labels stay with the drawing. In Summary, tap **+ Original ink** to see it. These previews work offline.
- Tap the **magnifier** in either library tab. Type part of a title, typed note, transcript or summary to filter the library. Search ignores case and accents. The query follows you between tabs. Tap **×** to clear it. Handwriting becomes searchable when it has been transcribed.

## Controls

| Gesture or button | Result |
| --- | --- |
| Pen | Write with pressure. Hold the pen icon to switch the Nomad overlay on or off. |
| Eraser | Remove whole pen strokes. Tap the pen to return. |
| Quick one-finger rub | Reverse direction twice within 650 ms. Undo restores the entire pass. Disable under More. |
| Double-tap with a finger | Insert a text block. Write in the Supernote keyboard's handwriting pad or type, then tap Save. Tap existing text to edit or delete it. |
| Physical keyboard | Start typing to open a block. Ctrl+Enter saves it. Enter adds a line. |
| Two fingers | Move vertically at fixed scale. A single rectangle on the right shows your visible fraction and position. |
| Right rail | Tap above or below the thumb center for half a screen or drag for longer travel. The range follows the lowest active content with half a screen of breathing room. |
| Bottom-left bubble | See the number of insights. A dark bubble marks new evidence. Tap to read. |
| Moon or sun in Scrolls | Tap the Hitch mark or title to open the main menu. The moon switches to dark mode. The sun restores light mode. Your choice applies across scrolls. |
| Curved arrows | Undo and redo handwriting, erasures and text edits. A new edit replaces the redo branch. |
| Toolbar title | Tap the title or hitch. mark for the library or hold to export the visible ink as a PNG. Hold a scroll card in the library to rename or delete it. |
| Hold the magnifier | Jump to recent ink. Repeat to cycle through occupied strips of a legacy wide scroll. |
| Archive box | Tap to archive the current scroll or hold to delete. In Archive, hold a card to restore it. Tap its bottom-right × and confirm to permanently delete it. |
| Wi-Fi warning | Open network settings. |
| OpenAI mark in Scrolls | Connect or manage a ChatGPT account. Gray indicates no active sign-in. |

Hitch Scroll follows the device rotation setting. With rotation locked, the paper uses the system's fixed angle and the app stops listening to the sensor. With auto-rotate on, turn the Nomad to rotate the paper, rail, library and readers. The toolbar stays on its physical edge. The icons turn in place and the title and Hitch mark stay put. Lift the pen to finish a turn. When the tablet lies flat or tilts near a diagonal, the scroll keeps its last angle. The same dot grid and handwriting fit the new width.

Dark mode shows light ink on dark paper. It uses the Android pen renderer because the firmware overlay draws black. Returning to light mode restores your pen preference. The original strokes, recognition images, PNGs and PDFs keep their usual colors.

## Reading a scroll

Tap the list icon or bottom-left bubble for the summary. Saved results open offline. When connected, moving down the scroll starts a read on release, including half-screen taps on the rail. Otherwise edits trigger an update after five idle seconds while the app is open. Unchanged handwriting with a current transcript is skipped. The circular arrow forces another read. A play icon resumes paused updates. The three-dot **More** menu contains per-scroll pause, exports, History and account tools.

- You can also tap **+ Transcript** below the summary to read and select the handwritten text. A manual refresh or an automatic read after an edit includes transcription in the same request. To transcribe an older, unchanged scroll, tap the circular arrow once. Moving down an older scroll also requests its missing transcript. The app keeps the original ink.
- The transcript preserves the original language and line breaks. Look for uncertain words like **[viernes?]** and gaps like **[illegible]**. These are model estimates. Check important names, numbers and dates. Typed blocks are already saved as text.
- When letter shape or height is ambiguous, recognition favors sentence case. Names, deliberate capitals, acronyms, units and code retain their intended case where recognized. Tap refresh to reread an older scroll. Existing transcripts stay as saved until the next read.
- Draw a labeled flowchart with clear arrows. Recognized connections appear below the summary and in Markdown. The app draws boxes and connectors locally. Markdown exports include [Mermaid flowcharts](https://mermaid.js.org/syntax/flowchart.html). PDF keeps your original ink. Tap refresh once for sketches saved before this update.
- Check arrow direction and labels. A graph split across several images can lose connections. Cycles, wide graphs and cross-links can appear as rows of connected pairs.
- Current transcripts appear in Markdown and folder exports. History can retain earlier versions. A longer response can add latency and plan usage.
- Circle key words. Put a star beside an important fact or task. Tap a highlight, insight, date or task to return to the source region.
- The model looks for dates, deadlines and times in the writing. Ambiguous dates and relative expressions should stay as written. Nothing creates calendar events.
- Tap a question card to reveal its answer. Hold a question with a source location to jump back. The transcription and answer are included in Markdown.
- Draw a pen line through the middle of a task. On the next read, a recognized strike-through keeps the task and marks it complete in Markdown. An underline, circle or star alone leaves it open. Erase just the line to reopen it, or use the checkbox to correct recognition.
- Check off tasks locally. A refresh matches tasks by text or supporting words. Erasing invalidates the current generated document immediately. Previous History entries and undo records can retain older text.
- Check recognition, answers, dates and deadlines against the original. The model can get them wrong.

## Files

**More → Save scroll** creates three ordinary files in a folder you select. The editable [ink file](FORMAT.md) references the Markdown filename. The Markdown links to the ink and the portable PDF. Keep them together. **Share PDF** saves the PDF and opens Android sharing. Only the PDF is offered to the chosen app. **Markdown** and **History** open in a full-screen reader. The overlapping sheets copy the Markdown text and the down arrow saves it as a file.

Both **Save scroll** and the down arrow in **Markdown** embed the visible pen layer as PNG images in the saved Markdown. This includes handwriting as well as sketches. Some external readers block embedded data URLs. Use the PDF in those readers. History and clipboard copies stay text-only.

PDFs contain the title and active writing on portrait sheets. The editable file includes undo and redo records, including erased material. Permanent deletion in Archive removes the local files and document history. Exported copies remain where you saved them.

## Data and privacy

When connected, editing a scroll, scrolling down or requesting its summary can send cropped images of the scroll's entire active ink to OpenAI, including typed text and off-screen handwriting. Long scrolls use multiple requests. Opening the gallery alone does not scan an entire library. Offline edits wait for connectivity. Leaving the app pauses updates. A request already submitted may still count. Do not connect if you need fully offline notes.

Hitch Scroll uses [ChatGPT plan sign-in](https://developers.openai.com/siwc/token-sharing-open-source/sign-in) and [streamed Responses](https://developers.openai.com/siwc/token-sharing-open-source/models-and-inference) with storage disabled for the request. No API key is needed.

**Summary → More → Models** queries the current account's model list. You can also open Models from the ChatGPT account menu. Pick a model for each role and tap Save. Choices apply to the next read across that account’s scrolls. Tap Defaults then Save to reset.

| Role | Default | When used |
| --- | --- | --- |
| Router | gpt-6-luna | Reads each batch and decides whether another pass would help. |
| Visual | gpt-6.1-terra | Diagrams, tricky layouts or ambiguous writing. |
| Reasoning | gpt-6.3-astra | Multi-step problems or interacting constraints. |

Choose **Off** for both specialists for a single pass. Only one extra read per batch is possible. It sends the same images again and may use more plan allowance. An unavailable or failed specialist leaves the router’s answer in place. An unavailable router requires a new selection. The catalog can include models whose image support is unknown. Test new choices with a disposable scroll.

The summary footer shows the models contacted and total tokens when every request reports them. Those counts apply to that read. See [Maintenance](MAINTENANCE.md) for release verification and the weekly retirement check.

Ink, checkmarks and snapshot history stay in private app storage. Signing out preserves local data. The app uses Android Keystore to protect account credentials. Network and Wi-Fi permissions support sign-in, recognition and the offline indicator. There is no microphone, USB sharing service or desktop relay.

## Saving and recovery

Autosave queues completed strokes after 220 ms of inactivity and on pause or scroll change. Sudden shutdown can lose pending edits. If **SAVE !** appears, keep Hitch Scroll open, check storage and tap the title to retry a failed write. An unreadable scroll stays protected. A signed update from this original project keeps app storage.

## Windows

* **Install on Nomad.cmd** checks the APK checksum and device model, then updates and opens Hitch Scroll. Connect only the Nomad by USB and enable Sideloading in Settings. Use the original project with its signing key for updates.
* **Try on Windows.cmd** runs a disposable scratchpad. Drag to write, right-drag to erase, and use the wheel for vertical travel. Its tests use the same Rust input code and Java model. Closing discards the scratchpad.

See [the handoff](HANDOFF.md) for the current milestone and [engineering notes](NOTES.md) for source builds, device tests and limits. The source archive excludes the toolchain and local signing credentials.

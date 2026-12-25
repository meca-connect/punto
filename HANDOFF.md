# Hitch Scroll 0.8.13 handoff

## Current milestone

Models is available in the account menu and Summary → More. PlanLogin refreshes the signed-in catalog on open and caches it for up to an hour during reads. Version 5 replaces the old per-model availability flags. The three selections live in the encrypted account record. Missing routers block image submission. Specialist IDs can be disabled or replaced. Unknown IDs omit reasoning effort. No stored note needs migration.

Run python factory.py for isolated checks. See [Maintenance](MAINTENANCE.md) for CI, the weekly public retirement check and the model upgrade procedure. The device suite exercises picker persistence with a simulated account. Real model quality requires a separate test with shareable writing.

The Nomad handwriting keyboard was recognizing strokes without showing live ink. WetInk now masks the canvas with a replaceable display-sized exclusion on focus loss. If the eraser was active, it also clears the firmware mute after covering the canvas. Preserve this order. The keyboard sets its own writing area. The canvas reclaims its previous pen or eraser mode on focus return.

Live strokes were confirmed on the physical Nomad in the Spanish handwriting pad using the disposable editor build. Phase 1 checks the region commands, input connection, editor focus and tool restoration. When revisiting this code, also check the pad visually in Search and Rename. Firmware ink can be absent from Android screen captures.

Reading.size uses a shared local preference from 100% to 200% for Summary, History and both Markdown views. A fixed drawing width keeps diagrams within the portrait reader. The library magnifier filters active titles and current Markdown locally, folding case and accents. Hold it for the legacy ink jump.

Sketch replays all visible pen strokes in sparse bands. It keeps handwriting with drawings, excludes typed blocks and honors undo and erasure. The combined Markdown view checks older untranscribed scrolls on the thumbnail worker. Summary shows a collapsed Original ink section beside Transcript. Only explicit Markdown saves encode the ink. Keep autosave, clipboard, history and recognition inputs independent of PNG generation. External readers may block data URLs.

ReadingSmoke runs in phase 4 of the disposable device suite. It checks both themes, sparse sketch previews, PNG decoding, undo, redo, larger type and search across tabs. For hands-on checks, try a mixed writing and drawing session, rotate while reading, use the on-screen keyboard in both tabs and open a saved file in the target Markdown reader.

The app skips off-screen runs of strokes, narrows eraser checks to intersecting rows and repaints only affected ink. The rail invalidates only the changed thumb area. Same-session wake and downward scrolls skip verified handwriting until an edit, retry or manual update. Cold starts still verify tracked files. The 220 ms save timer, file formats and firmware pen behavior are unchanged.

Run `python tests/nomad.py --performance` for a disposable 10,000-stroke benchmark. It checks rendering equivalence and reports CPU timings separately from physical pen and display latency.

Notebook observes Android's ACCELEROMETER_ROTATION and USER_ROTATION while resumed. A fixed angle disables the app's sensor listener and supersedes any sensor turn pending at pen-up. The app only reads these settings. BarSmoke injects locked and automatic modes in the disposable test package. Check the installed build with the sensor service to verify listener registration separately.

All recognition routes share the same casing guidance for ambiguous handwriting. Preserve intentional mixed case and technical notation. The change affects new reads, with no bulk refresh or local rewriting of ink, typed blocks, or stored results. The device probe checks outgoing instructions on all three routes using a simulated service. Real handwriting accuracy still needs comparison on fresh user samples.

The writing area fills the space below the toolbar. Handwriting transcription lives in Summary and Markdown. The T control and separate transcript strip have been removed. Recognized diagrams also appear in Summary.

The selected router makes the routing decision in the initial full recognition response. Available specialists get the same images once. Diagram data uses indexed nodes and connections. Local drawing and Mermaid export use the same validated structure. The original pen strokes stay in the scroll and PDF. Existing scans keep their revision. Manually refresh an old drawing to recognize it.

The portrait window keeps the toolbar at a fixed physical edge. TurningBody rotates its contents and measures them at the new width. The writing toolbar is a separate view. The rail, paper and full-screen reader bodies turn with the device. Tests send synthetic physical pen and finger events at all four angles and compare their coordinates to rendered ink.

Tap the moon or sun beside Back in the Scrolls main menu to change the persisted display theme. Dark mode uses the Android pen while the firmware overlay is black. Test latency with a physical stylus. The iPad web mockup is separate from this Android project.

The canvas and reader screens share the same 124-unit top bar, HitchNote recorder mark, title metrics, icon positions and rule. Markdown and History use full-screen readers with copy and save icons. Tap the mark or scroll title for the library. The miniature map has been retired. The rail thumb tracks position and visible fraction. Downward releases move recognition ahead of the idle timer. Cancelled gestures and upward travel leave the deadline alone.

Pen strike-throughs on readable tasks count as completion when recognized. Underlines, circles and stars preserve open status. Manual checkbox overrides persist while the mark stays the same.

Handwriting transcription now travels with every recognition update. Expand Transcript below the summary, or read it in Markdown. Existing results retain their revision marker so installation alone does not trigger a library-wide rescan. Moving down, refreshing or editing brings an older scroll up to date when connected. Device tests cover synthetic Spanish transcription, uncertainty markers, overlapping lines, refresh and persistence. Accuracy on real handwriting still needs a field test.

In Archive, a short tap on the body leaves a scroll in place. Hold for 550 ms to restore or tap the bottom-right × to confirm permanent deletion. The main gallery offers rename and delete on hold. Markdown.java formats the combined tab, preview and History locally. Copy and Save keep the underlying Markdown. A fifth device stage verifies permanent deletion of disposable active and archived scrolls.

The Nomad prototype is now Hitch Scroll. Keep the package ID `mx.punto`, the existing local signing key and the original repository URL for updates. No user files or credentials belong in Git.

- Each new scroll gets a title box. Earlier scrolls open with their existing ink intact. A handwritten title needs recognition. A typed title works locally.
- The dot-grid canvas scrolls vertically. The right thumb follows active content. The bottom-left bubble shows the insight count. See [controls](README.md#controls).
- Text blocks use the same undo history as strokes. The eraser targets pen strokes. Tap text to edit or delete it. On-screen editing uses a dialog. Physical keyboard events start a new block.
- The Markdown tab combines current documents from active scrolls. Each scroll retains its own question cards, dates, summary, insights, actions and history. An erasure clears the current generated document until a fresh read. Older snapshots can still contain removed material.
- The default router is GPT-6 Luna with reasoning effort none. Terra gets low effort for visual problems, Astra medium for complex reasoning. The footer shows models contacted, fallback and combined tokens when available. Tests use a mock catalog and simulated replies. Live model availability, usage, routing quality and latency depend on the connected account and notes.
- [Version 3](FORMAT.md) writes a relative Markdown reference alongside the ink. Earlier formats upgrade on save. Old releases cannot read version 3. Keep all three files together after a folder export.

## Verification

The offline suite covers the native filter, linked and legacy storage, text replacements, navigation, erase and history. The packaged ARM comparison uses 1,200 inputs per ABI. The isolated Nomad test uses synthetic gestures, mock model responses and private disposable files. It exercises keyboard input, a sparse PDF opened by Android's renderer, rotation, Markdown, archive, dates, question cards and a 10,000-stroke fixture.

The mic probe received silence at both 16 and 48 kHz. The production app has no microphone permission. No microphone samples are saved. See [Nomad hardware review](https://ewritable.net/brands/ratta-supernote/tablets/supernote-a6-x2-nomad/).

## TODO

- Decide how a future brain receives a scroll. Options include a shared cloud folder or a HitchNote importer. Neither is implemented. Define ownership, conflict handling, versioning, access and deletion before introducing sync.
- Field-test handwriting recognition with intentionally shareable English and Spanish examples, including explicit titles, circled words, stars, questions and ambiguous dates. A mock cannot verify model accuracy or plan usage.
- Check the Android folder picker and sharing destinations with a disposable scroll. Test a real Bluetooth keyboard and the pen overlay during physical turns. Measure visible e-ink latency separately from CPU timings.

See [engineering notes](NOTES.md#building-and-testing-a-release) for the build, test, signing and update sequence.

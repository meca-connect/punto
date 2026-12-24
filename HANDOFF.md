# Hitch Scroll 0.8.6 handoff

## Current milestone

The T button shows a live strip under the writable canvas. A second tap restores the full writing area. Each scroll remembers the setting. Read updates share the Summary and Markdown document. Selecting text lets you copy it. The strip leaves unread insights alone.

Luna makes the routing decision in the initial full recognition response. Available specialists get the same images once. Diagram data uses indexed nodes and connections. Local drawing and Mermaid export use the same validated structure. The original pen strokes stay in the scroll and PDF. Existing scans keep their revision. Manually refresh an old drawing to recognize it.

The activity stays in portrait. A foreground orientation listener counter-rotates the tool icons in quarter turns. The title, logo, toolbar, rail and ink stay fixed. Device tests supply synthetic orientation readings and check the rendered pen, panel controls, fixed title and tap positions.

The canvas and reader screens share the same 124-unit top bar, HitchNote recorder mark, title metrics, icon positions and rule. Markdown and History use full-screen readers with copy and save icons. Tap the mark or scroll title for the library. The miniature map has been retired. The rail thumb tracks position and visible fraction. Downward releases move recognition ahead of the idle timer. Cancelled gestures and upward travel leave the deadline alone.

Pen strike-throughs on readable tasks count as completion when recognized. Underlines, circles and stars preserve open status. Manual checkbox overrides persist while the mark stays the same.

Handwriting transcription now travels with every recognition update. Expand Transcript below the summary, or read it in Markdown. Existing results retain their revision marker so installation alone does not trigger a library-wide rescan. Opening T, moving down, refreshing or editing brings an older scroll up to date when connected. Device tests cover synthetic Spanish transcription, uncertainty markers, overlapping lines, refresh and persistence. Accuracy on real handwriting still needs a field test.

In Archive, a short tap on the body leaves a scroll in place. Hold for 550 ms to restore or tap the bottom-right × to confirm permanent deletion. The main gallery offers rename and delete on hold. Markdown.java formats the combined tab, preview and History locally. Copy and Save keep the underlying Markdown. A fifth device stage verifies permanent deletion of disposable active and archived scrolls.

The Nomad prototype is now Hitch Scroll. Keep the package ID `mx.punto`, the existing local signing key and the original repository URL for updates. No user files or credentials belong in Git.

- Each new scroll gets a title box. Earlier scrolls open with their existing ink intact. A handwritten title needs recognition. A typed title works locally.
- The dot-grid canvas scrolls vertically. The right thumb follows active content. The bottom-left bubble shows the insight count. See [controls](README.md#controls).
- Text blocks use the same undo history as strokes. The eraser targets pen strokes. Tap text to edit or delete it. On-screen editing uses a dialog. Physical keyboard events start a new block.
- The Markdown tab combines current documents from active scrolls. Each scroll retains its own question cards, dates, summary, insights, actions and history. An erasure clears the current generated document until a fresh read. Older snapshots can still contain removed material.
- Recognition requires a visible GPT-6 Luna model. It uses reasoning effort none. Terra gets low effort for visual problems, Astra medium for complex reasoning. The footer shows models contacted, fallback and combined tokens when available. Tests use a mock catalog and simulated replies. Live model availability, usage, routing quality and latency depend on the connected account and notes.
- [Version 3](FORMAT.md) writes a relative Markdown reference alongside the ink. Earlier formats upgrade on save. Old releases cannot read version 3. Keep all three files together after a folder export.

## Verification

The offline suite covers the native filter, linked and legacy storage, text replacements, navigation, erase and history. The packaged ARM comparison uses 1,200 inputs per ABI. The isolated Nomad test uses synthetic gestures, mock model responses and private disposable files. It exercises keyboard input, a sparse PDF opened by Android's renderer, rotation, Markdown, archive, dates, question cards and a 10,000-stroke fixture.

The mic probe received silence at both 16 and 48 kHz. The production app has no microphone permission. No microphone samples are saved. See [Nomad hardware review](https://ewritable.net/brands/ratta-supernote/tablets/supernote-a6-x2-nomad/).

## TODO

- Decide how a future brain receives a scroll. Options include a shared cloud folder or a HitchNote importer. Neither is implemented. Define ownership, conflict handling, versioning, access and deletion before introducing sync.
- Field-test handwriting recognition with intentionally shareable English and Spanish examples, including explicit titles, circled words, stars, questions and ambiguous dates. A mock cannot verify model accuracy or plan usage.
- Check the Android folder picker and sharing destinations with a disposable scroll. Test a real Bluetooth keyboard and the pen overlay during physical turns. Measure visible e-ink latency separately from CPU timings.

See [engineering notes](NOTES.md#building-and-testing-a-release) for the build, test, signing and update sequence.

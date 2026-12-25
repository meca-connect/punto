# Hitch Scroll stroke format

The original Punto prototype created this binary format for its own vector ink. It is independent of Supernote .note, PDF and PNG. Android stores one private file named `sheet-<id>.pun` per scroll. The name comes from the earliest page-based prototype. See `src/Ink.java` for the codec and `src/ink.rs` for sample generation.

## Version 3

New saves use magic 50 55 4E 03. The layout follows version 2, with two extensions.

1. Right before the checksum, read an unsigned byte length followed by that many UTF-8 bytes naming a sibling Markdown file. No absolute paths, separators or control characters are allowed. The checksum covers the reference. The Markdown is separate, so checking a task can update it without rewriting the ink.
2. A history record starting with signed INT_MIN represents text. Read a signed 32-bit prior text index (−1 for insertion), two doubles for the top left, then three 32-bit integers for width, height and UTF-8 byte count followed by the text bytes. Apply a replacement by hiding the earlier block. A zero-count erase command can also hide text. Use the stored width for wrapping. The Android renderer uses 40 logical units with 8 extra units between lines.

A PDF is a derived rendering. It omits hidden records and empty intervening sheets. A folder export also adds relative links from the Markdown to the PDF and editable ink. Markdown, PDF and editable ink files are unencrypted.

From 0.8.11, explicitly saving the current Markdown or exporting a folder appends an Original ink section when pen strokes are present. Images use inline PNG data URLs with standard Base64 encoding. These are previews of visible strokes, including handwritten text. The private autosaved sidecar stays text-only. Hitch Scroll draws its previews from the editable ink. The binary format is unchanged.

## Version 2

Read all numbers big-endian. Integers are signed unless marked unsigned. Floating point values use IEEE 754.

| Field | Bytes | Meaning |
| --- | --- | --- |
| Magic | 4 | Hex 50 55 4E 02, ASCII PUN followed by a version byte |
| Paper | 4 | 0 plain, 1 dots, 2 squares |
| Cursor | 4 | Number of applied history records |
| Record count | 4 | Includes redo records after the cursor |
| History | variable | Records in creation order |
| Checksum | 4 | Unsigned CRC-32 of every preceding byte |

Each record starts with a signed 32-bit count N.

* **Positive N** stores a pen stroke. The next fields are X and Y origins (two 64-bit doubles), scale (32-bit float), and N unsigned 64-bit samples.
* **Negative N** stores a historical cut that clears pixels. It has the same layout with |N| samples.
* **Zero** stores one undoable vector erase. A 32-bit positive count precedes that many 32-bit zero-based indices of earlier pen strokes to hide. There is no coordinate frame for this record.

For a sample, bits 0–19 are local X in sixteenths of a unit, bits 20–39 are local Y in sixteenths, and bits 40–63 are diameter in eighths. Apply origin + local coordinate × scale on each axis. Multiply the diameter by scale. One unit maps to one pixel at a screen width of 1404 pixels. The origin sits at the top left of the writing area, below the toolbar, with Y increasing downwards. Current strokes use scale 1. Earlier strokes can have other scales.

Replay records up to the cursor. Collect the referenced hidden indices, then draw the remaining pen strokes and legacy cuts in order. A new edit discards the redo branch. Raw pressure, tilt and timestamps are absent. Width already includes pressure filtering.

Version 1 has magic 50 55 4E 01. It omits the two origins and scale (assume 0, 0, 1), and has no zero-count records. A subsequent save writes version 3. The reader accepts up to 200,000 records and 64,000,000 bytes per file.

## Outside the file

Android SharedPreferences named `notebook` hold the active ID (`page`), names (`name.<id>`), position (`cam.<id>.x` and `y` as double bits), recoverable deletion flags (`trash.<id>`), pen overlay choice and finger erase setting. The reader always opens at 1×. Moving to Archive retains the file on disk. Restoring removes the flag. A PNG export captures the visible region only. The checksum detects accidental damage and provides no encryption.

# Punto stroke format

Punto created this binary format for its own vector ink. It is independent of Supernote .note, PDF and PNG. Android stores one private file named `sheet-<id>.pun` per note. The name comes from the earliest page-based prototype. See `src/Ink.java` for the codec and `src/ink.rs` for sample generation.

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

Version 1 has magic 50 55 4E 01. It omits the two origins and scale (assume 0, 0, 1), and has no zero-count records. A subsequent save writes version 2. The reader accepts up to 200,000 records and 64,000,000 bytes per file.

## Outside the file

Android SharedPreferences named `notebook` hold the active ID (`page`), names (`name.<id>`), position (`cam.<id>.x` and `y` as double bits), recoverable deletion flags (`trash.<id>`), pen overlay choice and finger erase setting. The reader always opens at 1×. Moving to Trash retains the file on disk. Restoring removes the flag. A PNG export captures the visible region only. The checksum detects accidental damage and provides no encryption.

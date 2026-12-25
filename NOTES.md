# Hitch Scroll · implementation and review

## Build

This is a small standalone Android application (mx.punto, minimum API 26, target 35). Its Rust code has no dependencies. It uses platform Android views in Java, without Kotlin, Compose, Gradle or third-party networking dependencies. Building needs no access to a tablet.

From the project root on Windows x64, run `python build.py`. Local builds can use a tool cache under .tools. For a fresh clone, install Python, Git, Rust, a JDK, the Android SDK and Android platform-tools. Add adb and Python to PATH. The source archive can also be built on Windows x64 with Python 3.12, JDK 17, Android SDK Platform 35, Android build-tools 35.0.0, and a stable Rust MSVC toolchain. Set JAVA_HOME and ANDROID_HOME to the JDK and SDK directories. With rustup, run the following from PowerShell.

```powershell
rustup toolchain install stable-x86_64-pc-windows-msvc
rustup target add --toolchain stable-x86_64-pc-windows-msvc aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
$env:RUST_SYSROOT = (rustc +stable-x86_64-pc-windows-msvc --print sysroot)
python build.py
```

The driver builds one position-independent Rust object per ABI with rustc, then links with rust-lld. It uses D8, AAPT2, zipalign and apksigner from the Android SDK. It verifies the signature, alignment, entry point, exact three network permissions and presence of all JNI exports. The first build generates a local development key under .tools. Keep punto-local.p12 and signing.secret private and backed up together. A build signed with a fresh key cannot update a prior installation.

## Checks

- `python build.py --test` runs the desktop JNI and Java2D checks without producing an APK. The pressure filter, dot taps, stationary noise, exact endpoint, eraser transparency, legacy paper codes, history branching, note codec, individual byte corruption, truncation, 100,000 samples, and interactive desktop events are covered.
- `python tests/arm.py` runs 1,200 deterministic sample calls per ARM ABI from the signed APK in an instruction emulator and compares against the host library. Install unicorn 2.1.4 and pyelftools 0.33 if working outside this project. This checks native calculations and argument passing. It does not boot Android.
- dist/Punto-preview.png is a desktop rendering of the initial note. Android font metrics and panel shades may differ.

## Review map

New canvases start at (0, 0) and stay one screen wide. The writing area grows down to the coordinate limit. Older stroke frames remain intact, including redo history. Find ink jumps to the final visible stroke. Repeated use cycles through occupied strips on legacy notes. The writer uses version 3 for linked Markdown and text.

- src/ink.rs filters pressure and small movements without waiting for future samples. It encodes the final point with a local coordinate frame. See [FORMAT.md](FORMAT.md).
- src/Notebook.java handles stylus, hover, finger contact and lifecycle. Android receives a damage region after each batch of historical samples. src/AndroidPaper.java batches path segments on replay. The current manifest selects software rendering. src/InkTiles.java can limit bitmap uploads to changed tiles on hardware canvases.
- src/WetInk.java isolates a non-public firmware protocol. The adapter checks the model and service before requesting a pen overlay, disables it for erasing and releases it on focus loss. Firmware acceptance cannot prove visible ink or latency. Android rendering remains active. See [inkRead display notes](https://github.com/j-raghavan/inkread/blob/master/docs/EINK-LIMITS.md) and [Supernote protocol reference](https://github.com/j-raghavan/inkread/blob/master/app/src/main/java/dev/jraghavan/inkread/eink/SupernoteInk.kt).
- src/Scroll.java reads only the two vertical coordinates. It holds the horizontal origin fixed for the full gesture. During motion the view translates the cached screen. Newly exposed strokes are replayed on release, so strips can appear empty while dragging. src/Rub.java recognizes two direction reversals within 650 ms. src/Vector.java checks swept paths against visible stroke segments. One undo restores a whole pass.
- src/Margins.java draws the only scroll indicator. The thumb follows visible height divided by available height with a 24-unit minimum. A downward release schedules a read of the active scroll, subject to the usual pause, connectivity and revision checks. A missing transcript on a legacy result triggers a fresh read.
- src/Library.java renders saved views on a background thread. src/Store.java coalesces writes by note ID with AtomicFile. Opening a note and drawing a new viewport remain synchronous.

## Per-note summaries

- SummaryPanel shows a summary, highlights, insights, dates, actions and expandable question cards. The list icon opens it in one tap. More contains Markdown, history, account, usage, pause and Wi-Fi controls.
- PlanLogin handles [ChatGPT sign-in](https://developers.openai.com/siwc/token-sharing-open-source/sign-in), the browser callback, identity validation and the account-specific model catalog. PlanVault encrypts account records with Android Keystore. PlanHttp accepts only the OpenAI HTTPS endpoints, requires the completion event and bounds response size.
- ActionFeed tracks a note on first edit or when you request its first summary. A paused note is excluded. A note stays tied to its original registration. UpdateQueue tracks a five-second idle deadline per note. The worker reads a saved snapshot, skips unchanged ink and rejects outdated responses after a new edit. A manual Update forces a fresh scan. Unchanged notes can be checked locally again after resume.
- InkRegions covers occupied logical regions of 1404 × 1748 with overlap. ActionPages crops margins and renders active pen strokes and typed blocks onto white PNGs. The longest side is capped at 1360 pixels for recognition. Smaller crops, saved strokes and PDFs retain their original resolution. A request contains at most eight regions of one note. Each batch returns a transcript in the same model response as its summary. Adjacent overlapping batches drop exact duplicate boundary lines of at least 12 characters. The model handles overlap within each batch. Imperfect reads can still duplicate or omit words. A missing transcript field rejects the incomplete update. Long scrolls can have one summary paragraph per batch. Source links lead to a region. Location accuracy is limited by its size.
- Transcription is part of the summary document. The main menu owns the moon and sun control. The request queue keeps a forced read for an older scroll missing its transcript until a scan saves successfully or the scroll is paused, erased or removed. This retry flag lives in memory.
- The image model interprets marks. ActionPages validates region references, deduplicates matching items, and prioritizes starred open tasks ahead of ordinary and completed tasks. Question cards and Markdown share the same transcription and answer. JSON from the model is data and cannot trigger an action.
- The previous document is archived when a changed result replaces it. Checkboxes persist immediately and are carried forward by text or evidence matches. History, kept results and checkmarks are local. Erasure invalidates the current result even when paused. Other failed updates keep it. Older notes and saved answers remain accessible. App-private preference storage can grow with history.

## Building and testing a release

1. Run `python tests/offline.py` for the desktop suite and compilation of Android production and probe sources.
2. Run `python build.py` and `python tests/arm.py` to build, sign and test the packaged native libraries.
3. With a connected, awake, authorized Nomad, run `python tests/nomad.py`. This creates a temporary package with its own data, runs six stages using synthetic pen events and simulated model responses, then removes that package. The USB cable is used by Android development tools only.
4. Run `python package_source.py` to verify the source archive and check the production APK for test code or retired features.
5. Run `python install.py` to install the signed update over an existing installation or start a new one. The app package is mx.punto. Keep the original key. Never uninstall a user's notebook to resolve a signing mismatch.

See [the current handoff](HANDOFF.md) for the verification record, limits and next field test.

## Resources and compatibility

The OpenAI mark comes from [Simple Icons 13.0.0](https://github.com/simple-icons/simple-icons/blob/13.0.0/icons/openai.svg) and identifies the account control. The mark belongs to OpenAI. See [brand guidelines](https://openai.com/brand/). Hitch Scroll is an independent project.

The Android package, native library name, Git remote and build artifact filenames retain Punto for compatibility. The launcher label is Hitch Scroll. A release APK has three network permissions. A separate optional diagnostic in tests/mic.py creates a disposable microphone-only package and reports aggregate levels. It has no network access and stores no samples.

The launcher and all headers use the HitchNote recorder’s short vector wordmark. Paper.barFrame and Paper.barTitle draw the shared frame and title. PanelBar aligns native controls with the fixed writing header. The foreground accelerometer listener ignores flat readings and angles more than 32 degrees from a quarter turn. TurningBody swaps content dimensions for sideways orientations. The standard Android view transform maps drawing, pen history and multi-touch into one coordinate frame. The paper origin excludes the physical header. Each attached panel rotates its square icons. The title and wordmark keep their original coordinates. BarSmoke checks each full-screen header’s size, screen position, logo and rule against the writing canvas. The red period appears as gray on monochrome e-ink.

ScreenTheme applies a display filter when drawing the toolbar, paper and ink masks. Other views use theme colors. Dark mode detaches the black firmware preview without changing the persisted native pen preference. Avoid applying the display filter to file exports, recognition crops or the stored masks.

## Recognition cost

The model catalog is refreshed after this upgrade before a new request. Automatic updates compare active content revisions. Manual refresh rereads all occupied regions. A change still resends all occupied regions, which can add up on long scrolls. The title crop and transcription share the first request. PlanHttp reads usage from the completion event. ScrollReader totals input and output across both passes and every batch. A missing usage report leaves the token count hidden. Cancelled, failed and superseded reads may still consume plan usage.

The selected router returns the full document and one route for each batch. ModelPolicy maps keep, visual and reasoning to the selected roles. A route can trigger one specialist read of the same images. Availability comes from the signed-in catalog. A specialist cannot request another pass. A malformed specialist result leaves the router's response available. Pausing, editing, archiving or closing invalidates stale results.

Diagram validates up to 12 graphs per scroll, each with 24 labels and 40 connections. It generates Mermaid locally from escaped labels and numeric IDs. DiagramSpan renders the app’s own subset on Android without running scripts. A diagram spanning separate requests can be incomplete. Test with a small connected flowchart first.

## 0.8.12 keyboard handoff

The keyboard can still deliver recognized text when the firmware pen preview is muted. The 19999 sentinel used by the eraser can outlive the canvas. On detach, send a normal exclusion for the physical display and release any eraser mute with 18888. An ordinary region lets the keyboard replace the mask with its own bounds. If the display bounds or exclusion request fail, keep the safe mute fallback. Avoid hardcoding the keyboard height or drawing into the keyboard window.

## 0.8.10 performance checks

Run `python tests/nomad.py --performance` on an awake USB Nomad. Phase 7 generates 10,000 strokes of 20 points each in an isolated test package. It compares the bitmap after 12 small repaints to a full redraw. Each number below is the median of seven timed runs after two warmups, in milliseconds. Both builds used the same fixture on the same device. For the baseline, use the 0.8.10 test harness with the production source from 0064d3c.

| Operation | 0.8.9 run 1 | 0.8.9 run 2 | 0.8.10 run 1 | 0.8.10 run 2 |
| --- | ---: | ---: | ---: | ---: |
| Full viewport redraw | 87.700 | 87.617 | 88.533 | 87.902 |
| Twelve clipped repaints | 32.645 | 31.567 | 1.701 | 1.535 |
| Prepare eraser and check 120 segments | 13.031 | 13.308 | 0.924 | 0.937 |

These measurements cover app work on synthetic ink. They exclude e-ink refresh, physical stylus latency and battery endurance. Dense full redraw cost was essentially unchanged.

The renderer skips runs of 32 strokes using conservative vertical bounds. Undo and redo retain the bounds, while a new branch rebuilds the affected runs. Eraser candidates occupy 16 rows with bounds that extend to include tall strokes. The exact swept-segment test still determines every hit. Each renderer retains up to 16 typed layouts. Regular pen lifts avoid invalidating an unchanged scroll thumb.

During an activity's lifetime, completed revision checks let resume and downward navigation skip unchanged files. Edits, interrupted checks, missing transcripts and explicit refreshes still go through the update queue. No verification state is persisted. Automatic rotation uses the normal sensor rate and the listener stays disabled when locked.

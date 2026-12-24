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
- src/Overview.java draws a miniature of the note while scrolling. It fits active ink and a margin for travel in a cached 248 × 308 bitmap. A dark outline follows the viewport. Very small strokes become dots and long paths are simplified. The outline has a minimum size so it remains visible on large notes. The map is separate from saved ink and PNG exports.
- src/Library.java renders saved views on a background thread. src/Store.java coalesces writes by note ID with AtomicFile. Opening a note and drawing a new viewport remain synchronous.

## Per-note summaries

- SummaryPanel shows a summary, highlights, insights, dates, actions and expandable question cards. The list icon opens it in one tap. More contains Markdown, history, account, usage, pause and Wi-Fi controls.
- PlanLogin handles [ChatGPT sign-in](https://developers.openai.com/siwc/token-sharing-open-source/sign-in), the browser callback, identity validation and the account-specific model catalog. PlanVault encrypts account records with Android Keystore. PlanHttp accepts only the OpenAI HTTPS endpoints, requires the completion event and bounds response size.
- ActionFeed tracks a note on first edit or when you request its first summary. A paused note is excluded. A note stays tied to its original registration. UpdateQueue tracks a five-second idle deadline per note. The worker reads a saved snapshot, skips unchanged ink and rejects outdated responses after a new edit. A manual Update forces a fresh scan. Unchanged notes can be checked locally again after resume.
- InkRegions covers occupied logical regions of 1404 × 1748 with overlap. ActionPages crops margins and renders active pen strokes onto white PNGs at native resolution. A request contains at most eight regions of one note. Each batch returns a transcript in the same model response as its summary. Adjacent overlapping batches drop exact duplicate boundary lines of at least 12 characters. The model handles overlap within each batch. Imperfect reads can still duplicate or omit words. A missing transcript field rejects the incomplete update. Long scrolls can have one summary paragraph per batch. Source links lead to a region. Location accuracy is limited by its size.
- The image model interprets marks. ActionPages validates region references, deduplicates matching items, and prioritizes starred open tasks ahead of ordinary and completed tasks. Question cards and Markdown share the same transcription and answer. JSON from the model is data and cannot trigger an action.
- The previous document is archived when a changed result replaces it. Checkboxes persist immediately and are carried forward by text or evidence matches. History, kept results and checkmarks are local. Erasure invalidates the current result even when paused. Other failed updates keep it. Older notes and saved answers remain accessible. App-private preference storage can grow with history.

## Building and testing a release

1. Run `python tests/offline.py` for the desktop suite and compilation of Android production and probe sources.
2. Run `python build.py` and `python tests/arm.py` to build, sign and test the packaged native libraries.
3. With a connected, awake, authorized Nomad, run `python tests/nomad.py`. This creates a temporary package with its own data, runs five stages using synthetic pen events and simulated model responses, then removes that package. The USB cable is used by Android development tools only.
4. Run `python package_source.py` to verify the source archive and check the production APK for test code or retired features.
5. Run `python install.py` to install the signed update over an existing installation or start a new one. The app package is mx.punto. Keep the original key. Never uninstall a user's notebook to resolve a signing mismatch.

See [the current handoff](HANDOFF.md) for the verification record, limits and next field test.

## Resources and compatibility

The OpenAI mark comes from [Simple Icons 13.0.0](https://github.com/simple-icons/simple-icons/blob/13.0.0/icons/openai.svg) and identifies the account control. The mark belongs to OpenAI. See [brand guidelines](https://openai.com/brand/). Hitch Scroll is an independent project.

The Android package, native library name, Git remote and build artifact filenames retain Punto for compatibility. The launcher label is Hitch Scroll. A release APK has three network permissions. A separate optional diagnostic in tests/mic.py creates a disposable microphone-only package and reports aggregate levels. It has no network access and stores no samples.

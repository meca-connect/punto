"""Run the release checks in a clean workspace with disposable signing material."""
from pathlib import Path
import hashlib
import json
import os
import shutil
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parent


def sources():
    yield from map(Path, [
        "README.md", "HANDOFF.md", "NOTES.md", "FORMAT.md", "MAINTENANCE.md",
        "build.py", "AndroidManifest.xml", "Install on Nomad.cmd", "Try on Windows.cmd",
        "install.py", "package_source.py", "model_watch.py", "factory.py",
        ".gitignore", ".gitattributes", ".github/workflows/verify.yml",
    ])
    for directory in ("src", "res", "tests"):
        for entry in sorted((ROOT / directory).rglob("*")):
            if entry.is_file() and entry.suffix in {".java", ".xml", ".rs", ".py"}:
                yield entry.relative_to(ROOT)


def main():
    if not __debug__:
        sys.exit("Run without -O to keep all verification checks enabled.")
    import build
    env = os.environ.copy()
    env.update(JAVA_HOME=str(build.jdk), ANDROID_HOME=str(build.sdk), RUST_SYSROOT=str(build.rust),
               PYTHONPATH=str(build.tools / "emulation"), PYTHONUTF8="1")
    report = ROOT / "build" / "verification.json"
    report.unlink(missing_ok=True)
    digest = hashlib.sha256()
    with tempfile.TemporaryDirectory(prefix="hitch-") as temp:
        workspace = Path(temp)
        for path in sources():
            origin = ROOT / path
            if origin.resolve() != origin or not origin.is_file():
                sys.exit(f"Expected regular source file {path}")
            target = workspace / path
            target.parent.mkdir(exist_ok=True, parents=True)
            shutil.copyfile(origin, target)
            digest.update(path.as_posix().encode() + b"\0" + hashlib.sha256(target.read_bytes()).digest())

        def run(*args):
            subprocess.run([sys.executable, "-B", "-u", *args], cwd=workspace, env=env, check=True)

        run("-m", "unittest", "discover", "-s", "tests", "-p", "test_*.py")
        run("tests/offline.py")
        run("-c", "import build; build.apk()")
        run("tests/arm.py")
        run("package_source.py")
        apk = workspace / "dist/Punto.apk"
        with zipfile.ZipFile(apk) as z:
            dex = hashlib.sha256(z.read("classes.dex")).hexdigest()
        manifest = ET.parse(workspace / "AndroidManifest.xml").getroot()
        record = {
            "version": manifest.get("{http://schemas.android.com/apk/res/android}versionName"),
            "source_sha256": digest.hexdigest(), "dex_sha256": dex,
            "checks": ["maintenance", "host", "android-compile", "test-signature", "arm", "source-package"],
            "device_tested": False, "live_inference": False,
        }
    report.write_text(json.dumps(record, indent=2) + "\n", encoding="utf-8")
    print("PASS isolated verification", record["version"], record["source_sha256"])


if __name__ == "__main__":
    main()

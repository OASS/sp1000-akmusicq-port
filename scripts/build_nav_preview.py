"""Offline navigation prototype. Takes the private unsigned v2.25 build as input."""
import argparse
import hashlib
import os
from pathlib import Path
import subprocess
import tempfile
from zipfile import ZipFile

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("base", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--private-prefs", nargs=2, type=Path, metavar=("SMALI6", "APKTOOL"))
    parser.add_argument("--arm64-lib", type=Path, metavar="SO_FILE")
    args = parser.parse_args()
    with args.base.open("rb") as stream:
        if hashlib.file_digest(stream, "sha256").hexdigest() != (
            "5888a5036fce9b6b9d858f471d51054f255f9ea7f3d808b2b7b5bd3a3017e9f3"
        ):
            raise ValueError("Expected the original unsigned v2.25 input")
    sdk = Path(os.environ["ANDROID_HOME"])
    bt = sdk / "build-tools/35.0.0"
    jar = sdk / "platforms/android-35/android.jar"
    src = Path(__file__).parent / "navbar/com/iriver/ak/music/AkNavBar.java"
    with tempfile.TemporaryDirectory() as tmp, ZipFile(args.base) as base:
        work = Path(tmp)
        target = "classes7.dex"
        old = base.read(target)
        if b"AkNavBar;" not in old or b"overscan" not in old or int.from_bytes(old[96:100], "little") != 4:
            raise ValueError("Expected v2.25 navigation DEX")
        if any(n.upper().endswith((".RSA", ".SF", ".DSA")) for n in base.namelist()):
            raise ValueError("Use the unsigned build")
        subprocess.run([Path(os.environ["JAVA_HOME"]) / "bin/javac.exe", "--release", "8",
                        "-classpath", jar, "-d", work, src, *([Path(__file__).with_name("QueuePreferences.java")] if args.private_prefs else [])], check=True)
        subprocess.run([bt / "d8.bat", "--min-api", "23", "--lib", jar, "--output",
                        work, *sorted(work.rglob("*.class"))], check=True)
        dex = (work / "classes.dex").read_bytes()
        if not dex.startswith(b"dex\n035\0") or any(x in dex for x in
                (b"overscan", b"injectInputEvent", b"/system/bin/wm", b"Ljava/lang/Runtime;")):
            raise ValueError("Unexpected navigation DEX")
        changes = {target: dex}
        if args.private_prefs:
            from queue_prefs import assemble
            changes["classes6.dex"] = assemble(work, *args.private_prefs, base.read("classes6.dex"))
        extra = {}
        if args.arm64_lib:
            extra[f"lib/arm64-v8a/{args.arm64_lib.name}"] = args.arm64_lib.read_bytes()
        raw = work / "raw.apk"
        with ZipFile(raw, "w") as out:
            for item in base.infolist():
                out.writestr(item, changes[item.filename] if item.filename in changes else base.read(item))
            for name, data in extra.items():
                out.writestr(name, data)
        subprocess.run([bt / "zipalign.exe", "4", raw, args.output], check=True)
        subprocess.run([bt / "zipalign.exe", "-c", "4", args.output], check=True)
    with ZipFile(args.base) as base, ZipFile(args.output) as new:
        expected_names = base.namelist() + list(extra.keys())
        if new.namelist() != expected_names or new.testzip() or new.read(target) != dex:
            raise ValueError("Invalid archive")
        changed = [n for n in base.namelist() if new.read(n) != base.read(n)]
        if set(changed) != set(changes) or any(new.read(k) != v for k, v in changes.items()) or any(new.read(k) != v for k, v in extra.items()):
            raise ValueError(changed)
        print("Verified unsigned APK. Changed entries", changed, "Added entries", list(extra.keys()))

if __name__ == "__main__":
    main()

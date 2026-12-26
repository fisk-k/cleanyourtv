#!/usr/bin/env python3
"""Gets a version of MyGlass ready to publish, for the TVs that have the updates add-on.

    python3 addons/updates/release.py 3.8.1 --note en "The volume, in glass" --note es "El volumen, de cristal"

It builds the launcher and its add-ons (or takes what is built, with --built), checks that one key has signed them all and
that whatever changed since the last version published has a higher versionCode, and leaves in work/release/VERSION/ the
APKs and myglass.txt, which is what the TVs read. Publish those files as they are in a GitHub release of the repository
that addons/updates/app/build.gradle names (RELEASES). It uploads nothing by itself.

Keep the key safe (the debug key of the computer that builds, ~/.android/debug.keystore): a TV takes no version that is
signed with another one.
"""
import argparse
import hashlib
import os
import re
import shutil
import subprocess
import sys
import urllib.error
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
# Where each one is built, and the name its APK is published under.
PARTS = {"launcher": "MyGlass.apk", "addons/floating-clock-standby": "FloatingClock.apk", "addons/home-feed": "HomeFeed.apk",
         "addons/add-wallpapers": "AddWallpapers.apk", "addons/updates": "Updates.apk"}
VERSION = re.compile(r"[0-9]+(\.[0-9]+)+")


def releases():
    """The one address the add-on asks, out of its build.gradle."""
    text = (ROOT / "addons/updates/app/build.gradle").read_text(encoding="utf-8")
    return re.search(r"'RELEASES', '\"(https://[^\"]+/)\"'", text)[1]


def tool(name):
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if not sdk:
        sys.exit("Set ANDROID_HOME to the Android SDK.")
    found = sorted(p for p in Path(sdk, "build-tools").glob("*/*") if p.stem == name and p.suffix in ("", ".exe", ".bat"))
    if not found:
        sys.exit(f"No {name} in {sdk}/build-tools.")
    return str(found[-1])


def run(*command, cwd=ROOT):
    # Java says its things in the computer's own language and encoding.
    return subprocess.run([str(c) for c in command], cwd=str(cwd), check=True, stdout=subprocess.PIPE).stdout.decode("utf-8", "replace")


def build(folder):
    wrapper = ROOT / folder / ("gradlew.bat" if os.name == "nt" else "gradlew")
    print(f"Building {folder}", flush=True)
    run(wrapper, "-q", "assembleRelease", cwd=ROOT / folder)


def about(apk):
    """Its package, its versionCode and the SHA-256 of the certificate it is signed with."""
    badging = run(tool("aapt2"), "dump", "badging", apk)
    if "application-debuggable" in badging:
        sys.exit(f"{apk} is a debug build.")
    name = re.search(r"^package: name='([^']+)' versionCode='([0-9]+)'", badging)
    certificates = re.findall(r"certificate SHA-256 digest: ([0-9a-f]{64})", run(tool("apksigner"), "verify", "--print-certs", apk))
    if len(set(certificates)) != 1:
        sys.exit(f"{apk} is signed by {len(set(certificates))} keys, not one.")
    return name[1], int(name[2]), certificates[0]


def last_published(address):
    """{package: (code, hash)} of the latest version; empty before the first."""
    try:
        with urllib.request.urlopen(urllib.request.Request(address + "myglass.txt", headers={"User-Agent": "MyGlassUpdates/1.0"}), timeout=20) as answer:
            text = answer.read().decode("utf-8")
    except urllib.error.HTTPError as error:
        if error.code == 404:
            return {}
        raise
    return parts_of(text)


def parts_of(text):
    return {m[1]: (int(m[2]), m[3]) for m in re.finditer(r"^app (\S+) (\d+) \S+ \d+ ([0-9a-f]{64})$", text, re.M)}


def clashes(now, before):
    """What a TV with the last version would never take: a lower number, or another APK under the same one."""
    out = []
    for app, (code, digest) in now.items():
        had = before.get(app)
        if had and (code < had[0] or code == had[0] and digest != had[1]):
            out.append(f"{app} has changed: raise its versionCode over {had[0]}")
    return out


def text_of(version, signer, notes, parts):
    lines = [f"version {version}", f"signer {signer}"]
    lines += [f"note {language} {' '.join(words.split())}" for language, words in notes]
    lines += [f"app {app} {code} {file} {size} {digest}" for app, code, file, size, digest in parts]
    return "\n".join(lines) + "\n"


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    parser.add_argument("version")
    parser.add_argument("--note", nargs=2, action="append", default=[], metavar=("LANGUAGE", "WORDS"), help="what is new; once for each line")
    parser.add_argument("--built", action="store_true", help="take the APKs that are already built")
    parser.add_argument("--first", action="store_true", help="do not look at what was published last")
    args = parser.parse_args()
    if not VERSION.fullmatch(args.version):
        parser.error("a version is numbers and dots, as 3.8.1")
    if not any(language == "en" for language, _ in args.note):
        parser.error('say what is new in English too: --note en "..."')
    out = ROOT / "work/release" / args.version
    shutil.rmtree(out, ignore_errors=True)
    out.mkdir(parents=True)
    signers, parts = set(), []
    for folder, file in PARTS.items():
        if not args.built:
            build(folder)
        apk = next((ROOT / folder / "app/build/outputs/apk/release").glob("*.apk"))
        app, code, signer = about(apk)
        signers.add(signer)
        data = apk.read_bytes()
        (out / file).write_bytes(data)
        parts.append((app, code, file, len(data), hashlib.sha256(data).hexdigest()))
    if len(signers) != 1:
        sys.exit("They are not all signed with the same key.")
    wrong = [] if args.first else clashes({p[0]: (p[1], p[4]) for p in parts}, last_published(releases()))
    if wrong:
        sys.exit("\n".join(wrong))
    text = text_of(args.version, signers.pop(), args.note, parts)
    (out / "myglass.txt").write_bytes(text.encode("utf-8"))
    print(text + f"\nReady in {out}\nPublish every file in it as a release tagged v{args.version}-myglass, marked as the latest.")


if __name__ == "__main__":
    main()

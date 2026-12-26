# MyGlass updates

Brings MyGlass and its add-ons up to date from the TV itself, without a computer. It looks for a new version once a day,
says what is new in it, and hands it to Android, which asks before it puts each app in. It has no icon and runs nothing in
the background: the launcher asks it while Home is on screen.

![The updates screen on a TV: a new version, what is new in it, Install and Not now](screenshot.jpg)

Where it shows:

- **New version**, beside Home's settings button, with `status_icons`.
- **Update to 3.8.1**, the first row of the quick panel's own group, with `cool_glass`.
- **Look for a new version** in **Launcher settings, General**, at any time.

**Not now** keeps it quiet about that version for a week.

## What it takes, and what it does not

- Only the files of the latest release at the one address in [`app/build.gradle`](app/build.gradle) (`RELEASES`).
- Only APKs signed with the key that the launcher on the TV is signed with, whose SHA-256 is the published one, and newer
  than what is there. It checks all of that before it asks Android, and Android checks the signature again. Whoever got hold
  of the release page could still put nothing on a TV without the key.
- Only what the TV already has: it never adds an app.

A launcher that you built yourself is signed with your own computer's key, so the published versions do not go over it, and
the add-on says so. To have your own, change `RELEASES` to your repository and publish there with the tool below.

## Install

It needs a launcher built from this repository with `cool_glass`, on the same computer. Build it like the launcher
(JDK 17, Android SDK 34):

```sh
cd addons/updates
./gradlew assembleRelease        # gradlew.bat assembleRelease in a Windows Command Prompt
adb -s <tv ip>:5555 install -r app/build/outputs/apk/release/app-release.apk
```

The first time it installs something, Android opens **Install unknown apps**: switch on **MyGlass updates** there, once, and
come back. To remove it: `adb -s <tv ip>:5555 uninstall io.github.fiskk.updates`.

## Permissions

| Permission | Why |
|---|---|
| `INTERNET` | To read what the latest version is and fetch its APKs, from GitHub and nowhere else. |
| `REQUEST_INSTALL_PACKAGES` | To hand them to Android's installer, which asks each time. |

What goes out: a request for one small text a day at most, and for the APKs when you press Install. Requests say
`MyGlassUpdates/1.0` and not the TV's model. No telemetry.

## Publishing a version

[`release.py`](release.py) builds the launcher and its add-ons, checks that one key has signed them all and that whatever
changed has a higher `versionCode`, and leaves the APKs with `myglass.txt`, the text the TVs read, in `work/release/`:

```sh
python3 addons/updates/release.py 3.8.1 --note en "The volume, in glass" --note es "El volumen, de cristal"
```

Publish those files as they are in a GitHub release marked as the latest. The key is the debug key of the computer that
builds (`~/.android/debug.keystore`): keep a copy of it somewhere safe, because a TV takes no version signed with another.

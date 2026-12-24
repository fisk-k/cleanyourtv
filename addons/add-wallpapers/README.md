# Add wallpapers

Puts your own photos on the TV from a phone. In **Launcher settings, Wallpaper**, the plus opens this screen with a QR
code; the phone's camera opens the page behind it, you choose the photos, frame them and send them, and they show up on
the TV as they arrive. OK keeps them, and they join the launcher's wallpapers and its rotation.

![The code on the TV, with six photos already there and a button that keeps them. The address in the picture is an example](screenshot.jpg)

## On the phone

- There is nothing to install: it is a page, and any current browser should do. So far it has been tried in Chromium, at
  the size of a phone and of a computer. A computer opens it with the address on the TV, under the steps.
- **Fill** covers the screen and a slider chooses which part is seen; **Whole** keeps an upright photo entire, over its
  own colours blurred. A name is optional.
- The browser scales each photo to the size of the TV's screen before it leaves, so a 12-megapixel photo arrives as a
  few hundred kilobytes and the TV never has to open the big one. It warns about photos too small to look sharp.

## Install

It needs a launcher built from this repository with the plus on its Wallpaper page (`ADD_PICTURES`, in
[docs/launcher.md](../../docs/launcher.md#adding-wallpapers)). Build it like the launcher (JDK 17, Android SDK 34) and
install it; it has no icon of its own on Home.

```sh
cd addons/add-wallpapers
./gradlew assembleRelease        # gradlew.bat assembleRelease in a Windows Command Prompt
adb -s <tv ip>:5555 install -r app/build/outputs/apk/release/app-release.apk
```

To remove it: `adb -s <tv ip>:5555 uninstall io.github.fiskk.addwallpapers`. The photos it added stay in the launcher.

## Permissions

| Permission | Why |
|---|---|
| `INTERNET` | Android asks for it to listen on the home network, which is all this app does with it. It opens no connection of its own. |

## What it does on the network

While the screen with the code is open, and only then, it answers at the TV's own address on port 8765 (another one if
that is taken). Every address starts with a random code of six characters that is new each time, and any other gets a
404. The page loads nothing from the internet. It is plain HTTP, so someone already on your Wi-Fi who can watch its
traffic could see a photo go by.

It takes JPEG pictures of up to 10 MB, 50 at a time. If the remote's Home button closes the screen before OK, they wait
in the app's cache and are there the next time. Once the launcher has them, that copy is deleted.

## If the phone cannot open the page

- It has to be on the TV's own network. A guest Wi-Fi usually cannot reach the TV, and neither can mobile data.
- A VPN on the phone, or a router with client isolation, gets in the way too.

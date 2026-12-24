# MyGlass

An unofficial fork of [CleanYourTV](https://github.com/Gathin23/cleanyourtv)'s launcher for Android TV, with
liquid-glass menus and motion on every screen. It is not affiliated with CleanYourTV, Apple or any TV brand.

<img src="docs/myglass/home.jpg" width="800" alt="Home over a rainy neon street: greeting, clock and date at the top left, memory line and gear at the top right, the focused app's name in large letters, and four apps in a translucent dock">

[What it adds](#what-it-adds) ·
[Liquid glass](#liquid-glass) ·
[Home](#home) ·
[Tile menu](#tile-menu-and-moving-apps) ·
[Quick settings panel](#quick-settings-panel) ·
[App library](#app-library) ·
[Launcher settings](#launcher-settings) ·
[Wallpapers](#wallpapers) ·
[Your own photos](#your-own-photos) ·
[Floating clock](#floating-clock) ·
[Motion values](#motion-values) ·
[Theme keys](#theme-keys) ·
[Tested on](#tested-on) ·
[Permissions](#permissions) ·
[Build and install](#build-and-install)

The animations on this page were recorded on the TV at half its resolution and 25 frames a second. On the screen itself
Home moves at 58 to 60.

## What it adds

| | CleanYourTV 3.3 | MyGlass |
|---|---|---|
| Menus and panels | Translucent boxes, without blur | Glass that shows the screen behind it blurred and bends it at the rim |
| Focus in menus and lists | Each row lights up on its own | One highlight that flows from row to row and from value to value |
| Home below the dock | The clock and the header stay on screen | They fade out and only the apps are left |
| Moving an app | Tiles jump to their new place; the hint goes away after a few seconds | Tiles slide to make room; the hint stays until you finish |
| Quick settings panel | Five rows: TV settings, Display, Network, Apps, Launcher settings | Those, plus the screensaver, the Wi-Fi signal, the TV's inputs, a sleep timer, accessibility and Bluetooth |
| Sleep timer | An [add-on](addons/sleep-timer/) with its own tile | A button in the panel |
| App library | One row that scrolls sideways | Rows of six, with a tick on every app that is already on Home |
| Launcher settings | One page | Four pages over the wallpaper, with every value in view |
| Wallpaper, from the TV | Choosing a picture stops the rotation | Thumbnails, and the interval, the order, the names and the darkening of the rotation |
| Your own photos | Copied into a theme's folder and pushed from a computer | Sent from a phone, and deleted on the TV |
| Clock when Home is idle | Set in the theme's file | Set on the TV too, and floating over Home's pictures with the add-on |

The launcher gains 19 classes and no library: the glass and the motion are plain Java over the two AndroidX libraries
CleanYourTV already uses, RecyclerView and DynamicAnimation.

## Liquid glass

<img src="docs/myglass/panel.jpg" width="800" alt="The quick settings panel open over Home. The neon street behind it shows through blurred, and its edge catches a thin line of light">

A pane is made in three steps:

1. As a menu opens, the launcher copies what is on the screen into a picture of 160x90 pixels and blurs it once. The
   colours come out a little richer, and white is held down to about two thirds so that text stays readable over it.
2. A lens is worked out pixel by pixel, at a third of the pane's size and away from the main thread. The middle is
   tinted for the text. In the last 17 dp before the edge the picture is bent outwards and gets clearer, as through a
   rounded rim that catches light from the top left and passes it on to the opposite corner.
3. Until the lens is ready the pane is a nearly opaque tint, and then the glass fades in over 200 ms.

After that a pane is one texture and one thin line. Nothing is blurred while anything moves, which a small TV's GPU
could not keep up with.

The dock is clearer than the rest. It has no blur, so the wallpaper and the light of the focused app show through it.

## Home

<img src="docs/myglass/dock.gif" width="640" alt="Focus moving along the dock and back: each tile grows and glows in its app's colour while the large name above slides to the next one">

As focus moves along the dock:

- The tile grows by 12%. Its artwork grows 6% more inside it and lags behind the direction focus came from, which gives
  the tile some depth.
- A glow in the app's own colour lights the wallpaper around the tile and shows through the dock, travelling with focus.
- The old name leaves ahead of the move and the new one follows it in.
- When focus stays for 260 ms, a band of light crosses the tile.
- The wallpaper is 8% larger than the screen and leans away from the side you move to.

| Going down and back up | Below the dock |
|---|---|
| <img src="docs/myglass/rows.gif" width="370" alt="Focus going down from the dock: the clock, the greeting and the memory line fade out, and come back on the way up"> | <img src="docs/myglass/rows.jpg" width="370" alt="Home over Saturn with focus on Disney+: only apps on the screen, no clock and no header"> |

Below the dock the clock, the greeting, the date, the memory line and the gear fade out. The rows rest whole at the top
of the screen, so no tile is left cut in half there, and the wallpaper follows them up by a tenth of the distance.

An app opens out of its own tile. OK no longer waits for the tile's animation to end, and pressing Home
right after Down goes back to the dock.

## Tile menu and moving apps

| Hold OK on an app | The menu in detail |
|---|---|
| <img src="docs/myglass/menu.gif" width="370" alt="The menu of the Crunchyroll tile unfolding, with a highlight that flows down its rows"> | <img src="docs/myglass/menu.jpg" width="370" alt="The menu of the Crunchyroll tile: Replace with another app, Move, Remove from Home, App info"> |

In the dock the menu offers **Replace with another app**, **Move**, **Remove from Home** and **App info**. On the rows
below, **Add to dock** takes the place of the first. The entries come from CleanYourTV; here each has an icon, and the
menu unfolds out of the side it hangs from.

| Moving Disney+ | The hint while you edit |
|---|---|
| <img src="docs/myglass/move.gif" width="370" alt="Disney+ carried along its row while Downloader and Netflix slide out of its way"> | <img src="docs/myglass/move.jpg" width="370" alt="Edit mode: a glass hint at the top right reads OK picks up an app, arrows move it, Back places it. Back again to finish"> |

## Quick settings panel

| The panel | The TV's inputs inside it |
|---|---|
| <img src="docs/myglass/panel.gif" width="370" alt="The panel sliding in from the right, focus moving over its buttons, and the panel leaving"> | <img src="docs/myglass/inputs.gif" width="370" alt="The Inputs button turning the panel into a list with HDMI 1, HDMI 2 and Composite, and back"> |

The gear on Home opens it. So do the remote buttons in `settings_key_keycodes`, over any app, while the launcher's key
helper is on.

| Button | What it does |
|---|---|
| Gear | Opens the TV's settings |
| Screensaver | Opens the clock |
| Wi-Fi | Says Strong, Fair or Weak, in green, amber or red, or else Connected, Ethernet or Offline. It is read only while the panel is open. OK opens the Wi-Fi settings |
| Inputs | Lists the TV's inputs in the panel itself: HDMI 1, HDMI 2 and Composite on the TV in the recording. Back returns to the buttons |
| Sleep timer | Each OK goes to the next time: 15, 30, 60, 90 or 120 minutes, then off. The button shows the minutes left, a message warns one minute before, and the TV turns off. Turning the TV off yourself cancels it. Needs Android 9 and the key helper |
| Accessibility | Opens the accessibility settings |
| Bluetooth | Opens the Bluetooth settings, or the pairing screen on TVs that have only that |
| Display, Apps | Open the TV's picture settings and its list of apps |
| Launcher settings | Opens the pages described [below](#launcher-settings) |

## App library

| Moving through it | In detail |
|---|---|
| <img src="docs/myglass/library.gif" width="370" alt="The app library opening over Home, with a highlight that flows between apps"> | <img src="docs/myglass/library.jpg" width="370" alt="The app library: 13 apps in rows of six, with a tick on those that are on Home"> |

The **App library** button under the rows lists every app the TV can open, six to a row, with their number at the top
right. A tick marks the ones on Home. OK adds an app to Home or takes it off, and the line under the title says which of
the two it will be. Holding OK offers **Open**, **Add to Home** or **Remove from Home**, and **App info**.

## Launcher settings

<img src="docs/myglass/settings.gif" width="640" alt="Focus moving through the Wallpaper, Home, Clock and General pages, each sliding in as it is chosen">

| Wallpaper | Home |
|---|---|
| <img src="docs/myglass/settings.jpg" width="370" alt="Wallpaper page: thumbnails with the plus and the bin above them, automatic rotation, random order, picture names and darkening"> | <img src="docs/myglass/settings-home.jpg" width="370" alt="Home page: apps per row, rows below the dock, greeting, memory and storage"> |

| Clock | General |
|---|---|
| <img src="docs/myglass/settings-clock.jpg" width="370" alt="Clock page: time format, idle time, Back opens the clock, floating clock and clock pictures"> | <img src="docs/myglass/settings-general.jpg" width="370" alt="General page: animations, advanced effects, default home, TV system settings and Follow theme"> |

| Page | Option | Values |
|---|---|---|
| Wallpaper | Picture | The theme's pictures and your own as thumbnails, with the name of the focused one above them, or None |
| | Automatic rotation | Off, 5, 15 or 30 minutes, 1, 3 or 24 hours |
| | Random order | On or off |
| | Picture names | On or off |
| | Darken wallpaper | 0, 15, 30, 45 or 60% |
| | Add wallpapers | The plus over the thumbnails: [your own photos](#your-own-photos), with that add-on installed |
| | Delete wallpapers | The bin beside it: OK marks pictures, and the bin again deletes them |
| Home | Apps per row | 4 to 7 |
| | Rows below dock | 0 to 3 rows kept in view under the dock |
| | Greeting | On or off |
| | Memory and storage | On or off |
| Clock | Time format | System, 12-hour or 24-hour |
| | Show the clock when Home is idle for | Off, 2, 4, 10 or 30 minutes |
| | Back opens the clock | On or off |
| | Floating clock | On or off, with that add-on installed |
| | Clock pictures | On or off |
| General | Animations | On or off |
| | Advanced effects | On or off |
| | Choose default home, TV system settings | Open Android's own screens |
| | Follow theme (reset on-TV choices) | Clears everything chosen on these pages. Your own photos stay |

A choice made here wins over the theme's file until you press **Follow theme** or push a theme again.

## Wallpapers

<img src="docs/myglass/wallpaper.gif" width="640" alt="Choosing three pictures in a row on the Wallpaper page: Eclipse fades into Dunas, and Dunas into Neón">

The theme brings 22 pictures and changes them every 15 minutes, in random order. On Home one fades into the next in 1.5
seconds.

<img src="docs/myglass/pictures.jpg" width="800" alt="The 22 pictures of the theme: twelve generated landscapes in the first two rows, ten photographs of the Earth from orbit in the last two">

The first twelve were made with ChatGPT: Fiordo, Vía Láctea, Eclipse, Saturno, Dunas and Bosque in the first row, and
Costa, Neón, Tren, Mar, Observatorio and Vidrio in the second. The other ten are NASA photographs from orbit. Titles and
licences are in [themes/myglass/CREDITS.md](themes/myglass/CREDITS.md).

## Your own photos

The plus on the Wallpaper page opens a QR code. The phone's camera opens the page behind it, where you choose the
photos, frame them and send them, and each one shows up on the TV as it arrives. OK keeps them: they join the theme's
pictures on Home, in the rotation and behind the clock.

| On the phone | On the TV |
|---|---|
| <img src="docs/myglass/add-phone.jpg" width="250" alt="The page on the phone: a photo that fills the screen, with a slider to place it, an upright one kept whole over its own blurred colours, and the button that sends both"> | <img src="docs/myglass/add.gif" width="480" alt="The code on the TV: the steps get their ticks and three photos arrive one after another, beside the button that keeps them. The address is an example"><br><br><img src="docs/myglass/delete.gif" width="480" alt="Two photos marked on the Wallpaper page and deleted with the bin: the rest of the row closes up"> |

- A phone's photo has eight times the pixels of this TV's screen, or more. The browser scales it down before sending it,
  so a few hundred kilobytes travel and the TV opens nothing bigger. It warns about photos too small to look sharp.
- An upright photo can fill the screen, with a slider for the part that is seen, or stay whole over its own colours,
  blurred.
- To delete, the bin beside the plus lets OK mark as many pictures as you like, and the bin again deletes them. Holding
  OK on a picture starts there too. Back leaves them all.
- Added photos have a folder of their own, so pushing a theme again leaves them where they are.

The code and the page are an add-on, [addons/add-wallpapers](addons/add-wallpapers/), and the launcher still has no
network permission. The TV serves the page itself, on your own network and only while that screen is open. Without the
add-on there is no plus, but the bin is still there.

## Floating clock

| Running | In detail |
|---|---|
| <img src="docs/myglass/clock.gif" width="370" alt="The floating clock over Saturn: the digits bob and tilt slowly while the last digit of the seconds streams upwards"> | <img src="docs/myglass/clock.jpg" width="370" alt="The floating clock over Saturn at 5:18 PM"> |

The clock over the pictures is an add-on of its own, [addons/floating-clock-standby](addons/floating-clock-standby/);
without it Home shows its built-in clock. With this theme it opens when Home has been idle for 4 minutes, with Back on
Home, or from the panel's **Screensaver**, and any button on the remote closes it.

Each digit floats and tilts on its own, and only the last digit of the seconds runs. The whole clock drifts slowly around
the centre against burn-in. It uses the picture that is on Home, darkened by 30%, and Home's 12- or 24-hour format, and
it draws about 30 times a second.

## Motion values

| What moves | How |
|---|---|
| Highlight in menus and lists | Two springs without bounce: stiffness 2200 for the edge that leads, 700 for the one that follows |
| Focused tile | Spring of stiffness 360 on the way up, 300 on the way back |
| Artwork inside the tile | Spring of stiffness 110, damping 0.72 |
| Band of light | 950 ms |
| App's name | 170 ms out, 520 ms in |
| Header, below the dock | 170 ms out, 620 ms in |
| Tiles that make room | Spring of stiffness 320, damping 0.76 |
| Tile menu | 420 ms, from 86% of its size |
| Quick settings panel | 560 ms in, its rows 36 ms apart, and 210 ms out |
| App library | 520 ms, its apps 26 ms apart |

`reduced_motion` in the theme stops all of it. On the TV, **Animations** in General does the same, except for the
wallpaper's fade.

## Theme keys

The quick settings panel and Launcher settings look like this with any theme. The rest needs `cool_glass`, and the clock
over the pictures needs `floating_clock`; both are off by default. All the other keys in
[themes/myglass/config.json](themes/myglass/config.json) come from CleanYourTV and are described in
[themes/README.md](themes/README.md).

## Tested on

Challenger 2K Smart TV (KTC, MediaTek mt5867, 1 GB), Google TV 14, build UKN7.260716.013, at 1280x720. Measured frame
by frame, Home moves at 58 to 60 frames a second there and the menus at 54 to 60. No other TV has been tried. The page
that sends photos has been tried in Chromium, at the size of a phone and of a computer.

The launcher's 337 unit tests pass and lint reports no errors. The APK is about 650 KB. The new labels are in English and
Spanish; with the TV in another language they show in English.

## Permissions

On top of the launcher it starts from: `BLUETOOTH_CONNECT`, asked for when you open Bluetooth pairing from the panel,
and a permission of its own that only lets the Floating Clock add-on, signed with the same key, read the wallpapers.
No `INTERNET` permission and no analytics.

The Add wallpapers add-on does ask for `INTERNET`: Android requires it to answer the phone on your own network, which is
all it does.

The key helper is an accessibility service that CleanYourTV already had. It is off unless you turn it on.

## Build and install

JDK 17 and Android SDK platform 34 with build-tools 34, as for CleanYourTV. From a clone of this branch:

```bash
python3 -m venv tools/venv && tools/venv/bin/pip install -r tools/requirements.txt
TV_HOST=<tv ip> launcher/build-and-install.sh
TV_HOST=<tv ip> tools/theme.sh themes/myglass
```

On Windows, `launcher/build-and-install.ps1` and `tools/theme.ps1` do the same. The
[Floating Clock](addons/floating-clock-standby/) and [Add wallpapers](addons/add-wallpapers/) add-ons have their own steps.

The sleep timer and the remote's settings button also need the launcher's key helper. Turn it on in a second run of the
installer, with `HOME_KEY_SERVICE=1` (`-HomeKeyService` on Windows), once the TV has restarted and come back to the new
Home with ADB still working. A JVC set with a CVTE board hung on its boot animation after both were done before one
restart ([#741](https://github.com/Gathin23/cleanyourtv/discussions/741)).

This fork starts from launcher 3.3, so Android will not install it over a newer CleanYourTV launcher. Bring the stock
launcher back first ([docs/restore.md](docs/restore.md)) and remove the newer one.

## Credits

Built on CleanYourTV at [8672e68e](https://github.com/Gathin23/cleanyourtv/commit/8672e68e) (3 November 2026), under its
[MIT licence](LICENSE). The Floating Clock add-on is adapted from the one by
[@shirui-liu](https://github.com/shirui-liu). The pictures and their licences are in
[themes/myglass/CREDITS.md](themes/myglass/CREDITS.md).

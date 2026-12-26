# MyGlass

An unofficial fork of [CleanYourTV](https://github.com/Gathin23/cleanyourtv)'s launcher for Android TV, with
liquid-glass menus and motion on every screen. It is not affiliated with CleanYourTV, Apple or any TV brand.

<img src="docs/myglass/home.jpg" width="800" alt="Home over a rainy neon street: greeting, clock and date at the top left, memory line and gear at the top right, the focused app's name in large letters, and four apps in a translucent dock">

[What it adds](#what-it-adds) ·
[Liquid glass](#liquid-glass) ·
[Home](#home) ·
[Beside the app's name](#beside-the-apps-name) ·
[Tile menu](#tile-menu-and-moving-apps) ·
[Quick settings panel](#quick-settings-panel) ·
[Volume](#volume) ·
[App library](#app-library) ·
[Launcher settings](#launcher-settings) ·
[Wallpapers](#wallpapers) ·
[Your own photos](#your-own-photos) ·
[Floating clock](#floating-clock) ·
[A phone as the remote](#a-phone-as-the-remote) ·
[New versions](#new-versions) ·
[Motion values](#motion-values) ·
[Theme keys](#theme-keys) ·
[Tested on](#tested-on) ·
[Permissions](#permissions) ·
[Build and install](#build-and-install)

The animations on this page were recorded on the TV at half its resolution and 25 frames a second. On the screen itself
Home moves at 58 to 60.

## What it adds

| | CleanYourTV 3.8 | MyGlass |
|---|---|---|
| Menus and panels | Translucent boxes, without blur | Glass that shows the screen behind it blurred and bends it at the rim |
| Focus in menus and lists | Each row lights up on its own | One highlight that flows from row to row and from value to value |
| Home below the dock | The clock and the header stay on screen | They fade out and only the apps are left |
| Beside the app's name | Nothing | What is half watched in that app, or what was last played in it on this TV |
| Under the clock | Nothing | The weather, and the song or film an app is playing |
| Moving an app | Tiles jump to their new place; the hint goes away after a few seconds | Tiles slide to make room; the hint stays until you finish |
| An app's tile | Its own name and banner | Another name, a picture sent from a phone, or a folder with several apps |
| Volume | The TV's own bar. On many TVs a held key moves one step | A glass bar in its place, over any app, or the TV's own if you prefer. A held key goes on after a first press |
| Quick settings panel | Five rows: TV settings, Display, Network, Apps, Launcher settings | Those, plus power, notifications, what is playing, the screensaver, the Wi-Fi signal, the TV's inputs, a sleep timer, accessibility and Bluetooth. Its buttons can be moved and changed |
| Sleep timer | An [add-on](addons/sleep-timer/) with its own tile | A button in the panel |
| App library | One row that scrolls sideways | Rows of six, with a tick on every app that is already on Home |
| Launcher settings | One page | Four pages over the wallpaper, with every value in view |
| Wallpaper, from the TV | Choosing a picture stops the rotation | Thumbnails, and the interval, the order, the names and the darkening of the rotation |
| Next wallpaper | From Launcher settings | From Home too, with Channel Up and Down |
| Wallpaper and the time of day | Named one by one in the theme | Sorted by themselves: light ones in the morning, dark ones at night |
| The glass | Always the same blue | Tinted by the main colour of the wallpaper |
| Your own photos | Copied into a theme's folder and pushed from a computer | Sent from a phone, and deleted on the TV |
| When Home is idle | The clock, set in the theme's file | First the wallpaper by itself, then the clock, set on the TV too and floating over Home's pictures with the add-on |
| A phone as the remote | No | Arrows, volume and typing, on a page that a code in the quick panel opens |
| New versions | Built and sent from a computer | Found and installed from the TV |

What the launcher does beyond its look can be switched off one thing at a time, on the TV or in the theme's file.

The launcher gains 46 classes and no library: the glass and the motion are plain Java over the two AndroidX libraries
CleanYourTV already uses, RecyclerView and DynamicAnimation.

## Liquid glass

<img src="docs/switches/wallpaper_tint.jpg" width="800" alt="The quick settings panel open over Home. The dunes behind it show through blurred and give it their purple and amber, and its edge catches a thin line of light">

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

- **Channel Up and Down** show the next wallpaper and the one before. The glass takes the main colour of each: over a
  photo of dunes the panels are amber, and a grey one leaves them blue.
- After 20 seconds without a button only the wallpaper is left on the screen. The next press brings Home back and does
  nothing else.
- **Home twice** opens the apps opened last.
- Beside the memory line, and only while it lasts: no internet, the minutes left on the sleep timer, sound that goes to
  headphones, a remote at 20% of battery or less, and a new version of MyGlass.
- Under the clock, the weather of your city and the song or film an app is playing. The weather comes from
  [Open-Meteo](https://open-meteo.com/), which asks for no account, through the [Home feed](addons/home-feed/) add-on.

| The apps opened last | What is playing, and the weather |
|---|---|
| <img src="docs/switches/recent_apps.jpg" width="370" alt="Five apps in a glass row over Home, Cinema first, and under it when it was opened"> | <img src="docs/switches/now_playing.jpg" width="370" alt="Under the clock, 24 degrees and drizzle, and beside it the cover, title and artist of a song"> |

**Look of Home**, in Launcher settings, changes the focus, its colour, the light behind it, the corners, the dock and the
title from a panel beside the apps themselves, which show each change at once.

## Beside the app's name

<img src="docs/switches/app_content.jpg" width="800" alt="Home with Cinema in the dock: beside its name, three pictures with a line for how far each has been watched. The first has focus, and under it, The Dunes, 33 min left">

Cinema, in these captures, is a made-up app with made-up titles.

When focus rests on an app of the dock, the pictures of what it has come in beside its name. Up goes to them, OK opens
one in that app, and holding OK takes one off.

| What the app says of itself | What comes in |
|---|---|
| It puts what is half watched on Android TV's own list, as Stremio and Crunchyroll do | That, with how far it is and how long is left |
| It puts only suggestions there, as Spotify does | What was last played in it on this TV, and then those |
| Nothing, as YouTube clients do | What was last played in it on this TV |

The launcher writes down by itself what was last played, ten things for each app, once each has been on for 20 seconds. It
has it from the app: the title, the cover and the time that Android's own media controls show. It stays on the TV, and
switching the option off deletes it. Spotify gives the address of each song and OK opens that one. A YouTube client gives
no address, so OK opens its search with the title and the channel, where the video comes first. Netflix tells Android
nothing of what it plays, so there is nothing over it.

The rest comes from [Home feed](addons/home-feed/), which reads Android TV's list and fetches the pictures. It also does
something that the TV's stock home screen did: it tells an app that has nothing there to put its first row on that list.
An app installed after the stock home screen was switched off never hears it otherwise.

## Tile menu and moving apps

| Hold OK on an app | The menu in detail |
|---|---|
| <img src="docs/myglass/menu.gif" width="370" alt="The menu of the Crunchyroll tile unfolding, with a highlight that flows down its rows"> | <img src="docs/myglass/menu.jpg" width="370" alt="The menu of the Crunchyroll tile: Replace with another app, Move, Remove from Home, App info"> |

In the dock the menu offers **Replace with another app**, **Move**, **Remove from Home** and **App info**. On the rows
below, **Add to dock** takes the place of the first. Those entries come from CleanYourTV; here each has an icon, and the
menu unfolds out of the side it hangs from. MyGlass adds three:

- **Name and picture**: another name, a picture sent from a phone, or the app's icon in place of its banner.
- **Put in a folder**: a folder is a tile with its first four apps in small. OK opens it, and it can be named, moved and
  put in the dock like any other.
- **Uninstall**, for apps that did not come with the TV. Android asks before it does it.

| Moving Disney+ | The hint while you edit |
|---|---|
| <img src="docs/myglass/move.gif" width="370" alt="Disney+ carried along its row while Downloader and Netflix slide out of its way"> | <img src="docs/myglass/move.jpg" width="370" alt="Edit mode: a glass hint at the top right reads OK picks up an app, arrows move it, Back places it. Back again to finish"> |

## Quick settings panel

| The panel | The TV's inputs inside it |
|---|---|
| <img src="docs/myglass/panel.gif" width="370" alt="The panel sliding in from the right, focus moving over its buttons, and the panel leaving"> | <img src="docs/myglass/inputs.gif" width="370" alt="The Inputs button turning the panel into a list with HDMI 1, HDMI 2 and Composite, and back"> |

| What can be done with the power | Notifications |
|---|---|
| <img src="docs/switches/panel_power.jpg" width="370" alt="The panel's power page: Turn off now and Restart"> | <img src="docs/switches/panel_notifications.jpg" width="370" alt="The panel's notifications page, two of the three blurred, with Clear all under them"> |

The gear on Home opens it. So do the remote buttons in `settings_key_keycodes`, over any app, while the launcher's key
helper is on.

| Button | What it does |
|---|---|
| Power | Turns the TV off, or restarts it |
| Gear | Opens the TV's settings |
| Notifications | The TV's own, when there are any: OK opens one, and Clear all empties the list |
| What is playing | The song or film, with Previous, Pause and Next |
| Screensaver | Opens the clock |
| Wi-Fi | Says Strong, Fair or Weak, in green, amber or red, or else Connected, Ethernet or Offline. It is read only while the panel is open. OK opens the Wi-Fi settings |
| Inputs | Lists the TV's inputs in the panel itself: HDMI 1, HDMI 2 and Composite on the TV in the recording. Back returns to the buttons |
| Sleep timer | Each OK goes to the next time: 15, 30, 60, 90 or 120 minutes, then off. The button shows the minutes left, a message warns one minute before, and the TV turns off. Turning the TV off yourself cancels it. Needs Android 9 and the key helper |
| Accessibility | Opens the accessibility settings |
| Bluetooth | Opens the Bluetooth settings, or the pairing screen on TVs that have only that |
| Display, Apps | Open the TV's picture settings and its list of apps |
| Launcher settings | Opens the pages described [below](#launcher-settings) |

Holding OK on one of the square buttons moves it, puts another in its place, takes it away or adds one: turn off, restart,
recent apps, the app library, the next wallpaper or the phone remote.

## Volume

<img src="docs/switches/volume_bar.jpg" width="640" alt="Home with a tall glass bar at its right edge, lit up to a quarter of its height, with 24 at the top and a loudspeaker at the foot">

A change of volume brings a glass bar at the right of the screen, over any app: light up to the volume, the number at the
top and the loudspeaker at the foot, crossed out with the sound off.

Android shows a bar of its own at the same moment, and no app can stop it, so this one covers it. It comes in as a drop
that hangs from the edge of the screen, lets go once Android's is hidden under it, and joins the edge again before that one
leaves. It is made for TVs whose own bar is at the right, as Android TV's is. **Glass volume bar**, in Launcher settings,
switches it off, and the TV's own bar is then the only one.

On many TVs, the one below among them, a held volume key moves a single step while a key helper is on: Android keeps that key
from being repeated. MyGlass has it go on, whichever bar you use: press once, wait a moment and hold. For that its helper steps
aside from 0.6 seconds after a press until 3 seconds after the last step. Meanwhile the button that opens the quick panel does
nothing on this TV, and a key pressed at the very moment that the helper comes back may be lost.

The key helper draws the bar, and keeps it ready out of sight so that it is there in time over any app. In recordings of the TV
at 60 frames a second, inside an app that was already open, Android's bar was seen for two frames at most, still faint.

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
| <img src="docs/switches/wallpaper_by_light.jpg" width="370" alt="Wallpaper page: thumbnails with the plus and the bin above them, automatic rotation, random order, picture names, the time of day and darkening"> | <img src="docs/myglass/settings-home.jpg" width="370" alt="Home page: apps per row, rows below the dock, and a switch for each thing on Home, from the greeting to continue watching"> |

| Clock | General |
|---|---|
| <img src="docs/myglass/settings-clock.jpg" width="370" alt="Clock page: time format, idle time, Back opens the clock, floating clock, clock pictures and the clock behind the mountains"> | <img src="docs/switches/nav_sounds.jpg" width="370" alt="General page: animations, advanced effects, sounds, notifications, volume bar, phone remote, default home, TV system settings, new version and Follow theme"> |

| Page | Option | Values |
|---|---|---|
| Wallpaper | Picture | The theme's pictures and your own as thumbnails, with the name of the focused one above them, or None |
| | Automatic rotation | Off, 5, 15 or 30 minutes, 1, 3 or 24 hours |
| | Random order | On or off. Every picture has its turn before any comes back |
| | Match the time of day | On or off: light pictures in the morning, dark ones at night |
| | Picture names | On or off |
| | Darken wallpaper | 0, 15, 30, 45 or 60% |
| | Show only the wallpaper when Home is idle for | Off, 10, 20, 40 or 60 seconds |
| | Tint the glass with the wallpaper | On or off |
| | Add wallpapers | The plus over the thumbnails: [your own photos](#your-own-photos), with that add-on installed |
| | Delete wallpapers | The bin beside it: OK marks pictures, and the bin again deletes them |
| Home | Apps per row | 4 to 7 |
| | Rows below dock | 0 to 3 rows kept in view under the dock |
| | Greeting | On or off |
| | Memory and storage | On or off |
| | Alerts beside the settings button, Apps tilt as you move, Now playing, Press Home twice for recent apps | On or off, each |
| | Continue watching, under the dock | On or off: one row with what is half watched in every app |
| | What each app has, over the dock | On or off |
| | Weather under the clock, Weather city | On or off, and the add-on's search |
| | Look of Home | Opens the panel that changes it as you watch |
| Clock | Time format | System, 12-hour or 24-hour |
| | Show the clock when Home is idle for | Off, 2, 4, 10 or 30 minutes |
| | Back opens the clock | On or off |
| | Floating clock | On or off, with that add-on installed |
| | Clock pictures | On or off |
| | Floating clock behind the mountains | On or off |
| General | Animations | On or off |
| | Advanced effects | On or off |
| | Sounds, Notifications in the quick panel, Glass volume bar | On or off, each |
| | Phone remote | On or off: its code comes up at once |
| | Look for a new version | Opens the updates screen |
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
Home, or from the panel's **Screensaver**, and any button on the remote closes it but these: Channel Up and Down go
through the pictures, and Up tells the name of the one on screen.

Each digit floats and tilts on its own, and only the last digit of the seconds runs. The whole clock drifts slowly around
the centre against burn-in. It uses the picture that is on Home, darkened by 30%, and Home's 12- or 24-hour format, and
it draws about 30 times a second. The weather and what is playing are at the foot.

| Behind the dunes | Behind the hills of the observatory |
|---|---|
| <img src="docs/switches/clock_depth.jpg" width="370" alt="The floating clock over the dunes, the lower half of its digits hidden by the nearest one"> | <img src="docs/switches/wallpaper_horizons.jpg" width="370" alt="The floating clock at dusk, its digits half hidden by the hills below an observatory"> |

Over some of the pictures the clock comes out from behind the mountains, or from behind the edge of the Earth: the theme
says where their horizon is (`wallpaper_horizons`).

## A phone as the remote

<img src="docs/switches/phone_remote.jpg" width="640" alt="Phone remote on the TV: two steps, a code to scan with the phone's camera, and the buttons Done, Turn it off and New code">

**Phone remote** is one of the buttons that can be added to the quick panel, holding OK on a square one. It shows a code,
and the phone's camera opens the page behind it: arrows, OK, Back, Home, volume, play and pause, power, and a line of text
that is typed into the TV as you write it.

It is part of the [Add wallpapers](addons/add-wallpapers/) add-on. The TV serves the page itself, on your own network, at an
address with a code of 12 letters in it, and stops when the TV is turned off or after half an hour without a press. It
needs Android 13 and the key helper, which is what presses the buttons.

## New versions

The [MyGlass updates](addons/updates/) add-on looks once a day at this repository's releases. When there is a new version,
Home says so beside the gear and the quick panel has a row for it. The screen behind it tells what is new; Install brings
it down, and Android asks before it puts each app in. Only what is signed with the key of the launcher on the TV is taken.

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
that sends photos has been tried from a phone and from Chromium on a computer.

The launcher's 465 unit tests pass and lint reports no errors. The APK is about 810 KB. The new labels are in English and
Spanish; with the TV in another language they show in English.

## Permissions

On top of the launcher it starts from: `BLUETOOTH_CONNECT`, asked for when you open Bluetooth pairing from the panel,
`REQUEST_DELETE_PACKAGES`, so that Android asks about an app you uninstall from its menu, and a permission of its own that
only lets the Floating Clock add-on, signed with the same key, read the wallpapers. No `INTERNET` permission and no
analytics.

Now playing, the notifications in the panel and what was last played need Android's notification access, which is given
from a computer: `cmd notification allow_listener com.gathin.tvhome/.GuardRevival`. What the launcher reads with it stays
on the TV.

Three add-ons ask for `INTERNET`, and each says in its own page what it asks and of whom:
[Add wallpapers](addons/add-wallpapers/) to answer the phone on your own network, [Home feed](addons/home-feed/) for the
weather and the pictures that apps publish, and [MyGlass updates](addons/updates/) for this repository's releases.

The key helper is an accessibility service that CleanYourTV already had. It is off unless you turn it on. It is also told when a
window of Android's own interface opens, which is how it knows that Android's volume bar is coming. It is told of no other
app's windows, and never of what is in them.

## Build and install

JDK 17 and Android SDK platform 34 with build-tools 34, as for CleanYourTV. From a clone of this branch:

```bash
python3 -m venv tools/venv && tools/venv/bin/pip install -r tools/requirements.txt
TV_HOST=<tv ip> launcher/build-and-install.sh
TV_HOST=<tv ip> tools/theme.sh themes/myglass
```

The [releases](https://github.com/fisk-k/cleanyourtv/releases) have the same APKs already built. Installed from there, the
launcher and its add-ons take the next versions by themselves; the look still comes from the theme, which the last line
sends.

On Windows, `launcher/build-and-install.ps1` and `tools/theme.ps1` do the same. The
[Floating Clock](addons/floating-clock-standby/), [Add wallpapers](addons/add-wallpapers/), [Home feed](addons/home-feed/)
and [MyGlass updates](addons/updates/) add-ons have their own steps. A launcher you build yourself is signed with your own
key, so the published versions do not go over it: build the new ones too, or publish them for your own TVs as the updates
add-on explains.

The sleep timer and the remote's settings button also need the launcher's key helper. Turn it on in a second run of the
installer, with `HOME_KEY_SERVICE=1` (`-HomeKeyService` on Windows), once the TV has restarted and come back to the new
Home with ADB still working. A JVC set with a CVTE board hung on its boot animation after both were done before one
restart ([#741](https://github.com/Gathin23/cleanyourtv/discussions/741)).

This fork starts from launcher 3.8, so Android will not install it over a newer CleanYourTV launcher. Bring the stock
launcher back first ([docs/restore.md](docs/restore.md)) and remove the newer one.

## Credits

Built on CleanYourTV at [2e51b292](https://github.com/Gathin23/cleanyourtv/commit/2e51b292) (21 December 2026), under its
[MIT licence](LICENSE). The Floating Clock add-on is adapted from the one by
[@shirui-liu](https://github.com/shirui-liu). The pictures and their licences are in
[themes/myglass/CREDITS.md](themes/myglass/CREDITS.md).

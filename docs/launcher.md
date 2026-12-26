# The launcher

[Back to the README](../README.md#the-launcher)

A small native home screen for Android TV: **about 609 KB**, plain Java, built for TVs with 1 GB of RAM.
No blur, no video, no network permission, no background services. This page has the details the
README leaves out: settings, languages, remote keys and building it yourself. Every key a theme can
set is in [`themes/README.md`](../themes/README.md#keys), and the opt-in switches with their
screenshots are in [`docs/switches.md`](switches.md).

## Which TVs

The **TV** needs Android 8.0 (API 26) or newer: `minSdk` is a compile-time floor in
[`launcher/app/build.gradle`](../launcher/app/build.gradle), and the install script asks the TV for
`ro.build.version.sdk` before it builds, so an older set is told both numbers instead of failing at
`pm install` (see [Troubleshooting](TROUBLESHOOTING.md) for what is left on such a set).

## Build it yourself

It needs JDK 17 and Android SDK platform 34. On macOS: `brew install openjdk@17 android-commandlinetools`
and `sdkmanager "platforms;android-34" "build-tools;34.0.0"`. On Linux the install script finds
`~/Android/Sdk` and the `java` on your PATH.

The build reads two project properties. The first is `launcherApplicationId`
([`launcher/app/build.gradle`](../launcher/app/build.gradle)), and answers `com.gathin.tvhome` when it is
not passed. It exists because some firmware only accepts a package name it allowlists as Home, so those
sets are built under another id - `com.ts.launcher` on China-market Xiaomi, `com.coocaa.tvhome` on a
Coocaa. `launcher/build-and-install.sh` builds and installs the default id, and takes another one itself:
`LAUNCHER_APPLICATION_ID=com.ts.launcher launcher/build-and-install.sh` (the PowerShell twin's
`-LauncherApplicationId`) builds the APK under it and addresses it in the steps after - the start check,
the Home handover, the accessibility grants - instead of the default. It is opt-in with no detection: the
allowlist is a property of the installed launcher, so nothing tells a China set from a global one
beforehand. The classes do not follow the id, so the component reads
`com.ts.launcher/com.gathin.tvhome.MainActivity`, and the scripts spell the class out when the two names
differ. Building outside the script still works: `./gradlew assembleRelease -PlauncherApplicationId=<id>`
leaves the APK in `launcher/app/build/outputs/apk/release/app-release.apk`. The
[device notes](devices/) and [Troubleshooting](TROUBLESHOOTING.md) name the id each such set wants.

The second is `bootListing`, `false` unless passed. `BOOT_LISTING=1 launcher/build-and-install.sh` (the
PowerShell twin's `-BootListing`) builds the launcher's do-nothing `BOOT_COMPLETED` receiver enabled, so
Hisense's Launch Management lists the launcher and it can be switched on there. Hisense `songshan` sets on
Android 11 need it for the remote's helpers to bind after a restart; see [Troubleshooting](TROUBLESHOOTING.md).

## Configure

[`config.xml`](../launcher/app/src/main/res/values/config.xml) sets:

- the dock order, hidden apps and the Live TV package;
- columns (tiles shrink from 5 up) and rows under the dock;
- an optional VPN app for the network pill;
- `reduced_motion`, for TVs whose GPU cannot keep up.

Themes set the same keys plus a background colour and a wallpaper.

## Launcher settings and the default home

Click **Settings** for the TV's own settings. Hold OK on it for its menu:

- **Launcher settings**. With `launcher_settings_button` a click opens those instead, and the menu
  leaves the row out.
- **Native settings**, where the TV ships a settings app of its own beside Android's - Xiaomi China,
  TCL/FFALCON and Fire OS are in `settings_fallback_components` - because that app holds pages
  Android's has no row for, such as Xiaomi's Account & Security with the ADB switch.
- **Module cards**, with `module_cards`.
- **Edit dock**, with `dock_row`.
- **Reorder apps**: OK picks an app up, the arrows move it, Back places it, and Back again finishes.
  With `tile_menu` (on by default since 3.3), holding OK on a tile offers **Move**, which picks that app up straight away.
- **Look of Home**, with `cool_glass`: a panel over Home that changes how it is drawn while you watch. See below.
- **Next wallpaper**, with `cool_glass` and a rotation of more than one picture.
- **Restart…** while `HomeKeyService` runs, which opens the system power menu (a launcher may not
  restart the TV itself).

**The tile menu.** With `tile_menu` (on by default since 3.3), holding OK on a tile - or pressing the
remote's Menu key - opens a small menu: **Add to dock** on a tile outside the dock, **Replace with
another app** on one already in it (both with `dock_row`), then **Move**, **Remove from Home** (with the
app library) and **App info** where the firmware has that page. With `cool_glass` it also has **Name and
picture** and **Put in a folder**, both below, and **Uninstall** for apps that did not come with
the TV; the app library's menu has **Rename** and **Uninstall** too. Add to dock asks for a dock place and
swaps the app into it; Replace asks for the app instead, and the two swap places. Back goes a step back,
and from the first step it leaves the menu. An empty dock place has no menu.

**Edit dock** (the Settings menu row, with `dock_row`) starts the same mode from the other end: focus begins
on the dock, OK on a place dims the other places, and focus moves on to the grid, where OK on any tile swaps
that app into the chosen place and ends the mode. Arrows move focus as usual, and an app under OK is never
opened while the mode is on. Back goes one step back - from choosing the app to choosing the place, then out
of the mode - and leaving the mode is where the new order is saved, so Back twice is a way out without a swap.

The launcher's own page lists its sections on the left, over the wallpaper that is on Home. Right (or OK) goes
into the open section, Left comes back to its name.

**Wallpaper**, with a theme that brings pictures or an app that adds them:

- Thumbnails of the theme's collection (and its `wallpaper.jpg`) and of the pictures added on the TV, then **None**;
  the focused one's name is above them. OK puts a picture on Home. With the rotation on it goes on from there; with
  it off, the picture stays.
- Up goes to the buttons over the thumbnails. The plus is **Add wallpapers**, there while an app that hands over
  pictures is installed ([Adding wallpapers](#adding-wallpapers)). The bin is **Delete wallpapers**: OK marks each
  picture to delete, and the bin again deletes them. Holding OK on a picture starts marking with that one. Back leaves
  without deleting any. A deleted picture is gone for good, though pushing its theme again brings back the theme's own.
- **Automatic rotation** off, or every 5, 15 or 30 minutes, or 1, 3 or 24 hours. **Random order** and
  **Picture names** (`wallpaper_captions`) on or off. Every picture has its turn before any comes back.
- **Darken wallpaper** 0%, 15%, 30%, 45% or 60%.
- With `cool_glass`: **Match the time of day (light by day, dark at night)** (`wallpaper_by_light`) on or off, which only says
  what goes first: a picture you choose stays its whole turn;
  **Show only the wallpaper when Home is idle for** 10, 20, 40 or 60 seconds, or Off (`home_idle_picture_seconds`); and
  **Tint the glass with the wallpaper** (`wallpaper_tint`) on or off.

**Home**:

- **Apps per row** 4, 5, 6 or 7; **Rows below dock** 0 to 3, how many rows of tiles stay visible under the
  dock band; **Dock band opacity** 100%, 70%, 50% or 30%. The last two only do anything while the dock is
  its own row (`dock_row`, on by default), and the opacity is left out with `cinematic_home` or `dock_glass`,
  whose band it does not reach.
- **Greeting** and **Memory and storage** (`show_stats`) on or off.
- With `cool_glass`: **Alerts beside the settings button** (`status_icons`), **Apps tilt as you move** (`tile_tilt`),
  **Now playing** (`now_playing`) and **Press Home twice for recent apps** (`recent_apps`) on or off.
- With `cool_glass` and the [Home feed](../addons/home-feed/) add-on installed: **Continue watching, under the dock**
  (`continue_watching`), **What each app has, over the dock** (`app_content`) and **Weather under the clock**
  (`home_weather`) on or off, and **Weather city**, which opens the add-on's search. The second one is there without the
  add-on too while the launcher has notification access, for what was last played in each app.
- With `cool_glass`: **Look of Home, seen as you change it** goes to Home and opens the panel described below.
- **Reorder apps**, only with `launcher_settings_button`, the same as the menu's.

**Clock**:

- **Time format**: **System** follows the TV's 12- or 24-hour setting; **12-hour** or **24-hour** sets the launcher's
  clocks (Home and the clock screensaver) to that, whatever the TV uses (`clock_format` in a theme).
- **Show the clock when Home is idle for** 2, 4, 10 or 30 minutes, or Off.
- **Back opens the clock**, **Floating clock** (only with that add-on installed) and **Clock pictures**
  (`clock_wallpaper`) on or off.
- **Floating clock behind the mountains** (`clock_depth`) on or off, with that add-on and a theme that says where the
  horizon of its pictures is.

**General**:

- **Animations** on or off, and **Advanced effects** (tile lift, icon zoom and smooth ambient-colour
  transitions; they may use more memory) once animations are on.
- With `cool_glass`: **Sounds** (`nav_sounds`) and **Notifications in the quick panel** (`panel_notifications`) on or off.
- With `cool_glass` and the key helper: **Glass volume bar** (`volume_bar`) on or off, see [below](#the-volume-in-glass).
- With `cool_glass`, the key helper, Android 13 or later and the [Add wallpapers](../addons/add-wallpapers/) add-on:
  **Phone remote, as a button of the quick panel** (`phone_remote`) on or off. Switched on it shows the code for the phone; hold OK on a button of the panel to have it
  there from then on.
- **Open on start**, only with `open_on_start_choice`: Off, or an app that opens instead of Home the first
  time Home comes up after the TV starts. Once per boot, so Home and Back still reach the launcher.
- **Follow theme (reset on-TV choices)**, which clears every choice above. Pushing or resetting a theme
  clears them too.
- With the [MyGlass updates](../addons/updates/) add-on: **Look for a new version**. When there is one, **New version** shows
  beside Home's settings button too (`status_icons`), and **Update to** with its number in the quick panel.
- **Choose default home** opens Android's home picker, and **TV system settings** the TV's own settings
  page.

**Change the default home:** Launcher settings and the optional Default-home tile
(`show_home_settings_shortcut`) open Android's home picker. Choose the original launcher to stop using
CleanYourTV as Home, or CleanYourTV to return. The original launcher must be enabled; if the install
script disabled it, run the [restore script](../README.md#restoring-your-tv) first. Some TVs provide no
home picker.

### Look of Home

With `cool_glass`, a panel at the right of Home, beside the first apps of the dock, which show each change at once. OK or
Right goes to the next choice, Left to the one before, and Back closes it. What is chosen stays on the TV over the theme,
until **Follow theme** or a new theme clears it.

- **Focus**: Glass, Edge, or Edge and glow (`glass_style`), and **Focus colour**, the app's or White
  (`cinematic_white_focus`).
- **Light behind the app** (`focus_halo`).
- **Corners** Round, Soft or Square (`tile_corners`).
- **Glass under the dock** (`dock_band`), **App name over the dock** (`dock_title`) and **Dots under the name**
  (`cinematic_dots`).

### An app's name and picture

**Name and picture**, in an app's menu, has:

- **Rename**, which asks for a name with the TV's keyboard, and there **Original name** once it was given one.
- **Picture from the phone**, while an add-on that takes pictures from one is installed
  ([Add wallpapers](../addons/add-wallpapers/)): one photo for this app's tile, framed on the phone.
- **Its icon as picture**, in place of a banner that is ugly or does not match the others.
- **Original picture**, once it has another.

Names and pictures stay when a theme is pushed.

### Folders

**Put in a folder**, in an app's menu, lists the folders there are and **New folder**, which asks for a name and takes the
app's place. A folder is a tile like any other, with the first four of its apps in small: OK opens it, and it can be moved
or put in the dock. Holding OK on it has **Rename**, **Take an app out** and **Undo the folder**, which gives its place back
to its first app and puts the others at the end. An app that is taken off the TV comes back to its folder if it is
installed again.

### Adding wallpapers

The launcher has no network access, so it asks another app for the pictures. [Add wallpapers](../addons/add-wallpapers/)
is one that takes them from a phone; any app can be one.

- It has an exported activity for the action `com.gathin.tvhome.action.ADD_PICTURES` with the category `DEFAULT`. The
  plus appears on the Wallpaper page while such an activity is installed.
- The launcher opens it for a result, with the size a picture fills on Home in the int extras `width` and `height`.
- It answers `RESULT_OK` with one `content://` address per picture in the intent's `ClipData` and
  `FLAG_GRANT_READ_URI_PERMISSION`. A `DISPLAY_NAME` column, when it has one, names the picture.
- For an app's tile the launcher adds the string extra `for`, the app's name: then it wants one picture, and takes the last
  of those it gets.

The launcher copies each JPEG, PNG or WebP picture of up to 10 MB into `files/my-wallpapers/`, which pushing a theme
leaves alone, and shows the first of them. A TV holds 100 pictures, the theme's among them.

### What the Home feed add-on brings

The launcher has no network access, so the weather and other apps' pictures come from [Home feed](../addons/home-feed/),
which it asks only while Home is on screen.

- **Over the dock** (`app_content`): when focus stays on an app of the dock, the pictures of what that app lists on the TV
  come in beside its name, what is half watched in it first. Up goes to them, Up again to the buttons, Down back to the
  dock. An app that lists nothing, and in which nothing was played, leaves the place empty.
- Most apps never say what is half watched in them. For those, the last ten things played in the app on this TV come first,
  once each has played for 20 seconds: the title, the cover and how far it got, as the app itself told Android, which is what
  **Now playing** shows too. The launcher writes that down with the notification access of `now_playing`, keeps it on the TV,
  and forgets it all when `app_content` is switched off. OK opens the thing itself when its app gave an address for it, as
  Spotify does; a YouTube client gives only the title and the channel, and opens on a search for them; any other app just
  opens. An app that tells Android nothing of what it plays has nothing here.
- **Under the dock** (`continue_watching`): a row with what is half watched in any app. Down from the dock goes to it and
  Down again to the other apps. While nothing is half watched the row is not there.
- OK opens the thing itself in the app that listed it, and holding OK on a card opens a menu with **Take off this row**.
- While apps are moved, neither is in the way.

### The volume in glass

With `cool_glass` and `volume_bar`, a change of volume brings a bar in the launcher's own glass at the right of the screen,
over any app: the light in it stands at the volume, with the number at the top and the loudspeaker, crossed out with the
sound off, at the foot. It has the wallpaper's tone, like the rest.

Android shows a bar of its own at the same moment and no app can stop it, so this one covers it. The key helper
(HomeKeyService) draws it, because its windows go over Android's; without the helper there is no such bar. It comes in as a
drop that hangs from the edge of the screen, lets go once Android's own is under it, and joins the edge again before that one
leaves. A TV whose own bar is somewhere else, or of another size, would show both: leave it off there.

To be there in time over any app, its window is made when the helper starts and waits unseen, and the helper is told when a
window of Android's own interface (`com.android.systemui`) opens, the volume bar being one. It is told of no other app's
windows and never of what is in them. On many TVs the volume keys do not reach the helper: a single step may then be a key that
is still held down, so the bar stays a little over a second longer.

With the switch off, the TV's own bar is the only one.

### Holding a volume key

While a key helper filters the remote's keys, many TVs move a held volume key a single step. With `cool_glass` a held key goes on
all the same, whichever bar is on: press once, wait a moment and hold. For that the helper steps aside for 3 seconds, counted
again from each step, once the volume keys have been still for 0.6 seconds, so that none of several quick presses is lost.
Meanwhile the remote's buttons that the helper answers do what the TV itself does with them, which may be nothing, and a key
pressed at the very moment that the helper comes back may be lost. Neither Mute nor a volume key that the TV shows to the helper
begins it.

It has no switch on the TV. `"volume_pauses_filter": false` in a theme leaves it out.

## Languages

English, German, Danish, Spanish, Latin American Spanish, Catalan, French, Russian, Serbian (Latin), Slovenian, Polish, Czech, Italian, Portuguese,
Turkish, Arabic, Hebrew, Simplified Chinese, Traditional Chinese (Taiwan), Thai, Finnish, Vietnamese,
Bangla, Indonesian, Norwegian Bokmål, Swedish, Dutch, Uzbek (Latin), Ukrainian, Japanese, Korean, Asturian, Hungarian, Greek and Slovak. The launcher follows the TV's language. Android 13+ can set it for the launcher
alone: `tools/tv.py 'cmd locale set-app-locales com.gathin.tvhome --locales ca'`.

Hebrew mirrors the layout:

- menu buttons on the left, date and clock on the right with the greeting above;
- dock and app rows starting on the right, with matching remote navigation;
- the input selector's icons and labels on the right;
- dates with the month prefix ב (for example, 19 באוקטובר).

| ![Hebrew Home: the buttons on the left, the greeting, clock and date on the right](hebrew-home.png) | ![Dock and grid: both rows start on the right](hebrew-apps.png) |
|---|---|
| ![The Inputs menu: source names and icons on the right, what is not connected on the left](hebrew-inputs.png) | ![The Clock screensaver, the date under the time, right of centre](hebrew-screensaver.png) |

The Clock screensaver right-aligns its date and time. Russian covers every screen, including race
weekends, festival greetings and the Shamsi date. Other languages keep their original layouts.

## Module cards

Any TV app can declare its own tile (label, caption, glow). The launcher asks you once per app, keeps it
hidden by default, and remembers the answer for that app's signing key and card name. Hold OK on Settings
and choose Module cards to change your mind. How to make one: [`docs/modules.md`](modules.md); the
contract: [`docs/specs/card.md`](specs/card.md). Ready-made ones are in [`addons/`](../addons/), and
[cleanyour.tv/addons](https://cleanyour.tv/addons) shows the themes, switches and add-ons together.

## Clock screensaver

Pick "Clock" in the TV's screensaver settings, or over ADB:

```bash
tools/tv.py 'settings put secure screensaver_components com.gathin.tvhome/.ClockDream; settings put secure screensaver_enabled 1'
```

## Remote keys

- An optional accessibility service keeps the remote's **Input** button working on Google TV
  (`INPUT_KEY_SERVICE=1` at install).
- It can bring back other buttons only the stock launcher answered, such as the **YouTube** button
  (`app_keys` and `input_key_keycodes`, in config.xml or a theme; `HOME_KEY_SERVICE=1` reads `app_keys` too).
- A `hold:` prefix on an `app_keys` entry gives that button a second app: a normal press opens the
  unprefixed app, holding for half a second opens the hold one (by keycode or `hold:scan:...`). An entry can
  name an activity (`package/.Activity`), such as an add-on's quick bar, instead of the app's launcher entry.
  A `front:` prefix sets what a tap opens while that button's own app is already in front. It needs
  `HomeKeyService` bound (`HOME_KEY_SERVICE=1`); `InputKeyService` follows it then.
- In place of an app, an `app_keys` entry can name an action: `back`, `home`, `recents`, `mute`, `sleep`
  (standby, Android 9 and later), `screensaver`, `settings`, `wifi`, `library` (Home with the App library
  open, for a remote's Apps button; needs `app_library`), `ignore` (the button does nothing) or `notifications`
  (the system's notification panel: the Google TV dashboard with its audio output and Wi-Fi tiles), so a spare
  colour button can mute the TV or, held, put it in standby. `action:<intent action>` starts that intent
  action, for a vendor screen that closes itself unless opened by it, such as TCL's picture panel
  (`action:android.settings.DISPLAY_SETTINGS`).
- `HOME_KEY_SERVICE=1` also fixes sticks whose Home key sends ALL_APPS, and opens Settings from the remote's
  **gear** button, even one Android does not map (scancodes or keycodes in config.xml).
- With `settings_key_panel` the gear opens a [small quick settings panel](quick-settings-panel.jpg)
  over Home or any app: TV settings, Display, Network, Apps and Launcher settings.
  With `cool_glass`, holding OK on one of its square buttons offers to move it, put another in its place, take it away or
  add one: turn off, restart, recent apps, the app library or the next wallpaper.

The full `app_keys` format is in the [`themes/README.md` keys table](../themes/README.md#keys).

## Navigation and artwork

Up and Down move one row. The top buttons never fall through to tiles, and Down from them returns to the
dock tile you came from. The last focused app is remembered, and installing or removing an app refreshes
the tiles while Home is open. App banners load at xhdpi or better, so low-density TV UIs do not downsample
them before the focus zoom.

# MyGlass

An unofficial fork of [CleanYourTV](https://github.com/Gathin23/cleanyourtv)'s launcher with liquid-glass menus and
motion on every screen. It is not affiliated with CleanYourTV, Apple or any TV brand.

<img src="docs/myglass/panel.jpg" width="640" alt="Home with the quick settings panel open: a glass panel showing the wallpaper blurred behind it">

## What it changes

- **Liquid glass.** The quick settings panel, the tile menus, the app library, Launcher settings and its dialogs show
  the screen behind them blurred, and bend it at their rim. The blur is made once, as a menu opens: nothing is blurred
  while anything moves, which a small TV's GPU could not keep up with.
- **One highlight that flows** from tile to tile, row to row and value to value.
- **Motion.** An app opens out of its tile, the other tiles make room when you move one, the app's name slides with the
  focus, and the wallpaper drifts a little and fades into the next one.
- **Only the apps below the dock.** The clock, the greeting and the memory line fade out as you go down.
- **A quick settings panel on the gear:** screensaver, Wi-Fi, the TV's inputs, a sleep timer, accessibility and Bluetooth.
- **Launcher settings over your wallpaper,** with the pictures, Home and the clock on pages of their own.

The look hangs on one theme key, `cool_glass`, and is off without it. `reduced_motion` stops the motion.

| A tile's menu | Launcher settings |
|---|---|
| <img src="docs/myglass/menu.jpg" width="400" alt="The menu of the Disney+ tile, in glass"> | <img src="docs/myglass/settings.jpg" width="400" alt="Launcher settings: the wallpaper page"> |

## Tested on

Challenger 2K Smart TV (KTC, MediaTek mt5867, 1 GB), Google TV 14, build UKN7.260716.013, at 1280x720. Measured frame
by frame, Home moves at 58 to 60 frames a second there and the menus at 54 to 60. No other TV has been tried.

## Permissions

On top of the launcher it starts from: `BLUETOOTH_CONNECT`, asked for when you open Bluetooth pairing from the panel,
and a permission of its own that only lets the Floating Clock add-on, signed with the same key, read the wallpapers.
No `INTERNET` permission and no analytics.

## Build and install

JDK 17 and Android SDK platform 34 with build-tools 34, as for CleanYourTV. From a clone of this branch:

```bash
python3 -m venv tools/venv && tools/venv/bin/pip install -r tools/requirements.txt
TV_HOST=<tv ip> launcher/build-and-install.sh
TV_HOST=<tv ip> tools/theme.sh themes/myglass
```

On Windows, `launcher/build-and-install.ps1` and `tools/theme.ps1` do the same. The clock over the pictures is an add-on
of its own, [addons/floating-clock-standby](addons/floating-clock-standby/); without it Home shows its built-in clock.

This fork starts from launcher 3.3, so Android will not install it over a newer CleanYourTV launcher. Bring the stock
launcher back first ([docs/restore.md](docs/restore.md)) and remove the newer one.

## Credits

Built on CleanYourTV at [8672e68e](https://github.com/Gathin23/cleanyourtv/commit/8672e68e) (3 November 2026), under its
[MIT licence](LICENSE). The Floating Clock add-on is adapted from the one by
[@shirui-liu](https://github.com/shirui-liu). The pictures and their licences are in
[themes/myglass/CREDITS.md](themes/myglass/CREDITS.md).

# Floating Clock

A full-screen clock with seconds whose digits drift and tilt on their own; the last one streams upward. Behind it are
the pictures Home is using, darkened by `clock_wallpaper_dim`, or a slow coloured glow when there are none. It follows
Home's 12- or 24-hour format (`clock_format`, else the TV's) and draws about 30 times a second.

Channel Up and Down go through Home's pictures, on and back. Up tells the name of the one on screen, and Up again
leaves the clock, as any other button does; every button does while there is no picture behind it.

With `clock_depth` in the launcher, the clock comes out from behind the mountains, or the edge of the Earth, of the
pictures whose theme says where their horizon is (`wallpaper_horizons`): it goes where about a fifth of each digit is
hidden, and stays closer to its place. Over any other picture it floats in the middle of the screen.

- Package: `io.github.shiruiliu.floatingclock`
- Adapted from the Floating Clock add-on by [@shirui-liu](https://github.com/shirui-liu)
- Font: Outfit, under the licence in `FONT-LICENSE-OFL.txt`
- Tested on: Challenger 2K Smart TV (KTC, MediaTek mt5867, 1 GB), Google TV 14

It is a screensaver and a screen Home opens, not a tile or a module card. With `"floating_clock": true` in a theme,
Home opens it when left idle (`home_idle_clock_minutes`), on Back (`back_opens_clock`) and from the quick panel.

With `now_playing` in the launcher it also says what an app is playing, at the foot of the screen and only while it plays.
With `home_weather` and the [Home feed](../home-feed/) add-on, the sky and the temperature are at the other end of the foot.

## Permissions

`com.gathin.tvhome.permission.CLOCK_WALLPAPERS`, the launcher's own: Android grants it only to an app signed with the
launcher's key, and it only reads the pictures, the clock format, the weather and what is playing. Install the launcher first; without it the clock
works with its glow. No network, no background service.

## Build and install

JDK 17 and Android SDK 34, as for the launcher, on the same computer so both carry the same key. From the repo root:

```bash
cd addons/floating-clock-standby && ./gradlew assembleRelease && cd ../..
TV_HOST=<tv ip> tools/venv/bin/python -I tools/tv.py --push addons/floating-clock-standby/app/build/outputs/apk/release/app-release.apk /data/local/tmp/addon.apk
TV_HOST=<tv ip> tools/venv/bin/python -I tools/tv.py 'pm install -r /data/local/tmp/addon.apk; rm -f /data/local/tmp/addon.apk'
```

## Use it as the screensaver

```bash
TV_HOST=<tv ip> tools/venv/bin/python -I tools/tv.py 'settings put secure screensaver_components io.github.shiruiliu.floatingclock/.FloatingClockDream'
```

## Remove

```bash
TV_HOST=<tv ip> tools/venv/bin/python -I tools/tv.py 'pm uninstall io.github.shiruiliu.floatingclock'
```

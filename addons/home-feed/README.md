# Home feed

Fetches what Home shows from outside, so that the launcher itself never goes online: the weather of one city, and what
the apps on the TV have put on Android's own lists, with its pictures. It has no screen of its own on Home and no icon;
the launcher asks it, and its three switches are in **Launcher settings, Home**.

![Home with what Crunchyroll has over the dock and the weather under the clock](screenshot.jpg)

| In Launcher settings | Key | What it brings |
|---|---|---|
| **Weather under the clock** | `home_weather` | The sky, the temperature and, when it is likely, the next rain, snow or storm with its hour. The [Floating Clock](../floating-clock-standby/) says the first two as well |
| **What each app has, over the dock** | `app_content` | Beside the title, the pictures of what the app with focus lists: what is half watched in it, then its own rows. Up goes to them, OK opens one in that app, holding it takes one off. For an app that does not say what is half watched, what was last played in it comes first, and that the launcher knows by itself |
| **Continue watching, under the dock** | `continue_watching` | One row with what is half watched in every app, the latest first, how far it is and how long is left. Holding OK takes one off the row until more of it is watched |

## What an app has to do for it

Nothing for this add-on: it reads what apps already publish for Android TV's own home screen, the Watch Next list and
their preview channels ([docs/watch-next.md](../../docs/watch-next.md)). Some publish nothing, and then they have nothing
here. On the TV it was made on, Crunchyroll publishes both, Stremio its library and its own row of what is half watched
(known by its name, "Continue Watching"), and Spotify a row of its own; Netflix, YouTube clients and Disney+ publish nothing.

An app puts its first row there when the TV's home screen tells it to, after installing it (`INITIALIZE_PROGRAMS`). Where
another launcher has taken the place of that home screen nobody does, so this add-on tells an app that lists nothing, once
for each version of it, the first time Home asks what it has.

What was finished, what nobody has touched for 90 days and what an app only recommends stay out of the row.

## Install

It needs a launcher built from this repository with `cool_glass`, on the same computer: the launcher asks only an add-on
signed with its own key, and the add-on answers nobody else, since what is watched on a TV is private. Build it like the
launcher (JDK 17, Android SDK 34):

```sh
cd addons/home-feed
./gradlew assembleRelease        # gradlew.bat assembleRelease in a Windows Command Prompt
adb -s <tv ip>:5555 install -r app/build/outputs/apk/release/app-release.apk
```

Then switch on what you want in Launcher settings. The first row of other apps' things makes Android ask whether this
app may read the TV's list, and the weather asks for the city. Where the TV's own dialog does not come up, the same is
given from a computer:

```sh
adb -s <tv ip>:5555 shell pm grant io.github.fiskk.homefeed android.permission.READ_TV_LISTINGS
```

To remove it: `adb -s <tv ip>:5555 uninstall io.github.fiskk.homefeed`. Home goes back to what it was.

## Permissions

| Permission | Why |
|---|---|
| `INTERNET` | [Open-Meteo](https://open-meteo.com/) for the weather and the search for the city, and each picture from the address its app published. |
| `READ_TV_LISTINGS` | To read what other apps have put on the TV's lists. Asked for on screen. |

## What goes out, and when

- **To Open-Meteo**, which asks for no account: the letters typed in the search, then the city's latitude and longitude
  rounded to two decimals, about a kilometre. The weather is fetched when Home is on screen, or the clock is, and what is
  known is older than 25 minutes.
- **To the servers of the apps on the TV**, such as Crunchyroll's: a request for each picture, once. They are kept in the
  app's cache, 240 at most, as tall as Home draws them.
- Nothing about the TV, no list of what is watched, no telemetry. Requests say `HomeFeed/1.0` and not the TV's model.

It has no service, no alarm and nothing that runs in the background: it works only while it is being asked.

## The weather

Codes and forecast are Open-Meteo's default blend. Rain is announced when an hour of the next 12 has a chance of 50% or
more, and not while it is already raining. Degrees are Celsius, or Fahrenheit for a city where people use them; the city's
screen has the other one.

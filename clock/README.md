# Sidephone Clock

Alarms, a timer, a stopwatch and a world clock for the Sidephone SP-01. It follows [docs/design-rules.md](../docs/design-rules.md) and has no internet access.

- **Alarms:** type the time and press `#`, then pick AM or PM. An alarm can repeat on any days, and have a name and its own sound.
- **Ringing:** `5` stops and `0` snoozes for 9 minutes. It stops by itself after 10 minutes and leaves a "Missed alarm" notification.
- **Timer:** `5` pauses. `0` adds a minute while it runs, and resets it while it is paused.
- **Stopwatch:** `5` starts and stops, `0` counts a lap or resets.
- **World clock:** `0` adds a city by the keys of its name.

## Install

    ./gradlew :clock:assembleDebug
    adb install -r clock/build/outputs/apk/debug/clock-debug.apk

The tests save a picture of each screen in `clock/build/screens`.

## Access

Alarms need to be allowed on top of other apps. Kiosk mode hides Android's own full-screen alerts, so this is how the ringing screen opens. The Alarms screen asks for it. The same from a computer:

    adb shell appops set org.sidephone.clock SYSTEM_ALERT_WINDOW allow

## How ringing works

`Clock.kt` gives Android the next alarm with `setAlarmClock`, which also rings while the phone sleeps. `Due` receives it, `RingService` plays the sound and `RingActivity` shows the screen. Everything is saved in storage that can be read before the PIN is entered, so alarms are planned again right after a restart.

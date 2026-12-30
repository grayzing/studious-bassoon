# Sidephone launcher

A home screen, lock screen and pull-down for the Sidephone SP-01 (Android 12, 480 × 640). It follows [docs/design-rules.md](docs/design-rules.md).

- **Home:** every app, A to Z, five at a time. `1`–`5` open, `7` and `9` turn pages, `0` finds, `#` opens notifications.
- **Lock screen:** clock, notifications and an optional photo. While something plays it shows the title and cover, with `4` back, `5` play or pause and `6` forward. Unlock always hands over to Android's own PIN screen.
- **Pull-down:** notifications, Wi-Fi, light and sound. While something plays, `4` `5` `6` control it and `8` switches to the other controls.
- **Pull-down in other apps and kiosk mode:** need the Device Owner role (below).

## Build, test and install

    ./gradlew assembleDebug testDebugUnitTest
    adb install -r app/build/outputs/apk/debug/app-debug.apk

The tests save a picture of each screen in `app/build/screens`.

## Access

The launcher's Setup screen shows what is missing. The same from a computer:

    adb shell cmd package set-home-activity org.sidephone.launcher/.HomeActivity
    adb shell cmd notification allow_listener org.sidephone.launcher/org.sidephone.launcher.Notes
    adb shell appops set org.sidephone.launcher SYSTEM_ALERT_WINDOW allow

## Device Owner

    adb shell dpm set-device-owner org.sidephone.launcher/.Admin

Android refuses this while the phone has accounts. Back up the apps that own them (Signal clients above all) before disabling or removing anything. Uninstalling the launcher is not possible until the role is given up in Settings, Kiosk mode, Setup, Device Owner.

Accounts can stay if the apps that own them are disabled while the role is set, then enabled again:

    adb shell pm disable-user --user 0 <package>
    adb shell dpm set-device-owner org.sidephone.launcher/.Admin
    adb shell pm enable <package>

This worked on Android 12 with a Molly-based Signal client and microG, and no account was lost.

Kiosk mode keeps `LOCK_TASK_FEATURE_KEYGUARD` on. Without it, Android turns the PIN screen off.

Android also stops sounding and vibrating for notifications while its shade is off or in kiosk mode. `Alerts.kt` does that instead.

## Top edge

Android's status bar takes touches at the very top of the screen, so inside apps the swipe has to start just below it. Turning on "Launcher top edge" in Android's accessibility settings (Setup, Top edge) puts the strip above the status bar. The service asks for no events and can't read the screen.

## Not yet tested on a phone

Giving up Device Owner.

## Licence

GNU AGPL v3 (see [LICENSE](LICENSE)). If you give the app to someone, you must also give them this source. The Inter font is under the SIL Open Font License (`INTER-LICENSE.txt`).

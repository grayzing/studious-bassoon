# Sidephone apps

Apps for the Sidephone SP-01 (Android 12, 480 × 640) that look and work alike. They all follow [docs/design-rules.md](docs/design-rules.md), including its keypad shortcuts.

| Folder | What it is |
|---|---|
| [launcher](launcher/README.md) | Home screen, lock screen and pull-down |
| [clock](clock/README.md) | Alarms, timer, stopwatch and world clock |
| [ui](ui) | What the apps share: colours, Inter, icons, rows, buttons, menus, and keypad and screen handling |

## Build and test

    ./gradlew assembleDebug testDebugUnitTest

## Add an app

1. Make a folder with a `build.gradle.kts` like the launcher's, including `implementation(project(":ui"))`, and add it to `settings.gradle.kts`.
2. Use `@style/App` as its theme.
3. Extend `ScreenActivity`, and make each screen a `Screen` or a `MenuScreen`. List what the screens show in `watched`, so that they redraw when it changes. A screen with a text field sets `writes`, which gives the keyboard app every key.

## Licence

GNU AGPL v3 (see [LICENSE](LICENSE)). If you give an app to someone, you must also give them this source. The Inter font is under the SIL Open Font License (`ui/INTER-LICENSE.txt`).

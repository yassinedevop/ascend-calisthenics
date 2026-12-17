# Ascend — calisthenics RPG (Android)

A home-workout app that turns bodyweight training into an anime-style RPG. No equipment needed.

- **Daily quests** that rotate Push / Legs / Core / Full Body plus a cardio finisher, scaled to your level and difficulty
- **41 bodyweight exercises** with harder progressions unlocking as you level up, each with an animated demo, form cues, common mistakes and a link to real videos
- **Monsters** you defeat by logging reps, a penalty boss for missed days, rest days, streaks
- **XP, levels, ranks E→S, stats**, loot chests, inventory, trophies, bestiary
- Rep counter, hold timer, rest timer, daily reminder, synthesized sound effects

Built with Kotlin + Jetpack Compose. Data is stored locally on the device.

## Install on your phone

1. On your Android phone (Android 8.0 or newer), open the [latest release](https://github.com/yassinedevop/ascend-calisthenics/releases/latest) and download `ascend.apk`.
2. Open the downloaded file. If Android asks, allow your browser or file manager to **install unknown apps**.
3. Tap **Install**, then open **Ascend**.

The app works offline and keeps all your data on the phone. To update, install the newer APK from Releases over the old one; your progress is kept.

## Build

Requirements: JDK 17+ and the Android SDK (platform 37.2, build-tools 36).

```bash
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
./gradlew assembleRelease          # app/build/outputs/apk/release/app-release.apk
./gradlew testDebugUnitTest        # game-logic tests
adb install -r app/build/outputs/apk/release/app-release.apk
```

## Art

Illustrations were generated separately and keyed out with `tools/cutout.py`
(flat green/magenta background → transparent WebP). Display font: Dela Gothic One (SIL OFL, see `licenses/`).

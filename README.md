# Ascend — calisthenics RPG (Android)

![Ascend: calisthenics RPG for Android](docs/showcase.png)

A home-workout app that turns bodyweight training into an anime-style RPG. No equipment needed.

<p align="center">
  <img src="docs/demo.webp" width="300" alt="Ascend demo: registration, defeating today's monster, loot, status and an exercise demo">
</p>
<p align="center"><a href="docs/demo.mp4">Full demo video (MP4, 84 s)</a> · <a href="https://github.com/yassinedevop/ascend-calisthenics/releases/latest">Download the app</a></p>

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

**Backups:** Setup → Backup → Export saves your progress to a file. After reinstalling or on a new phone, tap **Have a backup? Restore it** on the welcome screen (or Setup → Backup → Import).

## Build

Requirements: JDK 17+ and the Android SDK (platform 37.2, build-tools 36).

Release builds are signed with the key configured in `~/.gradle/gradle.properties`
(`ASCEND_KEYSTORE`, `ASCEND_KEYSTORE_PASSWORD`, `ASCEND_KEY_ALIAS`, `ASCEND_KEY_PASSWORD`).
Without those properties they fall back to your local debug key.

```bash
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
./gradlew assembleRelease          # app/build/outputs/apk/release/app-release.apk
./gradlew testDebugUnitTest        # game-logic tests
adb install -r app/build/outputs/apk/release/app-release.apk
```

## Art

Illustrations were generated separately and keyed out with `tools/cutout.py`
(flat green/magenta background → transparent WebP).
The showcase banner is built from app screenshots with `tools/showcase.py`. Display font: Dela Gothic One (SIL OFL, see `licenses/`).

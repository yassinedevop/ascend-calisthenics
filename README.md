# Ascend — calisthenics RPG (Android)

A home-workout app that turns bodyweight training into an anime-style RPG. No equipment needed.

- **Daily quests** that rotate Push / Legs / Core / Full Body plus a cardio finisher, scaled to your level and difficulty
- **41 bodyweight exercises** with harder progressions unlocking as you level up, each with an animated demo, form cues, common mistakes and a link to real videos
- **Monsters** you defeat by logging reps, a penalty boss for missed days, rest days, streaks
- **XP, levels, ranks E→S, stats**, loot chests, inventory, trophies, bestiary
- Rep counter, hold timer, rest timer, daily reminder, synthesized sound effects

Built with Kotlin + Jetpack Compose. Data is stored locally on the device.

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

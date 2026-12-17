# Between the Lines

A guessing game for 2–6 people with Android phones. One player sees a hidden spot on a scale and gives a clue. The group guesses where it is.

## Play

Turn on Bluetooth and Wi-Fi. One player taps **Host a room**. Everyone else taps **Find a nearby room** and checks that the pairing codes match. The game works offline on phones with Google Play services.

## Build

Install Android SDK 36 and run `./gradlew :app:assembleDebug` with Java 17 or newer. Gradle downloads a JDK 17 compiler if needed. The APK goes in `app/build/outputs/apk/debug/`.

Run `./scripts/check-game.sh` to test the game rules.

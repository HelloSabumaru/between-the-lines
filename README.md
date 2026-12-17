# Between the Lines

A guessing game for 2–6 people on one or more Android phones. One player sees a hidden spot on a scale and gives a clue. The group guesses where it is.

## Play

- **One phone.** Tap **Play on one phone** and pass the phone when prompted.
- **Nearby phones.** Turn on Bluetooth and Wi-Fi. One player taps **Host a room**. Everyone else taps **Find a nearby room** and checks that the pairing codes match. Nearby play uses Google Play services.

## Build

On 64-bit x86 Linux, run `./scripts/build-apk.sh` to install the Android SDK and build the APK. Review the SDK license if prompted. On other platforms, install Android SDK 36 and Build Tools 36.0.0, then run `./gradlew :app:assembleDebug`.

Use Java 17 or newer. Gradle downloads a JDK 17 compiler if needed. The APK goes in `app/build/outputs/apk/debug/`.

Run `./scripts/check-game.sh` to test the game rules.

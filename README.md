# Between the Lines

A guessing game for 2–6 people with Android phones. One player sees a hidden spot on a scale and gives a clue. The group guesses where it is.

## Play

Turn on Bluetooth and Wi-Fi. One player taps **Host a room**. Everyone else taps **Find a nearby room** and checks that the pairing codes match. The game works offline on phones with Google Play services.

## Build

Open the project in Android Studio with JDK 17+ and Android SDK 36. Run `./gradlew :app:assembleDebug` to build the APK.

Run `./scripts/check-game.sh` to test the game rules.

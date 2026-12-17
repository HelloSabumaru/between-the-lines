plugins {
    id("com.android.application") version "9.1.1" apply false
    // Keep the built-in Kotlin compiler compatible with Nearby's Kotlin 2.4 metadata.
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
}

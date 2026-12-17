# Android releases

- Before publishing an updated APK, bump `versionName` and increment `versionCode` in `app/build.gradle.kts`.
- Verify that the signed APK reports the new version and uses the same signing key as the previous release.
- Publish the APK under a new Git tag and GitHub release matching `v<versionName>`. Keep existing release assets and tags intact so Obtainium can detect the update.

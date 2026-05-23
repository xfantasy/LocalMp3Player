# Release Build Guide (Google Play)

This project is configured to use a local `key.properties` file for release signing.

## 1) One-time setup

1. Create your release keystore (`.jks`) in Android Studio:
   - `Build` -> `Generate Signed Bundle / APK` -> `Android App Bundle`
   - Create key store and save it in a safe location.
2. In project root, copy:
   - `key.properties.example` -> `key.properties`
3. Fill `key.properties`:

```properties
storeFile=/absolute/path/to/your-release-key.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=YOUR_KEY_ALIAS
keyPassword=YOUR_KEY_PASSWORD
```

`key.properties` is ignored by git and must stay local.

## 2) Every release

1. Update version in `app/build.gradle.kts`:
   - `versionCode`: increment by 1
   - `versionName`: update (example `1.1.0`)
2. Build AAB:

```bash
./gradlew :app:bundleRelease
```

Output:

`app/build/outputs/bundle/release/app-release.aab`

3. Upload `app-release.aab` to Google Play Console:
   - Internal testing first
   - Then production rollout

## 3) Quick local checks before upload

```bash
./gradlew :app:compileDebugKotlin :app:testDebugUnitTest
```

If you want to verify release build locally:

```bash
./gradlew :app:bundleRelease
```

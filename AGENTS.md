# AB-Music-Player

Android music player app (`com.bhandari.music`, namespace `com.music.player.bhandari.m`) with two Gradle modules: `:app` and `:dialogs` (local fork of `material-dialogs`).

## Build & Verification

- **Toolchain:** JDK 17, Gradle 8.13, AGP 8.13.1, Kotlin 2.2.0 (`minSdk 24`, `compileSdk 36`, `targetSdk 36`).
- **Unit tests:** `./gradlew :app:testDebugUnitTest`
- **Debug build:** `./gradlew :app:assembleDebug`
- **Secret / gitignored files:** `app/google-services.json` and `keystore.properties` are not checked into git (CI injects them on the `release` branch). Local `:app:assembleDebug` requires `app/google-services.json`.
- **Do not run `:app:bundleRelease` locally** unless intending to bump versions: `app/build.gradle` auto-increments and overwrites `app/version.properties` whenever `:app:bundleRelease` is invoked.
- **Keep Gradle compatibility flags intact:** Do not remove `android.enableJetifier=true`, `android.nonFinalResIds=false`, or `android.nonTransitiveRClass=false` in `gradle.properties` — `:dialogs`, ButterKnife 10, and legacy support dependencies rely on them.

## Branching & Releases

- Default development branch is `development`.
- Pushing to `release` triggers `.github/workflows/android_deploy.yml`, which builds the AAB and uploads it to the Google Play `internal` track.

## Codebase Conventions

- **Language:** Predominantly Java (`app/src/main/java`, with only a few Kotlin activities). Match the language of the file/package you edit; do not rewrite existing Java classes to Kotlin unless asked.
- **Core singletons & state:**
  - `MyApp` holds global `Context`, `SharedPreferences`, `PlayerService` reference, lock state, and `selectedThemeId`.
  - `MusicLibrary` and `PlaylistManager` manage media metadata and playlists.
  - `PlayerService` handles playback, foreground notification, media buttons, and equalizer state; UI communicates with it via `LocalBroadcastManager` and `Constants.ACTION`.
- **ProGuard / R8:** Release builds enable `minifyEnabled` and `shrinkResources`. When adding or renaming classes serialized with Gson (like `EqualizerSetting`, `ArtistInfo`, `Lyrics`), keep `app/proguard-rules.pro` updated.
- **Legacy libraries:** Glide is pinned to `3.7.0`, OkHttp to `2.7.5`, and ButterKnife to `10.2.3`. Do not upgrade major library versions or `compileSdk`/`targetSdk` unless explicitly requested.

## Testing Conventions

- Write JVM unit tests under `app/src/test/java/` using JUnit 4 + Robolectric 4.14.1 (`@RunWith(RobolectricTestRunner.class)`, `@Config(sdk = 35)`). `includeAndroidResources = true` is enabled.
- Always clean up static/singleton state (`MyApp.getPref()`, `MusicLibrary.getInstance()`, adapters, etc.) in `@Before` and `@After` so tests stay isolated.

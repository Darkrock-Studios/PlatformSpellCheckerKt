# PlatformSpellChecker - Kotlin Multiplatform Spell Checker

## Project Overview
A Kotlin Multiplatform project demonstrating platform-specific spell checking functionality with a shared Compose Multiplatform UI.

## Tech Stack
- **Language**: Kotlin
- **Build System**: Gradle with Kotlin DSL
- **UI Framework**: Compose Multiplatform
- **Architecture**: MVVM (Model-View-ViewModel)
- **State Management**: StateFlow
- **Dependency Injection**: Koin (Multiplatform)
- **Platforms**: Android, iOS, Desktop (JVM), Desktop (Kotlin/Native: `macosArm64`, `linuxX64`, `linuxArm64`, `mingwX64`)

## Project Structure

```
PlatformSpellChecker/
├── PlatformSpellChecker/          # KMP Library Module
│   ├── build.gradle.kts
│   └── src/
│       ├── commonMain/            # Expect declarations
│       ├── androidMain/           # Android actual implementation
│       ├── iosMain/               # iOS actual implementation
│       ├── sharedDesktopMain/     # Desktop actuals shared by the JVM and Kotlin/Native
│       ├── desktopMain/           # JVM desktop backends (JNA)
│       ├── nativeDesktopMain/     # Shared by the native desktop backends below
│       ├── macosMain/             # NSSpellChecker
│       ├── linuxMain/             # Hunspell, loaded with dlopen
│       └── mingwMain/             # ISpellChecker COM API
│
├── exampleApp/                    # Compose Multiplatform example (KMP library + desktop app)
│   ├── build.gradle.kts
│   └── src/
│       ├── commonMain/            # Shared UI and ViewModel
│       ├── desktopMain/           # Desktop app entry point
│       └── iosMain/               # iOS entry point
│
├── androidApp/                    # Android application module (depends on exampleApp)
│   ├── build.gradle.kts
│   └── src/main/                  # Activity, Application, manifest, resources
│
├── gradle/
│   └── libs.versions.toml         # Version catalog
├── build.gradle.kts               # Root build file
└── settings.gradle.kts            # Module includes
```

## Module Details

### PlatformSpellChecker (KMP Library)

A Kotlin Multiplatform library providing spell checking functionality.

#### Common API (`commonMain`)
- **PlatformSpellChecker.kt** - Expect class declaration
    - `suspend fun performSpellCheck(text: String): List<SpellingCorrection>` - Check sentences
    - `suspend fun checkWord(word: String, maxSuggestions: Int = 5): WordCheckResult` - Check a single word. Returns
      `CorrectWord` when correct, otherwise `MisspelledWord` with up to `maxSuggestions` suggestions (may be empty).
    - `suspend fun addToDictionary(word, scope = AppLocal)` / `removeFromDictionary(word, scope)` /
      `suspend fun ignoreWord(word)` - Custom user-dictionary management. `DictionaryScope.AppLocal` is in-memory
      for the lifetime of this checker (caller persists via `userDictionary(): Set<String>`).
      `DictionaryScope.System` uses the native learn API: OS-wide on iOS/macOS, per-user/language on Windows,
      per-user file on Linux (Hunspell). Android has no native learn API and falls back to AppLocal.
      Windows basic `ISpellChecker` does not expose remove, so `removeFromDictionary(_, System)` is a no-op there.
    - `suspend fun setUserDictionary(words: Collection<String>)` - Atomically replaces the AppLocal set
      and clears session ignores. Use to swap dictionary contexts without recreating the checker. Does
      not touch `System` entries; does not clear native platform-level session ignores.
- **DictionaryScope.kt** - `AppLocal` vs `System` selector for the dictionary mutation methods above.
- **UserDictionary.kt** - Internal helper that backs the app-local set with case-insensitive,
  thread-safe storage shared by every platform actual.

#### Android Implementation (`androidMain`)
- **PlatformSpellChecker.android.kt** - Actual implementation using Android's TextServicesManager
  - Uses `SpellCheckerSession` for spell checking
  - Tracks concurrent operations with cookies and ConcurrentHashMap
  - Supports both word-level and sentence-level spell checking

#### Desktop Implementation (`sharedDesktopMain`)
- **PlatformSpellChecker.sharedDesktop.kt** - Actual implementation for the JVM and Kotlin/Native,
  delegating to a `NativeSpellChecker` from `NativeSpellCheckerFactory`
- Backends: NSSpellChecker on macOS, Hunspell on Linux, `ISpellChecker` on Windows. The JVM ones in
  `desktopMain` use JNA; the native ones use the Kotlin/Native platform libraries, without cinterop

### exampleApp (Compose Multiplatform App)

A sample application demonstrating the PlatformSpellChecker library. It is a KMP library on
Android (`com.android.kotlin.multiplatform.library`); the Android app itself lives in `androidApp`
because the KMP plugin no longer supports `com.android.application` in the same module.

#### Shared Code (`commonMain`)
- **App.kt** - Main composable entry point with Koin integration
- **SpellCheckViewModel.kt** - ViewModel managing UI state
  - `TabUiState` - Data class with text, suggestions, and loading state
  - `wordTabState` / `sentenceTabState` - StateFlows for each tab
- **ui/SpellCheckContent.kt** - Main container with PrimaryTabRow navigation
- **ui/WordCheckTab.kt** - Single word checking tab with adaptive layout
- **ui/SentenceCheckTab.kt** - Sentence checking tab with adaptive layout
- **ui/theme/** - Material 3 theming (Color.kt, Theme.kt, Type.kt)

#### Android (`androidApp` module)
- **MainActivity.kt** - Android Activity hosting the Compose UI
- **SpellCheckApplication.kt** - Application class initializing Koin
- **AndroidManifest.xml** - App manifest
- **res/** - Android resources (icons, themes, strings)

#### Desktop (`desktopMain`)
- **Main.kt** - Desktop application entry point
  - Creates window with Compose UI
  - Initializes Koin with desktop module

## Building and Running

### Android
```bash
./gradlew :androidApp:assembleDebug
# Or run from Android Studio
```

### Desktop
```bash
./gradlew :exampleApp:run
# Or create distributable:
./gradlew :exampleApp:packageDistributionForCurrentOS
```

## How It Works

### Word Check Flow
1. User enters a word in the "Word" tab
2. ViewModel calls `spellChecker.checkWord()`
3. Platform implementation performs spell check
4. Results displayed: suggestions if misspelled, or an empty list if the word is correct

### Sentence Check Flow
1. User enters text in the "Sentence" tab
2. ViewModel calls `spellChecker.performSpellCheck()`
3. Platform implementation checks each word
4. Results show misspelled words with suggestions: "'word' → 'suggestion'"

## Key Features
- **Kotlin Multiplatform**: Share business logic across platforms
- **Compose Multiplatform**: Single UI codebase for Android and Desktop
- **Expect/Actual Pattern**: Platform-specific implementations with common API
- **Adaptive Layouts**: UI adjusts for landscape/portrait orientation
- **Reactive UI**: StateFlow ensures automatic UI updates
- **Dependency Injection**: Koin for clean architecture

## Dependencies (libs.versions.toml)
- Kotlin 2.4.21
- Compose Multiplatform 1.12.2
- Koin 4.2.2 (Multiplatform)
- Lifecycle ViewModel 2.11.0 (Multiplatform)
- Kotlinx Coroutines 1.11.0
- AGP 9.5.2, Gradle 9.9.2

# FonkyWatch

An alarm and clock app for Android phones, written in Kotlin with Jetpack Compose and Material 3.

**Status:** early development. The code is still the Android Studio starter project. The planned work, including alarms, stopwatch, timer and clock, is on the [Trello board](https://trello.com/b/GAQseK7a/android-functionality).

## Contents

- [Getting started](#getting-started)
- [Workflow](#workflow)
- [Code best practices](#code-best-practices)
- [Pull request checklist](#pull-request-checklist)
- [References](#references)

## Getting started

You need a version of Android Studio that supports Android Gradle plugin 9.5, the Android SDK for API 37, and a phone or emulator with Android 7.0 (API 24) or later.

```bash
git clone https://github.com/andres-fonky/watch_android.git
```

Open the folder in Android Studio, let Gradle sync, and run the `app` configuration. From a terminal:

| Command | What it does |
|---|---|
| `./gradlew assembleDebug` | Builds the debug APK |
| `./gradlew testDebugUnitTest` | Runs the unit tests |
| `./gradlew connectedDebugAndroidTest` | Runs the tests that need a device or emulator |
| `./gradlew lintDebug` | Runs Android Lint |

On Windows, use `gradlew.bat`.

### Automatic checks

GitHub Actions builds the debug APK and runs the unit tests and Lint on every pull request and every change to `main`. The steps are in `.github/workflows/android.yml`. If one fails, the pull request shows a failed check.

To download the APK, open the run in the repository's **Actions** tab and look under **Artifacts**. The tests that need a device or emulator do not run there.

## Workflow

### Rules

1. **Every Trello card gets its own new branch in GitHub.**
2. **Never push directly to `main`.**
3. **Always create a pull request to merge a branch into `main`.**
4. **Claude may always push to any branch except `main`, and may open pull requests.** Claude never merges. andres does that.

### From card to merge

1. Pick a Trello card and check the cards it depends on. Before starting, move it to **Doing**, and move any other card there whose pull request is merged to **Done**. Claude does this at the start of every task.
2. Create a branch from an up-to-date `main`. Name it `feature/<card number>-<short-name>`, using the number in the card's URL:

   ```bash
   git switch main
   git pull
   git switch -c feature/2-idiomas
   ```

3. Make small commits that each do one thing. Write every commit message as `<type>: <description of the commit>`:

   | Type | Use it for | Example |
   |---|---|---|
   | `feat` | New functionality | `feat: add Spanish strings` |
   | `fix` | A bug fix | `fix: keep the selected tab after rotation` |
   | `chore` | Maintenance, such as setup, dependencies, refactoring and documentation | `chore: update the Compose BOM` |

4. Go through the [pull request checklist](#pull-request-checklist).
5. Push the branch: `git push -u origin feature/2-idiomas`. Push later changes, such as review fixes, to the same branch.
6. Open a pull request into `main`. Link the Trello card, say what changed and how it was tested, and add screenshots for visual changes.
7. andres reviews and merges it, then deletes the branch.

Keep each pull request to its card. If you find other work on the way, create another card.

## Code best practices

These apply to all new code. Add a library when a card first needs it, not before.

### Architecture

- Separate the **UI layer** (composables and ViewModels) from the **data layer** (repositories and data sources). Add a domain layer only when logic is complex or shared by several ViewModels.
- Send state down and events up. The UI shows state and reports what the user did. It does not change data itself.
- Give each screen one ViewModel that exposes a single `uiState` as a `StateFlow`. Collect it with `collectAsStateWithLifecycle()`.
- Read and write data only through repositories. The UI never touches a database or `AlarmManager` directly.
- Never keep an `Activity`, a `Context` or `Resources` in a ViewModel.
- Pass dependencies in through the constructor, so that tests can replace them.
- Keep one activity, and make each screen a composable.

```kotlin
data class AlarmsUiState(
    val alarms: List<Alarm> = emptyList(),
    val isLoading: Boolean = true,
)

class AlarmsViewModel(
    private val repository: AlarmRepository,
) : ViewModel() {

    val uiState: StateFlow<AlarmsUiState> = repository.getAlarmsStream()
        .map { AlarmsUiState(alarms = it, isLoading = false) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AlarmsUiState())

    fun setAlarmEnabled(id: Long, enabled: Boolean) {
        viewModelScope.launch { repository.setEnabled(id, enabled) }
    }
}
```

### Kotlin

- Follow the official Kotlin code style, already set in `gradle.properties`.
- Prefer `val`, immutable data classes and read-only collections.
- Avoid `!!`. Handle the null case, or use `requireNotNull` with a clear message.
- Use sealed types for a fixed set of states, and keep `when` exhaustive without an `else`.
- Launch coroutines from a lifecycle-aware scope, never `GlobalScope`. Inject dispatchers instead of hardcoding them.
- Do not swallow exceptions. In coroutines, always let `CancellationException` through.

### Jetpack Compose

- Split each screen in two: one composable that gets the ViewModel, and one that only takes state and callbacks. The second can be previewed and tested.
- Hoist state to the lowest common parent that needs it. Use `rememberSaveable` for UI state that must survive rotation.
- Give reusable composables a `modifier: Modifier = Modifier` parameter as the first optional one, and apply it to the root element.
- Never do side effects in a composable's body. Use event callbacks or effects such as `LaunchedEffect`.
- Give lazy list items a stable `key`, such as the alarm id.
- Take colors and text styles from `MaterialTheme`. Do not hardcode them in screens.
- Add a `@Preview` for each important state: empty, with data, and large text.

### Languages and text

- **The app starts in the phone's language.** If that language is not available, it uses English.
- Put every visible text in `res/values/strings.xml` (English) and its translation in the matching folder, such as `res/values-es/strings.xml`. This includes icon descriptions. When you add a language, also add it to `localeFilters` in `app/build.gradle.kts` and to `APP_LANGUAGES` in `LanguageRepository.kt`.
- Never build a sentence by joining strings. Use placeholders, and `plurals` for quantities.
- Do not set a language in code at startup. Change it only when the user picks one in the app.
- Format dates and times for the user's locale, and follow the phone's 12 or 24 hour setting.

### Alarms and time

- Schedule user alarms with `AlarmManager.setAlarmClock()`. Do not use WorkManager or a coroutine `delay` for them.
- Declare `USE_EXACT_ALARM` for Android 13 and later, and `SCHEDULE_EXACT_ALARM` with `maxSdkVersion="32"` for Android 12. On Android 12, check `canScheduleExactAlarms()` before scheduling.
- Schedule alarms again after a reboot, because Android clears them on shutdown. Recalculate them when the time or time zone changes.
- Ask for the notification permission (Android 13 and later) when the user creates an alarm, not at launch. On Android 14 and later, check `canUseFullScreenIntent()`. Tell the user if a missing permission means an alarm may not be seen.
- Use `java.time` for dates and times. It needs [core library desugaring](https://developer.android.com/studio/write/java8-support#library-desugaring), because the app supports API 24 and 25.
- Measure elapsed time with `SystemClock.elapsedRealtime()`, not the wall clock, which the user can change.
- Pass a `Clock` into code that needs the current time, so that tests can control it.

### Accessibility

- Make touch targets at least 48 × 48 dp.
- Give meaningful icons a `contentDescription`. Use `null` for decorative ones.
- Keep a contrast of at least 4.5:1 for normal text, and do not rely on color alone.
- Use `sp` for text. Check screens with a large font size and with TalkBack.

### Security and privacy

- Never commit keys, passwords, keystores or `local.properties`. This repository is public.
- Request only the permissions a feature needs, when it needs them.
- Set `android:exported="false"` on every component that other apps do not need to open.
- Use `PendingIntent.FLAG_IMMUTABLE` unless the intent must be mutable.
- Do not log personal data, such as alarm labels.

### Dependencies and performance

- Declare every library version in `gradle/libs.versions.toml`, and Compose versions through the Compose BOM.
- Use stable releases, and update dependencies in their own pull request.
- Keep disk and database work off the main thread.
- Test the release build before publishing, because R8 optimizes it and it can behave differently from debug.

### Tests

- Unit test ViewModels, repositories and all date and time calculations. Include midnight, the end of the week and daylight saving changes.
- Use Compose UI tests for the main user flows.
- Prefer simple fakes, such as `FakeAlarmRepository`, to mocks.
- When fixing a bug, first add a test that fails because of it.

## Pull request checklist

- [ ] The branch belongs to one Trello card, and the pull request links it
- [ ] The card's acceptance criteria are met
- [ ] The app builds, and unit tests and Lint pass
- [ ] New logic has tests
- [ ] Visible text is in the string files, in every supported language
- [ ] Visual changes were checked on a small screen and with large text
- [ ] There are no secrets, commented-out code or leftover debug logs

## References

- [Recommendations for Android architecture](https://developer.android.com/topic/architecture/recommendations)
- [Compose component API guidelines](https://github.com/androidx/androidx/blob/androidx-main/compose/docs/compose-component-api-guidelines.md)
- [Compose performance](https://developer.android.com/develop/ui/compose/performance)
- [Per-app language preferences](https://developer.android.com/guide/topics/resources/app-languages)
- [Schedule alarms](https://developer.android.com/develop/background-work/services/alarms)
- [Full-screen intent limits](https://source.android.com/docs/core/permissions/fsi-limits)

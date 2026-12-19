# SkyShell

**A local-first Android music player built for people who still keep their music on-device.**

SkyShell is a native Android application written in Kotlin with Jetpack Compose and AndroidX Media3. It focuses on dependable local playback, a clean and customizable interface, synchronized lyrics, Android Auto integration, and private, on-device listening analytics.

I started building SkyShell because I wanted a music player that treats a downloaded music collection as a first-class library, rather than a fallback for streaming. It has since grown into an independent software engineering project covering media playback, Android service lifecycles, UI design, local data management, performance optimization, and automated quality assurance.

| Project | Status |
| --- | --- |
| Stable development release | v0.9.0 |
| Current development milestone | v1.0 |
| Stabilized v1.0 baseline | Phase 12 |
| Current engineering work | Phase 13A.1 — playback qualification and audio transitions |
| Platform | Android 8.0+ (API 26+) |
| Developer | Skylar Ray / Caelivern |

> **Development status — December 19, 2026:** v1.0 is in active development, not a final public release. The sections below describe both the existing stable player and the newer v1.0 development work. Feature availability and test results depend on the branch and revision checked out.

## Features

### Local library and queue management

- Scan audio stored on the device through Android MediaStore.
- Maintain a persistent library independent of the active playback queue.
- Reorder, remove, or clear tracks in Up Next without altering the library.
- Retain playback preferences and shuffle behavior across sessions.
- Exclude non-music audio such as ringtones, alarms, notifications, recordings, and podcasts from library scans.

The library is your music collection. The queue is what you intend to play next. Changing one should never accidentally destroy the other.

### Playback and audio

- AndroidX Media3 playback with media notifications and lock-screen controls.
- Shuffle, repeat, gapless playback, and adjustable crossfade.
- ReplayGain track and album gain modes with clipping protection.
- Playback service recovery and controller reconnection.
- Audio-focus, incoming-call, Bluetooth, and headphone-disconnection handling.

Playback reliability takes priority over additional features. The current development phase is specifically focused on quantifying and resolving the remaining audio-transition issues; see [Known limitations](#known-limitations).

### Synchronized lyrics

SkyShell supports local `.lrc` files without requiring an online lyrics service.

In **Settings → Lyrics**, select the folder containing your lyric files using Android's document picker. The application retains read access across launches and matches files using track-title and artist metadata.

The lyrics system supports:

- Timestamped lines and multiple timestamps on one line.
- Tolerant handling of malformed timestamps.
- Flexible title and artist filename matching.
- Automatic scrolling synchronized with playback position.

### Android Auto

SkyShell integrates with Android Auto through Media3's media library service and playback session.

Supported functionality includes library browsing, search, playback controls, queue integration, album artwork, and current-track metadata. Android Auto has also been used in real-world playback testing.

For development or sideloaded versions, Android Auto may require **Unknown sources** in its developer settings and SkyShell to be enabled under **Customize launcher**.

### Personalization

SkyShell is designed to give users control over how their music player looks and feels without compromising playback stability.

Existing options include a dark glass / smoky-glass interface, configurable song-change and navigation animations, Reduce Motion, adjustable fonts, and configurable album-art shapes, sizes, and accent-colored borders.

Built-in accent themes include:

| Theme | Accent |
| --- | --- |
| Ice | Cool, light accent |
| Glacier | Cool blue accent |
| Forest Green | Green accent |
| Nova Purple | `#A970FF` |
| Isabella Red | `#A6192E` |

The active accent is shared throughout the interface, including controls, selected states, and artwork borders.

The v1.0 development baseline expands personalization with:

- Vesper Nexus icon collection.
- Additional font choices and local TTF/OTF font imports.
- Custom HEX accents and adaptive colors based on album artwork.
- Gradient and glass appearance settings.
- Appearance presets and more consistent settings layouts.

### Listening history and Insights (v1.0 development)

SkyShell's Insights system is designed around listening data that stays on your own device.

- Persistent SQLite-backed listening history.
- Qualified play and natural-completion tracking, with safeguards against duplicate transitions and incorrect crossfade attribution.
- Daily and monthly listening statistics.
- Song, artist, and album rankings.
- Searchable, paginated listening history, recaps, and generated playlists.
- Export and restoration of listening history.
- Controls to disable or delete listening history.

The history subsystem measures playback using elapsed, monotonic time rather than simply counting every time a song is opened or skipped. Analytics queries are cached to reduce unnecessary database work.

## Architecture

SkyShell separates playback ownership, presentation, and local data management so that opening a screen, navigating the library, or changing a visual preference does not have to rebuild the playback state.

```mermaid
flowchart TB
    UI["Jetpack Compose UI"]
    Controller["Media controller connection"]
    Session["Media3 session / playback service"]
    Engine["Playback, crossfade and ReplayGain"]
    Library["MediaStore local library"]
    History["SQLite listening history"]
    Lyrics["Local LRC files / SAF"]
    Cache["Bounded artwork cache"]
    Prefs["App preferences"]
    Auto["Android Auto / system media controls"]

    UI --> Controller --> Session --> Engine
    Session --> Library
    Session --> History
    UI --> History
    UI --> Library
    UI --> Lyrics
    UI --> Cache
    UI --> Prefs
    Auto <--> Session
```

*Conceptual architecture diagram; components are logical responsibilities rather than an exact source-file inventory.*

| Subsystem | Engineering approach |
| --- | --- |
| User interface | Kotlin and Jetpack Compose; state-driven presentation and configurable themes |
| Playback | Media3 service/session ownership, media controller connection and recovery |
| Library | Android MediaStore scanning, separated from the active playback queue |
| Audio processing | Crossfade timing, ReplayGain, clipping protection, and transition safeguards |
| Listening analytics | Service-owned listening events, SQLite persistence, and cached queries |
| Lyrics | Storage Access Framework, persisted folder permissions, and tolerant LRC parsing |
| Artwork | Bounded in-memory LRU cache with sampled decoding and duplicate-load prevention |
| Vehicle integration | Android Auto through Media3 media browsing and session controls |

### Artwork caching

Artwork thumbnails are loaded using Android media APIs and retained in a bounded LRU memory cache.

The loader avoids redundant simultaneous decodes, limits decoded artwork dimensions, samples images where appropriate, and reloads artwork after eviction. The goal is smoother browsing without allowing artwork memory use to grow unchecked during large-library or long-session use.

Cache information and clearing controls are available under **Settings → Storage**.

## Engineering and quality assurance

SkyShell is developed in phases with defined scope, acceptance criteria, regression tests, and preserved checkpoints. Changes to playback behavior are evaluated against existing functionality before additional features are introduced.

Validation includes:

- JVM unit tests for isolated logic and edge cases.
- Android instrumentation tests for service, UI, playback, and persistence behavior.
- Regression checks for library/queue separation, shuffle, media sessions, recovery, and audio transitions.
- Deterministic audio fixtures and PCM measurements for crossfade and ReplayGain analysis.
- Physical-device listening, Bluetooth-disconnection testing, extended playback sessions, and Android Auto field testing.
- Git development checkpoints, verified backups, and repeatable build procedures.

### Recorded automated test results

| Development checkpoint | JVM tests | Android instrumentation tests | Total |
| --- | ---: | ---: | ---: |
| Phase 12 stabilized baseline | 61 / 61 | 168 / 168 | **229 / 229** |
| Phase 13A.1 candidate — December 19, 2026 | 63 / 63 | 180 / 180 | **243 / 243** |

The Phase 12 instrumentation suite also completed three full runs with **504 / 504 successful test executions**. These were repeat executions of the 168-test suite, not 504 additional distinct tests.

The latest Phase 13A.1 engineering report records zero failures and zero skipped tests across its final automated suites. All 168 historical Phase 12 Android test cases were retained.

These results describe specific development checkpoints, not an assertion that every commit is tested or that all real-world behavior is defect-free. Android instrumentation results for Phase 13A.1 were obtained on an emulator; final physical-device qualification remains outstanding.

### Engineering case study: Crossfade and ReplayGain

Phase 13A.1 investigated a substantial volume dropout during crossfade handoffs and a separate transient caused by ReplayGain being synchronously reset before an asynchronous metadata lookup completed.

The candidate implementation refined secondary-player timing and alignment, reused already-resolved gain values only when the track identity and gain settings matched, and added regression coverage for handoff timing, cancellation, and gain isolation.

PCM measurements on deterministic fixtures showed:

- The reproduced approximately 30 dB handoff dropout was eliminated by the candidate changes.
- A pre-handoff alignment volume droop was resolved.
- The synchronous ReplayGain reset transient was eliminated in the tested OFF, TRACK, and ALBUM modes.
- A residual boundary dip of approximately 2.16–2.28 dB remained for broadband fixtures, and a phase-sensitive sine fixture measured a larger dip.
- The strict 0.5 dB transition acceptance target has not been met across all fixtures.

The remaining boundary behavior is explicitly documented rather than being represented as resolved simply because the automated regression suite passes.

## Project history

| Milestone | Focus |
| --- | --- |
| v0.8.0 | Field-tested baseline: local playback, queue management, lyrics, and Android Auto |
| v0.9.0 | Optimization and stability: Compose recomposition, allocations, library scanning, artwork, lyrics, playback state, ReplayGain, and lifecycle cleanup |
| Phases 08–09 | Playback connection and recovery, shuffle persistence, interruption handling, themes, and interface consistency |
| Phase 10 | Persistent, local listening history and privacy controls |
| Phase 11 | Insights interface, listening statistics, rankings, recaps, and history browsing |
| Phase 12 | Advanced personalization, UI refinement, regression validation, and stabilized v1.0 development baseline |
| Phase 13A.1 | Audio-transition diagnostics, crossfade and ReplayGain remediation, and continued playback qualification |

The v0.9.0 optimization pass included an audit of all 49 Kotlin source files that existed at that milestone.

The Phase 12 development checkpoint was preserved on December 15, 2026, before continuing the targeted Phase 13 playback work.

## Known limitations

The following items remain under review in the v1.0 development cycle:

- **Crossfade handoff:** The Phase 13A.1 candidate substantially improves the reproduced dropout but has not met its strict boundary-discontinuity target across all test fixtures.
- **ReplayGain:** The synchronous gain-reset transient has been addressed in the candidate; residual album-gain pre-transition bleed and high-resolution PCM compatibility require further validation.
- **Audio interruptions:** Bluetooth disconnection and recovery have been exercised in field use. Additional wired-audio and incoming-call behavior across ringer modes require qualification.
- **Gapless playback:** Rare track-transition delays remain under observation.
- **Physical-device validation:** The latest Phase 13A.1 candidate still requires final on-device audio and stability qualification.

## Roadmap to v1.0

- [x] Establish and optimize the field-tested playback baseline.
- [x] Improve service recovery and controller reliability.
- [x] Implement local listening history and Insights.
- [x] Expand appearance customization.
- [x] Preserve and validate the Phase 12 development baseline.
- [ ] Phase 13: Complete playback, audio-transition, and physical-device qualification.
- [ ] Phase 14: Performance and resource-use optimization (planned).
- [ ] Phase 15: Release preparation and final polish (planned).

New features come after the foundation is dependable.

## Technology stack

- **Language:** Kotlin
- **UI:** Jetpack Compose
- **Media playback:** AndroidX Media3
- **Media library:** Android MediaStore
- **Background playback:** MediaSession / MediaLibraryService
- **Local persistence:** SQLite and app preferences
- **File access:** Android Storage Access Framework
- **Vehicle integration:** Android Auto
- **Build and development:** Gradle, Android Studio, JDK 17
- **Version control:** Git and GitHub

### Android targets

| Setting | Value |
| --- | ---: |
| `compileSdk` | 36 |
| `targetSdk` | 36 |
| `minSdk` | 26 |

## Build and run

### Requirements

- Android Studio
- JDK 17
- Android SDK 36
- An Android 8.0 / API 26 or newer device or emulator

Clone the repository:

```bash
git clone https://github.com/Thor550k/SkyShell.git
cd SkyShell
```

Open the project in Android Studio and allow Gradle to synchronize. Use the branch or revision corresponding to the version you want to evaluate.

### Windows (PowerShell)

```powershell
.\gradlew :app:compileDebugKotlin --rerun-tasks
.\gradlew :app:assembleDebug
```

### macOS / Linux

```bash
./gradlew :app:compileDebugKotlin --rerun-tasks
./gradlew :app:assembleDebug
```

### Run automated tests

JVM unit tests (Windows):

```powershell
.\gradlew :app:testDebugUnitTest --rerun-tasks
```

Android instrumentation tests (Windows, with an authorized device or emulator connected):

```powershell
.\gradlew :app:connectedDebugAndroidTest
```

On macOS / Linux, replace `.\gradlew` with `./gradlew`. Instrumentation tests may take several minutes, and the exact test count depends on the checked-out revision.

## Permissions and privacy

Depending on Android version and enabled functionality, SkyShell may request:

- Access to local audio files for the music library.
- Notifications for playback controls.
- Persisted read access to a lyrics folder explicitly chosen by the user.

Local playback does not require uploading your music collection to a remote server. Listening analytics are stored on-device, with controls for export, restoration, disabling, and deletion.

## Design philosophy

- **Local music should feel first-class.** Downloaded music deserves the same attention as any streaming library.
- **The queue is temporary. The library is not.** Clearing Up Next should never make your music disappear.
- **Customization should not make the player fragile.** Playback stability wins every argument.
- **Diagnose before changing code.** Reproduce an issue, preserve the working baseline, make a targeted change, and verify the result.

The library and queue are separate now. We do not discuss the incident.

## About the developer

Designed and developed by **Skylar Ray (Sky)** under **Caelivern**.

I built the original application foundation and continue to direct the project's architecture, feature requirements, implementation, testing, and release decisions. AI-assisted development tools are used for code review, implementation assistance, debugging, documentation, and automated quality assurance as part of that workflow.

SkyShell is an independent project and a practical portfolio of my work in Android development, systems troubleshooting, software reliability, and iterative engineering.

**Repository:** [github.com/Thor550k/SkyShell](https://github.com/Thor550k/SkyShell)

*Per aspera ad astra.*

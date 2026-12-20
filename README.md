<p align="center">
  <img src="docs/branding/skyshell-logo-v1.0.png" alt="SkyShell v1.0 pixel-art cassette logo" width="220" />
</p>

# SkyShell

**A local-first Android music player built for people who still keep their music on-device.**

SkyShell is a native Android application written in Kotlin with Jetpack Compose and AndroidX Media3. It focuses on dependable local playback, a clean and customizable interface, synchronized lyrics, Android Auto integration, and private, on-device listening analytics.

I started building SkyShell because I wanted a music player that treats a downloaded music collection as a first-class library, rather than a fallback for streaming. It has since grown into an independent software engineering project covering media playback, Android service lifecycles, UI design, local data management, performance optimization, and automated quality assurance.

| Project | Status |
| --- | --- |
| Historical stable release | v0.9.0 (August 2026) |
| Current public development milestone (`main`) | **SkyShell v1.0 Beta 1** (Phase 12 stabilized baseline + v1.0 branding) |
| Active engineering work (unpublished local branch) | Phase 13A.1 — playback qualification and audio transitions (`phase-13a1-audio-handoff`, local WIP) |
| Platform | Android 8.0+ (API 26+) |
| Developer | Skylar Ray / Caelivern |

> **Development status — December 19, 2026:** The current public development milestone on `main` is **SkyShell v1.0 Beta 1** (the stabilized Phase 12 baseline with the v1.0 pixel-art cassette branding and documentation updates), while **v0.9.0** remains the historical August 2026 tagged release. Final v1.0 physical-device qualification is not yet complete: **Phase 13A.1 audio-handoff changes are not merged into `main`** and remain isolated on an unpublished local branch pending physical-device qualification and review of residual audio discontinuities.

## Screenshots

Captured from the live branded **SkyShell v1.0 Beta 1** build on an Android emulator (`Medium_Phone_API_37.0`) using local FLAC audio and synchronized `.lrc` lyrics:

| Now Playing | Library | Lyrics | Insights | Appearance |
| :---: | :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/now-playing.png" alt="SkyShell Now Playing screen" width="180" /> | <img src="docs/screenshots/library.png" alt="SkyShell Library screen" width="180" /> | <img src="docs/screenshots/lyrics.png" alt="SkyShell synchronized Lyrics screen" width="180" /> | <img src="docs/screenshots/insights.png" alt="SkyShell Listening Insights screen" width="180" /> | <img src="docs/screenshots/appearance.png" alt="SkyShell Appearance settings screen" width="180" /> |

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

Playback reliability takes priority over additional features. The separate unpublished Phase 13A.1 development branch is specifically focused on quantifying and resolving the remaining audio-transition issues; see [Known limitations](#known-limitations).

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

The published **SkyShell v1.0 Beta 1** (Phase 12) baseline expands personalization with:

- Vesper Nexus icon collection.
- Additional font choices and local TTF/OTF font imports.
- Custom HEX accents and adaptive colors based on album artwork.
- Gradient and glass appearance settings.
- Appearance presets and more consistent settings layouts.

### Listening history and Insights (SkyShell v1.0 Beta 1 / Phase 12)

SkyShell's Insights system is designed around listening data that stays on your own device (see [docs/ListeningHistory.md](docs/ListeningHistory.md) for the storage, counting policy, and binary backup specification).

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
- Deterministic audio fixtures and PCM measurements for crossfade and ReplayGain analysis (Phase 13A.1 local WIP).
- Physical-device listening, Bluetooth-disconnection testing, extended playback sessions, and Android Auto field testing.
- Git development checkpoints, verified backups, and repeatable build procedures.

### Recorded automated test results

| Development checkpoint | Branch status | JVM tests | Android instrumentation tests | Total |
| --- | --- | ---: | ---: | ---: |
| SkyShell v1.0 Beta 1 (Phase 12 stabilized baseline + v1.0 branding) | **Published on `main`** | 61 / 61 | 168 / 168 | **229 / 229** |
| Phase 13A.1 candidate — December 19, 2026 | Unpublished local WIP (`phase-13a1-audio-handoff`) | 63 / 63 | 180 / 180 | **243 / 243** |

The Phase 12 instrumentation suite also completed three full repeat runs with **504 / 504 successful test executions** (three executions of the 168-test suite, not 504 additional distinct tests), and was re-executed in full (**229 / 229**) on the published `main` (**SkyShell v1.0 Beta 1**) build after v1.0 branding integration.

The separate unpublished Phase 13A.1 candidate records **243 / 243** passing automated tests on an Android emulator with zero failures and zero skipped tests, retaining all 168 historical Phase 12 Android test cases. Final v1.0 physical-device qualification remains outstanding, so Phase 13A.1 changes are intentionally kept off `main`.

These results describe specific verified checkpoints, not an assertion that every commit is tested or that all real-world behavior is defect-free.

### Engineering case study: Crossfade and ReplayGain (unpublished Phase 13A.1 WIP)

On the separate local `phase-13a1-audio-handoff` branch (not yet merged to `main`), Phase 13A.1 investigated a substantial volume dropout during crossfade handoffs and a separate transient caused by ReplayGain being synchronously reset before an asynchronous metadata lookup completed.

The unpublished candidate implementation refined secondary-player timing and alignment, reused already-resolved gain values only when the track identity and gain settings matched, and added regression coverage for handoff timing, cancellation, and gain isolation.

PCM measurements on deterministic emulator fixtures showed:

- The reproduced approximately 30 dB handoff dropout was eliminated by the candidate changes.
- A pre-handoff alignment volume droop was resolved.
- The synchronous ReplayGain reset transient was eliminated in the tested OFF, TRACK, and ALBUM modes.
- A residual boundary dip of approximately 2.16–2.28 dB remained for broadband fixtures, and a phase-sensitive sine fixture measured a larger dip.
- The strict 0.5 dB transition acceptance target has not been met across all fixtures, and residual album-gain pre-transition bleed remains tracked separately.

The remaining boundary behavior is explicitly documented and kept off `main` rather than being represented as resolved simply because the automated regression suite passes.

## Project history

| Milestone | Status | Focus |
| --- | --- | --- |
| v0.8.0 | Tagged | Field-tested baseline: local playback, queue management, lyrics, and Android Auto |
| v0.9.0 | Historical release (August 2026) | Optimization and stability: Compose recomposition, allocations, library scanning, artwork, lyrics, playback state, ReplayGain, and lifecycle cleanup |
| Phases 08–09 | Published on `main` | Playback connection and recovery, shuffle persistence, interruption handling, themes, and interface consistency |
| Phase 10 | Published on `main` | Persistent, local listening history and privacy controls |
| Phase 11 | Published on `main` | Insights interface, listening statistics, rankings, recaps, and history browsing |
| Phase 12 (**v1.0 Beta 1**) | Current public milestone (`main`) | Advanced personalization, UI refinement, regression validation, stabilized v1.0 Beta 1 baseline, and v1.0 pixel-art branding |
| Phase 13A.1 | Unpublished local WIP | Audio-transition diagnostics, crossfade and ReplayGain remediation, and continued playback qualification |

The v0.9.0 optimization pass included an audit of all 49 Kotlin source files that existed at that milestone.

The Phase 12 development checkpoint was preserved before isolating the targeted Phase 13 playback work onto a separate local branch.

## Known limitations

The following items remain open ahead of final v1.0 release (Phase 13A.1 remediation work is still on an unpublished local branch pending physical-device qualification):

- **Crossfade handoff:** On the published Phase 12 baseline, crossfade handoffs can exhibit a brief dropout during alignment seeking. On the unpublished Phase 13A.1 candidate, the reproduced ~30 dB dropout is eliminated, but the strict 0.5 dB boundary-discontinuity target remains unmet across all fixtures.
- **ReplayGain:** On the published Phase 12 baseline, an asynchronous ReplayGain lookup follows a synchronous gain reset at track transitions. On the unpublished Phase 13A.1 candidate, the synchronous reset transient is resolved, while residual album-gain pre-transition bleed and high-resolution PCM compatibility require further validation.
- **Audio interruptions:** Bluetooth disconnection and recovery have been exercised in field use. Additional wired-audio and incoming-call behavior across ringer modes require physical-device qualification.
- **Gapless playback:** Rare track-transition delays remain under observation.
- **Physical-device validation:** Final v1.0 physical-device qualification is not yet complete; the unpublished Phase 13A.1 candidate still requires on-device Samsung Galaxy S25+ qualification before merging to `main`.

## Roadmap to v1.0

- [x] Establish and optimize the field-tested playback baseline.
- [x] Improve service recovery and controller reliability.
- [x] Implement local listening history and Insights.
- [x] Expand appearance customization.
- [x] Preserve, validate, and publish the Phase 12 development baseline as **SkyShell v1.0 Beta 1** (`main`).
- [ ] Phase 13: Complete playback, audio-transition, and physical-device qualification (in progress on local WIP branch).
- [ ] Phase 14: Performance and resource-use optimization (planned).
- [ ] Phase 15: Release preparation and final polish (planned).

New features come after the foundation is dependable.

## Technology stack

- **Language:** Kotlin (`2.2.10`)
- **UI:** Jetpack Compose
- **Media playback:** AndroidX Media3 (`1.10.1`)
- **Media library:** Android MediaStore
- **Background playback:** MediaSession / MediaLibraryService
- **Local persistence:** SQLite and app preferences
- **File access:** Android Storage Access Framework
- **Vehicle integration:** Android Auto
- **Build and development:** Gradle (`9.5.0`), Android Gradle Plugin (`9.3.1`), Android Studio, JDK 17+ (Gradle daemon toolchain auto-provisions JDK 25 via Foojay per `gradle/gradle-daemon-jvm.properties`)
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
- JDK 17+ (the Gradle wrapper daemon toolchain is configured for `toolchainVersion=25` via Foojay in `gradle/gradle-daemon-jvm.properties`; first sync downloads the toolchain automatically when needed)
- Android SDK 36
- An Android 8.0 / API 26 or newer device or emulator

Clone the repository:

```bash
git clone https://github.com/Thor550k/SkyShell.git
cd SkyShell
```

Open the project in Android Studio and allow Gradle to synchronize.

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

On macOS / Linux, replace `.\gradlew` with `./gradlew`. Instrumentation tests may take several minutes; the published `main` branch contains 61 JVM unit tests and 168 Android instrumentation tests (229 total).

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

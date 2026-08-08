SkyShell

A local-first Android music player built for people who still keep their music on-device.

SkyShell is a Kotlin + Jetpack Compose music player focused on fast local playback, a clean dark interface, customizable visuals, synchronized lyrics, Android Auto support, and a queue that does not try to become your entire library.

Current stable development release: v0.9.0

What SkyShell does

SkyShell scans music stored on your Android device and turns it into a persistent local library while keeping the active playback queue completely separate.

That means you can reorder, trim, or clear Up Next without accidentally deleting your library view or rebuilding everything from scratch.

Core features

Local music scanning through Android MediaStore

Playback powered by AndroidX Media3

Independent Library and Queue

Reorderable Up Next queue

Shuffle and repeat controls

Gapless playback support

Adjustable crossfade

ReplayGain support

Track gain

Album gain

Clipping protection

Cached album artwork

Custom album-art shape, size, and accent-colored borders

Synchronized .lrc lyrics

Configurable lyrics folder using Android's document picker

Android Auto media integration

Media notification and lock-screen playback controls

Persistent app preferences

Multiple accent themes

Adjustable app font

Configurable screen, tab, and song-change animations

Reduce Motion option

Dark glass / smoky-glass interface styles

Accent themes

SkyShell currently includes:

Ice

Glacier

Forest Green

Mel Purple

The active accent is used throughout the interface, including controls, selected states, artwork borders, and other visual details.

Lyrics

SkyShell supports synchronized .lrc lyric files stored locally.

In Settings → Lyrics, select the folder containing your .lrc files. SkyShell keeps read access to that folder across launches and matches lyrics using the current song's title and artist metadata.

The lyrics system includes:

Timestamped line synchronization

Multiple timestamps on a line

Malformed timestamp handling

Flexible title / artist filename matching

Automatic scrolling with playback position

Android Auto

SkyShell is configured as an Android Auto media application using its Media3 library and playback session.

Current Android Auto functionality includes:

Library browsing

Search

Playback controls

Queue/session integration

Album artwork delivery

Current-track metadata

For development or sideloaded builds, Android Auto may require Unknown sources to be enabled in Android Auto developer settings and SkyShell to be enabled in Customize Launcher.

Artwork caching

Artwork thumbnails are loaded through Android media APIs and kept in a bounded in-memory LRU cache.

The loader:

Avoids duplicate simultaneous decodes of the same artwork

Uses sampled decoding where appropriate

Caps decoded artwork dimensions

Automatically reloads artwork after cache eviction

Keeps cache size within a device-appropriate memory limit

The current cache can be inspected and cleared from Settings → Storage.

Built with

Kotlin

Jetpack Compose

AndroidX Media3

MediaStore

MediaSession / MediaLibraryService

Android Storage Access Framework

Android Auto media integration

Android targets

compileSdk: 36

targetSdk: 36

minSdk: 26

Building SkyShell

Requirements

Android Studio

JDK 17

Android SDK 36

A device or emulator running Android 8.0 / API 26 or newer

Clone the repository:

git clone https://github.com/Thor550k/SkyShell.git
cd SkyShell

Then open the project in Android Studio and allow Gradle to sync.

To compile Kotlin from the command line:

.\gradlew :app:compileDebugKotlin --rerun-tasks

To build a debug APK:

.\gradlew assembleDebug

Permissions

Depending on Android version and enabled features, SkyShell may request access for:

Local audio/media files

Notifications

Persisted read access to a user-selected lyrics folder

SkyShell does not need to upload your local music library to a server in order to play it.

Version status

v0.9.0 — Optimization & stability pass

The 0.9 release focused on making the existing player faster, leaner, and safer without changing the core playback architecture.

Work included:

Compose recomposition and allocation cleanup

More efficient library scanning

Artwork decode/cache improvements

Lyrics loading and parser optimization

Playback UI-state optimization

Preference hot-path cleanup

ReplayGain processing/repository cleanup

Media-session edge-case fixes

Lifecycle and persisted-permission cleanup

Long-session stability review

Full Kotlin codebase audit

All 49 Kotlin source files were reviewed during the 0.9 optimization pass.

v0.8.0 — Stable field-tested baseline

0.8 established the stable feature baseline used for real-world playback testing, including Android Auto, lyrics, queue management, and extended playback sessions.

Current project direction

SkyShell's next major milestone is v1.0.

The focus between 0.9 and 1.0 is:

Project/package organization

Naming consistency

Removing dead or redundant code

Splitting genuinely oversized files where useful

Additional polish

Regression testing

Maintaining the stable playback behavior established in 0.8 and optimized in 0.9

New features come after the foundation is clean and dependable.

Philosophy

SkyShell is intentionally built around a few simple ideas:

Local music should feel first-class.Your downloaded library should not be treated like a fallback mode.

The queue is temporary. The library is not.Clearing Up Next should never make your music disappear.

Customization should not make the player fragile.Visual options are welcome; playback stability wins every argument.

Code changes come last when troubleshooting playback.The demon does not get fed casually.

Development lore

Library and Queue are separate now. We do not discuss the incident.

Mel Purple was added before SkyShell's first official showcase.

Album-art thumbnails share a cache so scrolling does not repeatedly decode the same images.

The accent-colored artwork border follows whichever theme is active.

At one point a ReplayGain optimization accidentally introduced a Media3 ByteBuffer self-copy crash. It was found, isolated, and evicted from the premises.

Credits

Designed and developed by Sky.

Special thanks to Mel — inspiration behind Mel Purple and the first official SkyShell showcase.

And, in the immortal words of a highly qualified external reviewer:

it plays fuckin music

Repository

https://github.com/Thor550k/SkyShell

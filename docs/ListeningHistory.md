# SkyShell listening history

## Service and API

The service alone attaches `PrimaryListeningObserver` to the primary Media3 player. The phone and car can both control the same player. A controller must never create a meter, replay a history event on connect or submit plays directly.

Use `ListeningHistory.get(applicationContext)` from the app process. Its suspend functions run storage work on an ordered IO worker. Await completion, surface errors to the user, and keep streams open until the operation returns. The caller owns and closes the streams. New installations start with tracking enabled. The database is private to the app under `noBackupFilesDir/skyshell-listens.sqlite`. Ordinary app updates keep the file. Uninstalling or clearing app data can remove it.

| Operation | Contract |
| --- | --- |
| `enabled()`, `setEnabled(Boolean)` | Disabling requests a checkpoint, closes open events as interrupted and keeps existing records. Re-enabling begins a fresh event if the primary is playing. |
| `clearHistory()` | Deletes history events and spans only. A new generation invalidates pre-clear writes. Active playback can begin accumulating new time immediately. |
| `statistics(range, zone)` | Reads committed intervals. Group maps support per-item totals and unique counts via their sizes. Call `ranked(RankBy.PLAYS)` or `ranked(RankBy.DURATION)` off the main thread. |
| `page(range, search, before, limit)` | Overlapping events, latest first by first active time then ID. Pass the last row's `HistoryPageKey(first, id)` for the next page. Limit 1–500. Search is a literal substring across title, artist, album and album artist using SQLite lowercasing. Results include full event totals. |
| `exportTo(output)` | Requests a checkpoint, then streams a consistent snapshot of committed history. |
| `validate(input)` | Exercises parsing and merging inside a transaction that always rolls back. Reports new and duplicate events. |
| `merge(input)` | Reopen the input after validation. The merge checks the entire stream again and commits once. Report conflicts instead of replacing existing history. |

For user-selected backup files, Listening History settings use Android's document picker. Warn that backups include listening times, metadata and local source identifiers. The format is plaintext binary data without encryption or authentication. The digest detects damage and cannot establish who created a backup. No music data, controller state, playback preferences or credentials are exported.

## Time and identity

`elapsedRealtime` supplies active milliseconds. A starting UTC timestamp anchors each interval. Seek distance never enters the calculation. Consecutive checkpoints coalesce if their endpoints match. The meter corrects ordinary UTC jitter up to 100 ms and re-anchors after larger changes. Civil-time shifts can move attribution on the calendar but do not change the amount of playback. First and last describe the earliest and exclusive latest active boundaries. Each span stores the qualifying timestamp only if it contains that play. The threshold is the last contributing millisecond of 30,000 active ms, or the final active millisecond for a naturally completed track under 30,000 ms with at least four fifths heard. A track with unknown duration uses the normal threshold.

All user ranges are half-open UTC milliseconds. Convert dates with `HistoryRange.dates(first, exclusiveEnd, zone)`, or use `week`, `month`, `year` or `ALL`. Supply the desired local date and zone. Weeks default to Monday and accept a different first day. Each local day ends at the next local date's start. Calendar views intentionally regroup old instants when the selected time zone changes.

Recording keys use SHA-256 of a length-prefixed UTF-8 tuple of source URI, media ID, byte size, MediaStore date added in seconds and recording duration in milliseconds. Numeric fields use decimal strings. Lengths are big-endian 32-bit byte counts. Title, artist and album are appended if size or date added is absent. File contents are never read for identity. Equal titles are insufficient to merge tracks. Re-indexing or changing a source can produce a separate key. Keep both snapshots when identity is uncertain. Album grouping uses the album artist where available and otherwise the track artist, together with album name. Grouping uses the snapshot strings.

## Database and migrations

The file uses SQLite user version 1 and application ID 1397966924. Tables are `events` (UUID, metadata snapshot, identity, times, outcome, qualifying time, write revision), `spans` (event, part, start, stop, optional play) and `settings` (enabled). Event and span changes commit together. Later revisions supersede earlier ones for an open occurrence. The single process worker opens the file once and finalizes any open event from an earlier process as interrupted. Indexes cover chronology, recording, outcome and span boundaries.

For schema changes, add transactional forward migration steps in `HistoryStore`, preserving IDs, event semantics and listening intervals. Never fall back to destroying the database. Future changes to the counting policy or identity derivation also need a compatible backup version or an explicit conversion. Reads reject foreign, unknown and newer schemas.

## SSHL backup version 1

All numeric values are big-endian. A string is Java `DataOutputStream.writeUTF` with a two-byte unsigned length followed by modified UTF-8, up to 65,535 encoded bytes. Long fields are signed 64-bit integers.

1. Write magic bytes `53 53 48 4C` (SSHL) and signed 32-bit version `1`.
2. For each event write byte `01`, then seven strings in order. They are the canonical lowercase event UUID, media ID, source URI, title, artist, album and album artist. Missing string fields are empty.
3. Write three nonnegative longs for duration in ms, size in bytes and MediaStore date added in seconds. Zero means unknown. Then write the outcome string `COMPLETED`, `SKIPPED` or `INTERRUPTED`. An open event is exported as an interrupted snapshot.
4. For each span in occurrence order write byte `01`, start UTC ms and exclusive stop UTC ms. End each event's span list with byte `00`. At least one span is required. Contiguous spans must be coalesced. Clock corrections can change the order of absolute timestamps. The supported range is 0 through 253402300799999 ms. The stream accepts up to 10,000,000 spans.
5. End the event list with byte `00`. Append the raw 32-byte SHA-256 digest of all bytes up to and including that final marker. No trailing data is allowed.

The importer derives totals, qualifications and keys rather than trusting serialized analytics. Exact UUID, metadata, outcome and interval duplicates are skipped. A matching UUID with different data rejects the whole merge. A backup of an open session can therefore conflict with the later completed session. Never erase the local copy to bypass this check.

package com.sky.skyshell.history

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.ZoneId


internal data class ListenEvent(
    val id: String, val key: String, val track: Recording, val first: Long, val last: Long,
    val activeMs: Long, val qualifiedAt: Long?, val outcome: Outcome
)
internal data class Span(val start: Long, val end: Long)
internal data class HistoryPageKey(val first: Long, val id: String)

/** Only the history worker opens this file. Never delete a corrupt or newer database. */
internal class HistoryStore(file: File) : Closeable {
    private val db = SQLiteDatabase.openDatabase(
        file.absolutePath, null, SQLiteDatabase.CREATE_IF_NECESSARY,
        { throw IllegalStateException("Listening history is corrupt") }
    )

    init {
        try {
            db.setForeignKeyConstraintsEnabled(true)
            atomic {
                if (db.version == 0) {
                    // Android initializes the locale table even in a brand-new database.
                    db.rawQuery("SELECT name FROM sqlite_master WHERE name!='android_metadata' LIMIT 1", null).use {
                        check(!it.moveToFirst()) { "Unrecognized history database" }
                    }
                    db.execSQL("""CREATE TABLE events(
                        id TEXT PRIMARY KEY NOT NULL, recording TEXT NOT NULL, mediaId TEXT, source TEXT,
                        title TEXT, artist TEXT, album TEXT, albumArtist TEXT, duration INTEGER,
                        bytes INTEGER, added INTEGER, first INTEGER, last INTEGER, active INTEGER,
                        qualified INTEGER, outcome TEXT, revision INTEGER)""")
                    db.execSQL("""CREATE TABLE spans(
                        event TEXT REFERENCES events(id) ON DELETE CASCADE,
                        part INTEGER, start INTEGER, stop INTEGER, play INTEGER,
                        PRIMARY KEY(event,part), CHECK(stop>start))""")
                    db.execSQL("CREATE INDEX chronology ON events(first DESC,id DESC)")
                    db.execSQL("CREATE INDEX by_recording ON events(recording,first)")
                    db.execSQL("CREATE INDEX open_events ON events(outcome)")
                    db.execSQL("CREATE INDEX by_end ON spans(stop)")
                    db.execSQL("CREATE INDEX by_start ON spans(start)")
                    db.execSQL("CREATE TABLE settings(enabled INTEGER NOT NULL)")
                    db.execSQL("INSERT INTO settings VALUES(1)")
                    db.execSQL("PRAGMA application_id=1397966924")
                    db.version = 1
                }
                // Add future forward migrations here, within the same transaction.
                check(db.version == 1) { "Unsupported history schema" }
                db.rawQuery("PRAGMA application_id", null).use {
                    check(it.moveToFirst() && it.getInt(0) == 1397966924) { "Unknown history file" }
                }
                db.execSQL("UPDATE events SET outcome='INTERRUPTED' WHERE outcome='OPEN'")
            }
        } catch (failure: Exception) {
            db.close()
            throw failure
        }
    }

    override fun close() = db.close()

    private inline fun <T> atomic(body: () -> T): T {
        db.beginTransaction()
        try {
            val value = body()
            db.setTransactionSuccessful()
            return value
        } finally {
            db.endTransaction()
        }
    }

    fun enabled() = db.rawQuery("SELECT enabled FROM settings", null).use {
        check(it.moveToFirst())
        it.getInt(0) == 1
    }

    fun enable(value: Boolean) = atomic {
        db.execSQL("UPDATE settings SET enabled=?", arrayOf(if (value) 1 else 0))
        if (!value) db.execSQL("UPDATE events SET outcome='INTERRUPTED' WHERE outcome='OPEN'")
    }

    fun clear() = atomic { db.execSQL("DELETE FROM events") }

    fun append(delta: ListenDelta) = atomic { applyDelta(delta) }

    private fun applyDelta(d: ListenDelta) {
        val track = d.track
        var prior = 0L
        var qualified: Long? = null
        var first = d.start
        var last = d.start + d.ms
        val exists = db.rawQuery(
            "SELECT revision,active,qualified,first,last,outcome FROM events WHERE id=?", arrayOf(d.id)
        ).use { row ->
            if (!row.moveToFirst()) false else {
                if (row.getLong(0) >= d.sequence || row.getString(5) != "OPEN") return
                prior = row.getLong(1)
                qualified = row.optionalLong(2)
                first = if (d.ms == 0L) row.getLong(3) else minOf(first, row.getLong(3))
                last = if (d.ms == 0L) row.getLong(4) else maxOf(last, row.getLong(4))
                true
            }
        }
        if (!exists) {
            if (d.ms == 0L) return
            db.execSQL("""INSERT INTO events(id,recording,mediaId,source,title,artist,album,albumArtist,
                duration,bytes,added) VALUES(?,?,?,?,?,?,?,?,?,?,?)""", arrayOf<Any>(d.id, track.key,
                track.mediaId, track.source, track.title, track.artist, track.album, track.albumArtist,
                track.durationMs, track.size, track.addedSeconds))
        }
        var previousPart = -1L
        var previousStop = 0L
        if (exists) db.rawQuery(
            "SELECT part,stop FROM spans WHERE event=? ORDER BY part DESC LIMIT 1", arrayOf(d.id)
        ).use {
            check(it.moveToFirst())
            previousPart = it.getLong(0)
            previousStop = it.getLong(1)
        }
        val total = Math.addExact(prior, d.ms)
        val newPlay = if (qualified == null && PlayPolicy.qualifies(total, track.durationMs, d.outcome)) {
            // Attribute to the final contributing millisecond, even at midnight.
            if (total >= PlayPolicy.NORMAL_MS) d.start + PlayPolicy.NORMAL_MS - prior - 1
            else (if (d.ms == 0L) previousStop else d.start + d.ms) - 1
        } else null
        if (d.ms > 0 && previousPart >= 0 && previousStop == d.start) {
            db.execSQL("UPDATE spans SET stop=?,play=coalesce(play,?) WHERE event=? AND part=?",
                arrayOf<Any?>(d.start + d.ms, newPlay, d.id, previousPart))
        } else if (d.ms > 0) {
            db.execSQL("INSERT INTO spans VALUES(?,?,?,?,?)",
                arrayOf<Any?>(d.id, d.sequence, d.start, d.start + d.ms, newPlay))
        } else if (newPlay != null) {
            db.execSQL("UPDATE spans SET play=? WHERE event=? AND part=?", arrayOf<Any>(newPlay, d.id, previousPart))
        }
        db.execSQL("""UPDATE events SET first=?,last=?,active=?,qualified=?,outcome=?,revision=?
            WHERE id=?""", arrayOf<Any?>(first,last,total,qualified ?: newPlay,d.outcome.name,d.sequence,d.id))
    }

    fun stats(range: HistoryRange, zone: ZoneId, focus: Focus? = null): ListeningStats {
        val stats = ListeningStats(range, zone)
        db.rawQuery("""SELECT recording,artist,album,albumArtist,start,stop,play,title,
            outcome='COMPLETED' AND part=(SELECT max(p.part) FROM spans p WHERE p.event=events.id)
            FROM spans JOIN events ON events.id=spans.event WHERE stop>? AND start<?""",
            arrayOf(range.from.toString(),range.until.toString())).use { r ->
            while (r.moveToNext()) {
                val artist = r.getString(1)
                val key = r.getString(0)
                val album = Album(r.getString(3).ifBlank { artist }, r.getString(2))
                if (focus != null && !focus.matches(key, artist, album)) continue
                stats.albumCovers.putIfAbsent(album, key)
                val end = r.getLong(5)
                if ((stats.labels[key]?.at ?: Long.MIN_VALUE) < end) {
                    stats.labels[key] = TrackLabel(r.getString(7), artist, r.getString(2), end)
                }
                stats.add(key, artist, album,
                    r.getLong(4),end,r.optionalLong(6),r.getInt(8) != 0)
            }
        }
        return stats
    }

    private fun Cursor.optionalLong(i: Int) = if (isNull(i)) null else getLong(i)
    private val columns = """id,recording,mediaId,source,title,artist,album,albumArtist,duration,
        bytes,added,first,last,active,qualified,outcome"""

    private fun Cursor.readEvent() = ListenEvent(
        getString(0),getString(1),
        Recording(getString(2),getString(3),getString(4),getString(5),getString(6),getString(7),
            getLong(8),getLong(9),getLong(10)),
        getLong(11),getLong(12),getLong(13),optionalLong(14),Outcome.valueOf(getString(15))
    )

    fun history(range: HistoryRange = HistoryRange.ALL, search: String = "",
                before: HistoryPageKey? = null, limit: Int = 100): List<ListenEvent> {
        require(limit in 1..500 && search.length <= 1024)
        val args = mutableListOf(range.until.toString(), range.from.toString())
        val sql = buildString {
            append("SELECT $columns FROM events WHERE first<? AND last>?")
            if (range != HistoryRange.ALL) {
                append(" AND EXISTS(SELECT 1 FROM spans WHERE event=events.id AND start<? AND stop>?)")
                args.add(range.until.toString())
                args.add(range.from.toString())
            }
            if (before != null) {
                append(" AND (first<? OR (first=? AND id<?))")
                args.addAll(listOf(before.first.toString(),before.first.toString(),before.id))
            }
            if (search.isNotBlank()) {
                append(" AND instr(lower(title||' '||artist||' '||album||' '||albumArtist),lower(?))>0")
                args.add(search.trim())
            }
            append(" ORDER BY first DESC,id DESC LIMIT $limit")
        }
        return db.rawQuery(sql,args.toTypedArray()).use { rows ->
            buildList { while (rows.moveToNext()) add(rows.readEvent()) }
        }
    }

    private fun spans(id: String) =
        db.rawQuery("SELECT start,stop FROM spans WHERE event=? ORDER BY part", arrayOf(id))

    fun export(output: OutputStream) {
        val writer = HistoryBackup.Writer(output)
        db.rawQuery("SELECT $columns FROM events ORDER BY first DESC,id DESC", null).use { rows ->
            while (rows.moveToNext()) {
                val event = rows.readEvent()
                writer.begin(event)
                spans(event.id).use { parts ->
                    while (parts.moveToNext()) writer.span(parts.getLong(0),parts.getLong(1))
                }
                writer.end()
            }
        }
        writer.finish()
    }

    /** A dry run exercises all constraints and the digest, then rolls back. */
    fun restore(input: InputStream, validateOnly: Boolean): ImportReport {
        db.beginTransaction()
        try {
            var inserted = 0
            var duplicates = 0
            val reader = HistoryBackup.Reader(input)
            while (true) {
                val entry = reader.next() ?: break
                val existing = db.rawQuery("SELECT $columns FROM events WHERE id=?", arrayOf(entry.id)).use {
                    if (it.moveToFirst()) it.readEvent() else null
                }
                if (existing != null) {
                    require(existing.track == entry.track && existing.outcome == entry.outcome) {
                        "Conflicting listening event"
                    }
                    spans(entry.id).use { old ->
                        reader.parts { _, part, _ ->
                            require(old.moveToNext() && old.getLong(0) == part.start &&
                                old.getLong(1) == part.end) { "Conflicting history intervals" }
                        }
                        require(!old.moveToNext())
                    }
                    duplicates++
                } else {
                    reader.parts { index, part, final ->
                        applyDelta(ListenDelta(entry.id, index, entry.track, part.start, part.end - part.start,
                            if (final) entry.outcome else Outcome.OPEN))
                    }
                    inserted++
                }
            }
            if (!validateOnly) db.setTransactionSuccessful()
            return ImportReport(inserted, duplicates)
        } finally {
            db.endTransaction()
        }
    }

    // Used for transactional ingestion of a bounded batch of synthetic or recovered checkpoints.
    internal fun batch(changes: List<ListenDelta>) = atomic {
        require(changes.size <= 1000)
        changes.forEach(::applyDelta)
    }
}

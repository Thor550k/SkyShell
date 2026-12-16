package com.sky.skyshell.playback

import android.database.sqlite.SQLiteDatabase
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.sky.skyshell.history.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.system.measureNanoTime

private val cache get() = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir

internal suspend fun isolatedHistory(test: suspend (ListeningHistory) -> Unit) {
    val file = File(cache, "history-${UUID.randomUUID()}.sqlite")
    val history = ListeningHistory { file }
    try {
        check(history.enabled())
        test(history)
    } finally {
        history.close()
        withContext(Dispatchers.IO) { SQLiteDatabase.deleteDatabase(file) }
    }
}

class HistoryPersistenceTest {
    private val track = Recording("91","content://media/external/audio/media/91","Song Δ","One",
        "Collection","Ensemble",180000,4251234,1612312345)
    private val start = 1767225580000L // 20 seconds before Jan 1, 2026 UTC
    private val utc = ZoneId.of("UTC")
    private fun delta(id: String = UUID.randomUUID().toString(), seq: Long = 1,
                      time: Long = start, ms: Long = 35000, result: Outcome = Outcome.COMPLETED) =
        ListenDelta(id,seq,track,time,ms,result)

    private fun database(test: (HistoryStore) -> Unit) {
        val file = File(cache, "history-${UUID.randomUUID()}.sqlite")
        try { HistoryStore(file).use(test) } finally { SQLiteDatabase.deleteDatabase(file) }
    }

    @Test fun retryIsIdempotentAndPausedIntervalsAreNotFilled() = database { db ->
        val a = delta(ms=12000,result=Outcome.OPEN)
        val b = delta(a.id,2,start+70000,20000)
        db.append(a)
        db.append(a)
        db.append(b)
        db.append(b)
        db.append(a)
        val row = db.history().single()
        assertEquals(32000L,row.activeMs)
        assertEquals(start+87999,row.qualifiedAt)
        assertEquals(0,db.history(HistoryRange(start+13000,start+69000)).size)
        val totals = db.stats(HistoryRange.ALL,utc)
        assertEquals(listOf(12000L,20000L),totals.daily.values.map { it.activeMs })
        assertEquals(listOf(0L,1L),totals.monthly.values.map { it.plays })
        assertEquals(1L,totals.albums.getValue(Album("Ensemble","Collection")).plays)
    }

    @Test fun qualificationSurvivesCheckpointCoalescingAndShortCompletionAfterPause() = database { db ->
        val a = delta(ms=20000,result=Outcome.OPEN)
        db.append(a)
        db.append(delta(a.id,2,start+20000,20000,Outcome.OPEN))
        db.append(delta(a.id,3,start+40000,20000))
        val b = delta(ms=8000,result=Outcome.OPEN).copy(track=track.copy(durationMs=10000))
        db.append(b)
        db.append(b.copy(sequence=2,ms=0,outcome=Outcome.COMPLETED))
        val totals = db.stats(HistoryRange.ALL,utc)
        assertEquals(68000L,totals.total.activeMs)
        assertEquals(2L,totals.total.plays)
        assertEquals(1L,db.stats(HistoryRange(start,start+20000),utc).total.plays)
        assertEquals(1L,db.stats(HistoryRange(start+20000,start+40000),utc).total.plays)
    }

    @Test fun backupsValidateMergeAndRejectDamagedOrConflictingInputAtomically() = database { db ->
        val a = delta()
        val b = delta(time=start-100000,ms=7000,result=Outcome.SKIPPED)
        db.append(a)
        db.append(b)
        val bytes = ByteArrayOutputStream().also { db.export(it) }.toByteArray()
        db.clear()
        assertEquals(ImportReport(2,0), db.restore(bytes.inputStream(),true))
        assertTrue(db.history().isEmpty())
        for (bad in listOf(byteArrayOf(1,2),bytes.copyOf(bytes.size-2),
            bytes.clone().apply { this[7]=9 }, bytes.clone().apply { this[lastIndex]=(this[lastIndex].toInt() xor 1).toByte() },
            bytes+1.toByte())) {
            assertTrue(runCatching { db.restore(bad.inputStream(),false) }.isFailure)
            assertTrue(db.history().isEmpty())
        }
        db.append(b.copy(track=track.copy(title="Keep")))
        assertTrue(runCatching { db.restore(bytes.inputStream(),false) }.isFailure)
        assertEquals("Keep",db.history().single().track.title)
        db.clear()
        assertEquals(ImportReport(2,0),db.restore(bytes.inputStream(),false))
        assertEquals(ImportReport(0,2),db.restore(bytes.inputStream(),false))
        assertEquals(42000L,db.stats(HistoryRange.ALL,utc).total.activeMs)
        assertEquals(1L,db.stats(HistoryRange.ALL,utc).total.plays)
        assertEquals(2,db.history(search="song Δ").size)
        val top = db.history(limit=1).single()
        assertEquals(a.id,top.id)
        assertEquals(b.id,db.history(before=HistoryPageKey(top.first,top.id)).single().id)
    }

    @Test fun orderedWritesAndGenerationBarrierRejectLateEvents() = runBlocking {
        isolatedHistory { history ->
            val old = history.gate.value
            coroutineScope {
                repeat(24) { launch(Dispatchers.Default) { history.submit(old,delta()) } }
            }
            assertEquals(24,history.page().size)
            val blocked = CountDownLatch(1)
            val release = CountDownLatch(1)
            val writer = object : ByteArrayOutputStream() {
                override fun flush() {
                    blocked.countDown()
                    check(release.await(5,TimeUnit.SECONDS))
                }
            }
            val exporting = launch(Dispatchers.IO) { history.exportTo(writer) }
            check(blocked.await(5,TimeUnit.SECONDS))
            val clearing = launch(start=CoroutineStart.UNDISPATCHED) { history.clearHistory() }
            history.submit(old,delta())
            release.countDown()
            exporting.join()
            clearing.join()
            history.submit(old,delta())
            assertTrue(history.page().isEmpty())
            history.submit(history.gate.value,delta())
            history.setEnabled(false)
            history.submit(history.gate.value,delta())
            assertEquals(1,history.page().size)
            assertFalse(history.enabled())
            history.clearHistory()
            assertFalse(history.enabled())
        }
    }

    @Test fun newerDatabaseIsRefusedWithoutDeletingIt() {
        val file = File(cache,"history-${UUID.randomUUID()}.sqlite")
        try {
            SQLiteDatabase.openOrCreateDatabase(file,null).use { it.version=77 }
            assertTrue(runCatching { HistoryStore(file).close() }.isFailure)
            SQLiteDatabase.openOrCreateDatabase(file,null).use { assertEquals(77,it.version) }
        } finally { SQLiteDatabase.deleteDatabase(file) }
    }

    @Test fun abruptProcessLossRecoversOnlyCommittedTime() {
        // Optional standalone two-process probe. The test runner stops the seed process
        // from outside after the marker, while its second transaction is still open.
        val stage = InstrumentationRegistry.getArguments().getString("historyRestart")
        val file = File(cache,if (stage == null) "history-${UUID.randomUUID()}.sqlite" else "history-restart.sqlite")
        if (stage == "seed") {
            check(!file.exists())
            HistoryStore(file).use { it.append(delta(ms=20000,result=Outcome.OPEN)) }
            SQLiteDatabase.openOrCreateDatabase(file,null).use {
                it.beginTransaction()
                try {
                    it.execSQL("DELETE FROM events")
                    Log.i("HistoryRestart","READY pid=${android.os.Process.myPid()}")
                    Thread.sleep(45000)
                    error("External process stop did not arrive")
                } finally { it.endTransaction() }
            }
        }
        try {
            if (stage == null) HistoryStore(file).use { it.append(delta(ms=20000,result=Outcome.OPEN)) }
            HistoryStore(file).use { db ->
                val row = db.history().single()
                assertEquals(Outcome.INTERRUPTED,row.outcome)
                assertEquals(20000L,row.activeMs)
                assertNull(row.qualifiedAt)
                assertEquals(track,row.track)
                db.enable(false)
            }
            HistoryStore(file).use { assertFalse(it.enabled()) }
            Log.i("HistoryRestart","RECOVERED pid=${android.os.Process.myPid()}")
        } finally { SQLiteDatabase.deleteDatabase(file) }
    }

    @Test fun indexedStatisticsAndPersistenceMeasurements() = database { db ->
        val large = InstrumentationRegistry.getArguments().getString("historyBench") == "yes"
        val tracks = List(2000) { track.copy(mediaId="$it",title="Recording $it",artist="Artist ${it%120}",
            album="Album ${it%300}",albumArtist="Group ${it%25}") }
        fun event(i: Int) = delta(time=start+i*900000L,ms=180000).copy(track=tracks[i%tracks.size])
        fun measure(block: () -> Unit) = measureNanoTime(block)/1000000.0
        fun sample(n: Int) {
            val end = start+n*900000L
            val all = measure {
                val stats = db.stats(HistoryRange.ALL,utc)
                assertEquals(n.toLong(),stats.total.plays)
                assertEquals(n*180000L,stats.total.activeMs)
                assertEquals(minOf(n,2000),stats.recordings.ranked(RankBy.PLAYS).size)
            }
            val week = measure {
                assertEquals(minOf(n,672).toLong(), db.stats(HistoryRange(end-604800000,end),utc).total.plays)
            }
            val recent = measure { assertEquals(50,db.history(limit=50).size) }
            Log.i("HistoryBench","events=$n allMs=$all weekMs=$week latest50Ms=$recent")
        }
        val singles = (0 until 32).map { i -> val change = event(i); measure { db.append(change) } }.sorted()
        Log.i("HistoryBench","singleCommit medianMs=${singles[16]} p95Ms=${singles[30]}")
        var n = 32
        for (target in if (large) listOf(5000,50000) else listOf(500)) {
            val elapsed = measure {
                while (n < target) {
                    val batch = List(minOf(500,target-n)) { event(n++) }
                    db.batch(batch)
                }
            }
            Log.i("HistoryBench","through=$target batchLoadMs=$elapsed")
            sample(target)
        }
    }
}

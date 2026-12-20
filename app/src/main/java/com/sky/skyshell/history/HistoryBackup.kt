package com.sky.skyshell.history

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.DigestInputStream
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.util.UUID

internal data class ImportReport(val added: Int, val duplicates: Int)

/** Streaming SSHL v1. Never uses object deserialization or trusts stored totals. */
internal object HistoryBackup {
    private const val MAGIC = 0x5353484C
    private const val VERSION = 1
    private const val MAX_SPANS = 10_000_000L
    private const val MAX_DATE = 253402300799999L
    data class Header(val id: String, val track: Recording, val outcome: Outcome)

    class Writer(output: OutputStream) {
        private val digest = MessageDigest.getInstance("SHA-256")
        private val data = DataOutputStream(DigestOutputStream(output.buffered(), digest))
        private var count = 0L

        init {
            data.writeInt(MAGIC)
            data.writeInt(VERSION)
        }

        fun begin(event: ListenEvent) = with(data) {
            writeByte(1)
            writeUTF(event.id)
            val t = event.track
            for (s in listOf(t.mediaId,t.source,t.title,t.artist,t.album,t.albumArtist)) writeUTF(s)
            writeLong(t.durationMs)
            writeLong(t.size)
            writeLong(t.addedSeconds)
            writeUTF(if (event.outcome == Outcome.OPEN) Outcome.INTERRUPTED.name else event.outcome.name)
        }

        fun span(start: Long, stop: Long) {
            require(++count <= MAX_SPANS)
            data.writeByte(1)
            data.writeLong(start)
            data.writeLong(stop)
        }

        fun end() = data.writeByte(0)

        fun finish() {
            data.writeByte(0)
            data.write(digest.digest())
            data.flush()
        }
    }

    class Reader(input: InputStream) {
        private val digest = MessageDigest.getInstance("SHA-256")
        private val data = DataInputStream(DigestInputStream(input.buffered(), digest))
        private var count = 0L

        init {
            require(data.readInt() == MAGIC && data.readInt() == VERSION) { "Incompatible history backup" }
        }

        private fun marker(): Boolean = when (data.readUnsignedByte()) {
            1 -> true
            0 -> false
            else -> throw IllegalArgumentException("Invalid block marker")
        }

        fun next(): Header? {
            if (!marker()) {
                val actual = digest.digest()
                val expected = ByteArray(32)
                data.readFully(expected)
                require(MessageDigest.isEqual(expected,actual) && data.read() == -1) { "Invalid backup checksum" }
                return null
            }
            val id = data.readUTF()
            require(UUID.fromString(id).toString() == id)
            val t = Recording(data.readUTF(),data.readUTF(),data.readUTF(),data.readUTF(),data.readUTF(),
                data.readUTF(),data.readLong(),data.readLong(),data.readLong())
            require(t.mediaId.isNotBlank() || t.source.isNotBlank())
            require(t.durationMs >= 0 && t.size >= 0 && t.addedSeconds >= 0)
            val outcome = Outcome.valueOf(data.readUTF())
            require(outcome != Outcome.OPEN)
            return Header(id,t,outcome)
        }

        fun parts(consume: (Long, Span, Boolean) -> Unit) {
            require(marker())
            var index = 0L
            var previous: Long? = null
            do {
                require(++count <= MAX_SPANS)
                val start = data.readLong()
                val stop = data.readLong()
                require(start >= 0 && stop in 1..MAX_DATE && stop > start && previous != start)
                previous = stop
                val more = marker()
                consume(++index,Span(start,stop),!more)
            } while (more)
        }
    }
}

package com.sky.skyshell.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import kotlin.math.roundToInt

@UnstableApi
class ReplayGainAudioProcessor :
    BaseAudioProcessor() {

    @Volatile
    private var gainFactor =
        1f

    fun setGainFactor(
        factor: Float
    ) {
        gainFactor =
            factor
                .takeIf {
                    it.isFinite()
                }
                ?.coerceIn(
                    MIN_GAIN_FACTOR,
                    MAX_GAIN_FACTOR
                )
                ?: 1f
    }

    fun resetGain() {
        gainFactor =
            1f
    }

    override fun onConfigure(
        inputAudioFormat:
        AudioProcessor.AudioFormat
    ): AudioProcessor.AudioFormat {
        if (
            inputAudioFormat.encoding !=
            C.ENCODING_PCM_16BIT
        ) {
            throw AudioProcessor
                .UnhandledAudioFormatException(
                    inputAudioFormat
                )
        }

        return inputAudioFormat
    }

    override fun queueInput(
        inputBuffer:
        java.nio.ByteBuffer
    ) {
        val outputBuffer =
            replaceOutputBuffer(
                inputBuffer.remaining()
            )

        val currentGain =
            gainFactor

        while (
            inputBuffer.remaining() >=
            Short.SIZE_BYTES
        ) {
            val inputSample =
                inputBuffer.short
                    .toInt()

            val amplifiedSample =
                (
                        inputSample *
                                currentGain
                        )
                    .roundToInt()
                    .coerceIn(
                        Short.MIN_VALUE
                            .toInt(),
                        Short.MAX_VALUE
                            .toInt()
                    )

            outputBuffer.putShort(
                amplifiedSample
                    .toShort()
            )
        }

        while (
            inputBuffer.hasRemaining()
        ) {
            outputBuffer.put(
                inputBuffer.get()
            )
        }

        outputBuffer.flip()
    }

    private companion object {
        const val MIN_GAIN_FACTOR =
            0f

        /*
         * 16x linear gain is roughly +24 dB.
         * The service will normally request far less,
         * and ReplayGain peak protection can reduce it.
         */
        const val MAX_GAIN_FACTOR =
            16f
    }
}
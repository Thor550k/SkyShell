package com.sky.skyshell.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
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
        val safeFactor =
            if (factor.isFinite()) {
                factor.coerceIn(
                    MIN_GAIN_FACTOR,
                    MAX_GAIN_FACTOR
                )
            } else {
                1f
            }

        if (safeFactor != gainFactor) {
            gainFactor =
                safeFactor
        }
    }

    fun resetGain() {
        if (gainFactor != 1f) {
            gainFactor =
                1f
        }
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
        ByteBuffer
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

            val clampedSample =
                when {
                    amplifiedSample <
                            MIN_PCM_SAMPLE ->
                        MIN_PCM_SAMPLE

                    amplifiedSample >
                            MAX_PCM_SAMPLE ->
                        MAX_PCM_SAMPLE

                    else ->
                        amplifiedSample
                }

            outputBuffer.putShort(
                clampedSample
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

        const val MIN_PCM_SAMPLE =
            Short.MIN_VALUE.toInt()

        const val MAX_PCM_SAMPLE =
            Short.MAX_VALUE.toInt()
    }
}
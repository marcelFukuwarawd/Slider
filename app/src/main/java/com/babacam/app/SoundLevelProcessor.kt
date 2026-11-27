package com.babacam.app

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Deixa o áudio passar sem alteração e mede o volume (0–100) de cada bloco.
 * Funciona mesmo com o som do app no mudo, pois o volume é aplicado depois.
 */
@UnstableApi
class SoundLevelProcessor(private val onLevel: (Int) -> Unit) : BaseAudioProcessor() {

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val samples = inputBuffer.duplicate().order(ByteOrder.nativeOrder()).asShortBuffer()
        var sum = 0.0
        val n = samples.remaining()
        for (i in 0 until n) {
            val s = samples.get(i).toDouble()
            sum += s * s
        }
        if (n > 0) {
            val rms = sqrt(sum / n)
            val db = if (rms < 1) -90.0 else 20 * log10(rms / 32768.0)
            // -60 dBFS (silêncio) .. 0 dBFS (máximo) -> 0..100
            onLevel((((db + 60.0) / 60.0) * 100).toInt().coerceIn(0, 100))
        }
        val out = replaceOutputBuffer(remaining)
        out.put(inputBuffer)
        out.flip()
    }
}

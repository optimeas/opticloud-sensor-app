package com.optimeas.opticloudsensor.sensors

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import com.optimeas.opticloudsensor.core.SoundLevel
import com.optimeas.opticloudsensor.core.connection.Moment
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The item `soundLevel` (see `docs/spec/sensors.md`, Sound level). It reads the microphone only while it is active,
 * keeps no audio, and holds only the sum of the squared samples per chunk of 100 ms.
 */
class SoundMeter(context: Context) {
    val offered: Set<String> =
        if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)) setOf(SoundLevel.KEY) else emptySet()

    /** Without the audio processing of the platform where the phone supports it. */
    private val source = if (context.getSystemService(AudioManager::class.java)
            .getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
    ) {
        MediaRecorder.AudioSource.UNPROCESSED
    } else {
        MediaRecorder.AudioSource.VOICE_RECOGNITION
    }

    private class Chunk(val at: Long, val sumOfSquares: Double, val count: Int)

    private val chunks = ArrayDeque<Chunk>()
    /** The flag of the running recording; a read returns after one chunk, so the loop sees it within 100 ms. */
    private var running: AtomicBoolean? = null

    /** Starts or stops reading the microphone; the caller checks the permission and that the app is in the foreground. */
    @Synchronized
    fun setActive(on: Boolean) {
        if (on == (running != null)) return
        if (on) {
            val flag = AtomicBoolean(true)
            running = flag
            Thread({ record(flag) }, "sound").start()
        } else {
            running?.set(false)
            running = null
            synchronized(chunks) { chunks.clear() }
        }
    }

    /** The level over the audio since the previous tick, of the last maximum age; null without audio. */
    fun take(moment: Moment): Double? = synchronized(chunks) {
        val recent = chunks.filter { it.at >= moment.now - moment.maxAgeMillis }
        if (moment.tick) chunks.clear()
        val count = recent.sumOf { it.count }
        if (count == 0) null else SoundLevel.level(recent.sumOf { it.sumOfSquares } / count)
    }

    @SuppressLint("MissingPermission")
    private fun record(running: AtomicBoolean) {
        val chunkSize = SAMPLE_RATE / 10
        val bufferSize = maxOf(
            AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_FLOAT),
            chunkSize * 4 * 2,
        )
        val record = runCatching {
            AudioRecord(source, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_FLOAT, bufferSize)
        }.getOrNull()?.takeIf { it.state == AudioRecord.STATE_INITIALIZED } ?: return
        val buffer = FloatArray(chunkSize)
        try {
            record.startRecording()
            while (running.get()) {
                val read = record.read(buffer, 0, buffer.size, AudioRecord.READ_BLOCKING)
                if (read <= 0) break
                var sum = 0.0
                for (i in 0 until read) sum += buffer[i].toDouble() * buffer[i]
                synchronized(chunks) {
                    chunks.addLast(Chunk(System.currentTimeMillis(), sum, read))
                    // At most the maximum age of the longest send rate, so that nothing piles up.
                    while (chunks.size > MAX_CHUNKS) chunks.removeFirst()
                }
            }
        } finally {
            runCatching { record.stop() }
            record.release()
        }
    }

    private companion object {
        const val SAMPLE_RATE = 48_000
        const val MAX_CHUNKS = 72_000
    }
}

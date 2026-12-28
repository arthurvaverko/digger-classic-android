package com.diggerclassic.android

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pulls exact synthesized 16-bit mono PCM samples from the native Digger
 * PC-speaker engine (Popcorn theme, William Tell bonus, Chopin dirge, SFX)
 * and plays them via a low-latency AudioTrack stream.
 */
class DiggerAudioPlayer {
    private val running = AtomicBoolean(false)
    private val paused = AtomicBoolean(false)
    @Volatile
    private var thread: Thread? = null
    @Volatile
    private var audioTrack: AudioTrack? = null

    fun start() {
        if (!running.compareAndSet(false, true)) {
            paused.set(false)
            return
        }
        paused.set(false)
        thread = Thread({ runLoop() }, "DiggerAudio").apply {
            isDaemon = true
            start()
        }
    }

    fun pause() {
        paused.set(true)
        try {
            audioTrack?.pause()
        } catch (_: IllegalStateException) {
        }
    }

    fun resume() {
        paused.set(false)
        try {
            audioTrack?.play()
        } catch (_: IllegalStateException) {
        }
    }

    fun stop() {
        running.set(false)
        try {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.release()
        } catch (_: IllegalStateException) {
        } finally {
            audioTrack = null
        }
        thread?.interrupt()
        thread = null
    }

    private fun runLoop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)

        val sampleRate = DiggerNative.nativeGetAudioSampleRate().coerceIn(22050, 48000)
        val minBufBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)

        val bufferBytes = maxOf(minBufBytes, 2048)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(bufferBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        audioTrack = track
        if (!paused.get()) {
            track.play()
        }

        val chunkSamples = 512
        val pcm = ShortArray(chunkSamples)

        while (running.get()) {
            if (paused.get()) {
                try {
                    Thread.sleep(20)
                } catch (_: InterruptedException) {
                    break
                }
                continue
            }
            val n = DiggerNative.nativeFillAudio(pcm, chunkSamples)
            if (n > 0) {
                try {
                    track.write(pcm, 0, n, AudioTrack.WRITE_BLOCKING)
                } catch (_: IllegalStateException) {
                    break
                }
            }
        }
    }
}

package com.kittenml.tts.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * AudioPlayer: plays 24kHz float PCM audio via AudioTrack.
 *
 * Supports streaming playback and stop.
 */
class AudioPlayer {

    companion object {
        const val SAMPLE_RATE = 24000
        const val CHANNEL_CONFIG = AudioFormat.CHANNEL_OUT_MONO
        const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_FLOAT
    }

    private var audioTrack: AudioTrack? = null

    val isPlaying: Boolean
        get() = audioTrack?.playState == AudioTrack.PLAYSTATE_PLAYING

    /**
     * Play float audio samples at 24kHz mono.
     *
     * @param samples FloatArray of audio data
     */
    suspend fun play(samples: FloatArray) = withContext(Dispatchers.IO) {
        stop()

        val minBufSize = AudioTrack.getMinBufferSize(
            SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT
        )
        val bufSize = maxOf(minBufSize, samples.size * 4)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(CHANNEL_CONFIG)
                    .setEncoding(AUDIO_FORMAT)
                    .build()
            )
            .setBufferSizeInBytes(bufSize)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        audioTrack = track

        track.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING)
        track.play()

        // Wait for playback to finish
        while (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
            val playheadPos = track.playbackHeadPosition
            if (playheadPos >= samples.size) break
            kotlinx.coroutines.delay(100)
        }

        track.stop()
        track.release()
        audioTrack = null
    }

    /**
     * Stream play for large audio (chunked write).
     */
    suspend fun playStreaming(samples: FloatArray) = withContext(Dispatchers.IO) {
        stop()

        val minBufSize = AudioTrack.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
        val chunkSize = minBufSize / 4  // float = 4 bytes

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(CHANNEL_CONFIG)
                    .setEncoding(AUDIO_FORMAT)
                    .build()
            )
            .setBufferSizeInBytes(minBufSize * 4)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        audioTrack = track
        track.play()

        var offset = 0
        while (offset < samples.size) {
            if (track.playState != AudioTrack.PLAYSTATE_PLAYING) break
            val end = minOf(offset + chunkSize, samples.size)
            val written = track.write(samples, offset, end - offset, AudioTrack.WRITE_BLOCKING)
            if (written < 0) break
            offset += written
        }

        track.stop()
        track.release()
        audioTrack = null
    }

    fun stop() {
        val track = audioTrack ?: return
        try {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.pause()
                track.flush()
            }
            track.stop()
            track.release()
        } catch (e: Exception) {
            // Ignore errors during stop
        } finally {
            audioTrack = null
        }
    }

    fun release() {
        stop()
    }
}

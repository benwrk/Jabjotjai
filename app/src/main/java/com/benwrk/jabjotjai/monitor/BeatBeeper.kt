package com.benwrk.jabjotjai.monitor

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * A short tone, played once per beat. It follows the media volume, and must neither interrupt
 * what else is playing nor show up as media playing anywhere, so:
 *
 * - its usage is `USAGE_MEDIA` and its content type `CONTENT_TYPE_SONIFICATION`, "a beep or sound
 *   effect" ([BEEP_ATTRIBUTES]). Which volume stream these follow, the device's audio policy says
 *   first: `AudioAttributes.toVolumeStreamType` asks the product strategies the device configures,
 *   and only where they name none maps the usage, `USAGE_MEDIA` to the music stream, the one the
 *   media volume sets (SDK 37 source, read 2026-12-09). On an AOSP API 37 emulator they give the music
 *   stream (`BeepAttributesTest`); on the test phone's One UI that has not been looked at;
 * - it never requests audio focus. Another app is faded out or ducked only when an app requests
 *   focus; otherwise "the system mixes everything together"
 *   (developer.android.com/media/optimize/audio-focus, read 2026-11-27);
 * - it has no media session. The system's media controls are built from a `MediaSession` and its
 *   `MediaStyle` notification (developer.android.com/media/implement/surfaces/mobile, read
 *   2026-11-27).
 *
 * One streaming track plays for as long as the beeper is open, and a beep changes only what is
 * written next ([ToneStream]): nothing starts or stops at a beat (decision `0050`); [renew] moves the
 * stream onto a new track between two beeps (decision `0110`). Under and between
 * beeps it plays a faint hum, a 50 Hz sine at -60 dBFS, rather than digital silence: in files played on
 * the test phone, a beep lowered as the slider lowers it was even over the hum and uneven over silence.
 * The beep's gain scales the tone's samples rather than the track, whose gain would scale the hum too,
 * so that the hum is at the same level at every gain (decision `0106`). Below a gain of about 3e-5,
 * half a step divided by the tone's peak of 16,383, the slider below about 0.0055, every one of the
 * tone's samples rounds to zero, and a beep is 80 ms of the hum alone.
 *
 * A static track stopped, rewound and started again at each beat made each beep a little louder or
 * quieter than the last and crackle at its end on Bluetooth headphones (a Sudio C8, SBC at 44.1 kHz)
 * on the test phone, while the same tone played as one continuous stream, from a file or from a
 * track kept playing, was even and clean (heard on the test phone, 2026-11-30 and 2026-12-01).
 * Why restarting does that is unconfirmed. A track kept playing is a music track active for as long
 * as the beeper is open, which `AudioManager.isMusicActive` ("true if any music tracks are active",
 * SDK 37 source, read 2026-12-01) may report to other apps, so it is opened only while the beep is
 * wanted.
 *
 * A thread of its own writes the track, blocking while 60 ms are written ahead of what plays, so
 * [beep] only asks and returns at once. A beep sounds once its chunk is played: up to those 60 ms
 * after it is asked for, plus the output's own latency. Starting the static track took 72 to 86 ms
 * on the test phone (2026-11-27).
 *
 * @throws UnsupportedOperationException from the constructor if the device cannot open the track
 */
class BeatBeeper : AutoCloseable {

    private val stream = ToneStream(TONE, CHUNK_SAMPLES, SAMPLE_RATE_HZ)

    private val tracks = BeepWriter(stream, StreamTrack(openTrack()))

    /** Guards [open] against a track opened again by [renew] arriving as the beeper closes. */
    private val lock = Any()

    @Volatile private var open = true

    /** Why writing the track stopped, if it did; [beep] reports it. */
    @Volatile private var failure: IllegalStateException? = null

    // Started last, once everything it reads exists.
    private val writer = Thread(::writeWhileOpen, "BeatBeeper").also { it.start() }

    /**
     * Plays the tone at [gain] from its start, cutting off the previous one if it is still sounding.
     * The gain is linear, 1 leaves the tone unchanged and 0 silences it. It scales the tone's samples
     * as they are written, not the track: the track's own gain, `AudioTrack.setVolume`, "Sets the
     * specified output gain value on all channels of this track" (SDK 37 source, read 2026-12-09), so
     * it would scale the hum under and between beeps too, and is left at its default, 1.
     *
     * @throws IllegalStateException if writing the track has failed, so no beep can sound
     */
    fun beep(gain: Float) {
        failure?.let { throw it }
        stream.beep(gain)
    }

    /**
     * Opens the track again and moves the beep onto it, with no beep missed or cut short, no gap and no
     * step in the hum ([BeepWriter]): for a track Android 17 silenced when it was opened in the background,
     * which the audio server does not unsilence once the app is allowed to play (decision `0110`). The new
     * track is opened on a thread of its own, as opening waits on the audio server, while the old one plays
     * on. If it cannot be opened, the beep stays on the old one.
     */
    fun renew() {
        Log.i(TAG, "opening the beep's track again")
        Thread({
            val track = try {
                openTrack()
            } catch (e: UnsupportedOperationException) {
                Log.w(TAG, "could not open the beep's track again", e)
                return@Thread
            }
            synchronized(lock) {
                if (open) tracks.replaceWith(StreamTrack(track)) else track.release()
            }
        }, "BeatBeeper-renew").start()
    }

    override fun close() {
        synchronized(lock) { open = false }
        // A blocking write returns once a chunk's room is free, about 10 ms on a playing track.
        writer.join(CLOSE_WAIT_MS)
        tracks.close()
    }

    private fun writeWhileOpen() {
        try {
            tracks.start()
            var moves = 0
            while (open) {
                tracks.writeNext()
                if (tracks.moves != moves) {
                    moves = tracks.moves
                    Log.i(TAG, "the beep moved onto its track opened again, its hum written on by ${tracks.ranOn} samples to meet the beep's")
                }
            }
        } catch (e: IllegalStateException) {
            Log.w(TAG, "the beep's track stopped", e)
            failure = e
        }
    }

    /** The beep's track in streaming mode, writing 16-bit samples, for [BeepWriter]. */
    private class StreamTrack(private val track: AudioTrack) : ChunkTrack {
        override val capacity: Int = track.bufferSizeInFrames

        override fun write(samples: ShortArray): Int = track.write(samples, 0, samples.size)

        override fun writeWithoutBlocking(samples: ShortArray): Int = track.write(samples, 0, samples.size, AudioTrack.WRITE_NON_BLOCKING)

        override fun play() = track.play()

        override fun stop() = track.stop()

        override fun release() = track.release()
    }

    private companion object {
        const val TAG = "BeatBeeper"
        const val SAMPLE_RATE_HZ = 48_000

        /**
         * A new track for the beep, not yet playing.
         *
         * @throws UnsupportedOperationException if the device cannot open it
         */
        fun openTrack(): AudioTrack = AudioTrack.Builder()
            .setAudioAttributes(BEEP_ATTRIBUTES)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE_HZ)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(max(MIN_BUFFER_BYTES, LEAD_CHUNKS * CHUNK_SAMPLES * Short.SIZE_BYTES))
            .build()
            .also { track ->
                // The audio server may give the track a much larger buffer than asked for: 13,678
                // frames, about 285 ms, on the test phone with Bluetooth headphones (2026-12-01). Kept
                // full of silence, that put every beep about 285 ms late, so writes stop at a smaller
                // limit ("a write to this AudioTrack will not fill the buffer beyond this limit",
                // `setBufferSizeInFrames`, SDK 37 source, read 2026-12-01).
                val frames = track.setBufferSizeInFrames(LEAD_CHUNKS * CHUNK_SAMPLES)
                Log.i(TAG, "the beep's track writes $frames frames ahead, of ${track.bufferCapacityInFrames}")
            }

        /** 10 ms of samples, the unit a beep can start on. */
        const val CHUNK_SAMPLES = SAMPLE_RATE_HZ / 100

        /**
         * How many chunks are written ahead of what is playing: 60 ms, three of the 20 ms the
         * Bluetooth output took at a time on the test phone (896 frames at 44.1 kHz, `dumpsys
         * media.audio_flinger`, 2026-12-01), so a late write does not leave it short.
         */
        const val LEAD_CHUNKS = 6

        const val CLOSE_WAIT_MS = 500L

        val MIN_BUFFER_BYTES = AudioTrack.getMinBufferSize(SAMPLE_RATE_HZ, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)

        // The recipe for a monitor beep: a sine at 880 Hz, held at full level, with a short attack so
        // it does not click and a slightly longer release so its tail stays clean. By ear on the test
        // phone (2026-11-27), the same pitch as a 60 ms tone with 5 ms fades sounded like a "bloop",
        // and 1 kHz and 1.5 kHz with an added third harmonic too high.
        const val TONE_HZ = 880.0
        const val TONE_MS = 80
        const val ATTACK_MS = 5
        const val RELEASE_MS = 15

        /** The tone's peak, as a share of full scale. */
        const val PEAK = 0.5

        val TONE: ShortArray = run {
            val samples = SAMPLE_RATE_HZ * TONE_MS / 1_000
            val attack = SAMPLE_RATE_HZ * ATTACK_MS / 1_000
            val release = SAMPLE_RATE_HZ * RELEASE_MS / 1_000
            ShortArray(samples) { i ->
                val envelope = min(1.0, min(i.toDouble() / attack, (samples - 1 - i).toDouble() / release))
                (sin(2 * PI * TONE_HZ * i / SAMPLE_RATE_HZ) * envelope * PEAK * Short.MAX_VALUE).toInt().toShort()
            }
        }
    }
}

/** What the beep's track plays as: media, a sound effect (see [BeatBeeper]). */
internal val BEEP_ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_MEDIA)
    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
    .build()

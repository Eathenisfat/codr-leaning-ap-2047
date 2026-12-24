package com.codr.app.workspace

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.PlaybackParams
import com.codr.app.roblox.RobloxAssets
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Codr's own versions of Roblox's built-in sounds, made from sums and noise. Lengths match stage.luau. */
object Synth {
    const val RATE = 22050
    private val made = HashMap<String, ShortArray>()

    @Synchronized
    fun sound(name: String): ShortArray = made.getOrPut(name) { make(name) }

    private fun make(name: String): ShortArray {
        val r = Random(3)
        var phase = 0.0
        var low = 0.0
        fun tone(hz: Double): Double { phase += 2 * PI * hz / RATE; return sin(phase) }
        fun hiss() = r.nextDouble() * 2 - 1
        fun soft(amount: Double): Double { low += (hiss() - low) * amount; return low }
        fun render(seconds: Double, f: (Double) -> Double) = ShortArray((seconds * RATE).toInt()) { i ->
            val t = i / RATE.toDouble()
            val edge = min(1.0, min(t * 400, (seconds - t) * 100))
            (f(t).coerceIn(-1.0, 1.0) * edge * 26000).toInt().toShort()
        }
        fun note(n: Int) = 440 * 2.0.pow(n / 12.0)
        return when (name) {
            "ping" -> render(0.35) { exp(-it * 12) * 0.7 * tone(1320.0) }
            "bass" -> render(0.7) { exp(-it * 5) * (0.8 * tone(82.0) + 0.2 * sin(phase * 2)) }
            "slash" -> render(0.25) { sin(PI * it / 0.25) * soft(0.5) * 1.2 }
            "lunge" -> render(0.35) { sin(PI * it / 0.35).pow(2) * soft(0.3) * 1.8 }
            "unsheath" -> render(0.5) { (exp(-it * 6) * (0.35 * tone(2600 + 900 * it) + 0.2 * sin(phase * 1.51)) + 0.25 * exp(-it * 20) * hiss()) }
            "oof" -> render(0.35) { exp(-it * 6) * 0.8 * tone(300 - 380 * it) * (1 + 0.3 * sin(phase * 2)) }
            "button" -> render(0.12) { exp(-it * 40) * 0.8 * tone(660.0) }
            "click" -> render(0.06) { exp(-it * 90) * 0.8 * tone(1100.0) }
            "snap" -> render(0.08) { exp(-it * 80) * hiss() }
            "thud" -> render(0.25) { exp(-it * 18) * (0.9 * tone(120 - 200 * it) + 0.3 * soft(0.2)) }
            "boom" -> render(1.4) { exp(-it * 3.2) * (soft(0.09) * 3.2 + 0.5 * tone(60 - 20 * it)) }
            "launch" -> render(0.6) { exp(-it * 4) * soft(0.25) * 2 }
            "whoosh" -> render(0.8) { sin(PI * it / 0.8) * soft(0.12) * 3 }
            "victory" -> render(1.3) { t -> val n = intArrayOf(3, 7, 10, 15)[min(3, (t / 0.16).toInt())]; 0.5 * exp(-(t % 0.16) * (if (t < 0.48) 3 else 1) - max(0.0, t - 0.48) * 3) * (tone(note(n)) + 0.3 * sin(phase * 2)) }
            "splat" -> render(0.3) { exp(-it * 14) * soft(0.18) * 3 }
            "hit" -> render(0.15) { exp(-it * 28) * (0.6 * tone(220.0) + 0.4 * hiss()) }
            "jump" -> render(0.25) { exp(-it * 9) * 0.6 * tone(280 + 900 * it) }
            "splash" -> render(0.6) { exp(-it * 5) * soft(0.35) * 1.8 }
            else -> tune()
        }
    }

    /** Stands in for music that lives on Roblox: a short tune that loops cleanly. */
    private fun tune(): ShortArray {
        val lead = intArrayOf(0, 3, 7, 3, 5, 8, 12, 8, 3, 7, 10, 7, 2, 5, 10, 5)
        val bass = intArrayOf(-24, -19, -21, -14)
        val beat = RATE / 4
        return ShortArray(beat * lead.size) { i ->
            val n = i / beat
            val t = (i % beat) / RATE.toDouble()
            val b = (i % (beat * 4)) / RATE.toDouble()
            val a = 440 * 2.0.pow(lead[n] / 12.0)
            val c = 440 * 2.0.pow(bass[n / 4] / 12.0)
            ((0.28 * exp(-t * 7) * (sin(2 * PI * a * t) + 0.3 * sin(4 * PI * a * t)) + 0.3 * exp(-b * 1.2) * sin(2 * PI * c * b)) * 26000).toInt().toShort()
        }
    }
}

/** Plays the "sound" lines from stage.luau. */
class SoundPlayer(private val assets: RobloxAssets?, private val where: (Int) -> DoubleArray?, private val ears: () -> FloatArray, private val tell: (String) -> Unit) {
    private class Playing(val part: Int, var volume: Float, val near: Float, val far: Float) {
        var track: AudioTrack? = null
        var media: MediaPlayer? = null
        @Volatile var stopped = false
    }

    private val playing = HashMap<Int, Playing>()
    private val thread = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "game-sound").apply { isDaemon = true } }

    init {
        thread.scheduleWithFixedDelay({ runCatching { playing.values.forEach { loud(it) } } }, 100, 100, java.util.concurrent.TimeUnit.MILLISECONDS)
    }

    fun command(data: String) = run {
        val f = data.split('\t')
        val id = f[0].toInt()
        when (f[1]) {
            "stop" -> stop(id)
            "change" -> playing[id]?.let { p ->
                p.volume = f[3].toFloat()
                speed(p, f[4].toFloat())
                p.track?.let { if (f[5] == "0") runCatching { it.setLoopPoints(0, 0, 0) } }
                p.media?.isLooping = f[5] == "1"
                loud(p)
            }
            "play" -> {
                stop(id)
                val p = Playing(f[6].toInt(), f[3].toFloat(), f[7].toFloat(), f[8].toFloat())
                playing[id] = p
                val asset = f[2].removePrefix("asset ").takeIf { f[2].startsWith("asset ") }
                val loop = f[5] == "1"
                if (asset == null) {
                    synth(p, f[2], f[4].toFloat(), loop, f[9].toFloat())
                } else if (assets == null || !assets.hasKey) {
                    tell("nosound")
                    synth(p, "tune", f[4].toFloat(), loop, 0f)
                } else {
                    assets.file(asset) { file ->
                        run {
                            if (p.stopped) return@run
                            if (file == null) { tell("nosound"); synth(p, "tune", f[4].toFloat(), loop, 0f); return@run }
                            val m = MediaPlayer()
                            p.media = m
                            m.setDataSource(file.path)
                            m.prepare()
                            m.isLooping = loop
                            m.seekTo((f[9].toFloat() * 1000).toInt())
                            tell("soundlength $id ${m.duration / 1000.0}")
                            loud(p)
                            m.start()
                            speed(p, f[4].toFloat())
                        }
                    }
                }
            }
        }
    }

    private fun run(block: () -> Unit) { if (!thread.isShutdown) thread.execute { runCatching(block) } }

    private fun synth(p: Playing, name: String, speed: Float, loop: Boolean, from: Float) {
        val data = Synth.sound(name)
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(Synth.RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(data.size * 2).build()
        t.write(data, 0, data.size)
        p.track = t
        if (loop) t.setLoopPoints(0, data.size, -1)
        t.playbackHeadPosition = (from * Synth.RATE).toInt().coerceIn(0, data.size - 1)
        speed(p, speed)
        loud(p)
        t.play()
    }

    private fun speed(p: Playing, s: Float) {
        p.track?.playbackRate = (Synth.RATE * s).toInt().coerceIn(1000, Synth.RATE * 2)
        p.media?.let { if (it.isPlaying) it.playbackParams = PlaybackParams().setSpeed(s.coerceIn(0.1f, 6f)).setPitch(s.coerceIn(0.1f, 6f)) }
    }

    private fun loud(p: Playing) {
        var v = p.volume.coerceIn(0f, 1f)
        if (p.part >= 0) where(p.part)?.let { at ->
            val e = ears()
            val d = sqrt((0..2).sumOf { (at[it] - e[it]) * (at[it] - e[it]) }).toFloat()
            // Roblox's "inverse" roll-off
            v *= if (d <= p.near) 1f else if (d >= p.far) 0f else p.near / d
        }
        p.track?.setVolume(v)
        p.media?.setVolume(v, v)
    }

    private fun stop(id: Int) {
        val p = playing.remove(id) ?: return
        p.stopped = true
        p.track?.release()
        p.media?.release()
        p.track = null; p.media = null
    }

    fun stopAll() = run { for (id in playing.keys.toList()) stop(id) }

    fun close() {
        stopAll()
        thread.shutdown()
    }
}

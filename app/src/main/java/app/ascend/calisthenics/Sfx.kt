package app.ascend.calisthenics

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

enum class Sound {
    TICK, CLICK, HIT, CRIT, DEATH, VICTORY, LEVEL_UP, UNLOCK, LOOT, LEGENDARY, CHEST_SHAKE, PENALTY, BEEP, SHIELD, USE
}

/**
 * Retro sound effects synthesized in code: no audio assets.
 * Each sound is rendered once to a WAV in the cache dir, then played through SoundPool.
 */
object Sfx {
    @Volatile var enabled = true

    private var pool: SoundPool? = null
    private val ids = IntArray(Sound.entries.size)
    private const val RATE = 22050
    private const val VERSION = 1 // bump to regenerate cached files after changing a sound

    fun init(context: Context) {
        if (pool != null) return
        val p = SoundPool.Builder()
            .setMaxStreams(6)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .build()
        pool = p
        val dir = File(context.cacheDir, "sfx").apply { mkdirs() }
        thread(name = "sfx-gen") {
            Sound.entries.forEach { s ->
                val f = File(dir, "${s.name.lowercase()}_v$VERSION.wav")
                if (!f.exists()) writeWav(f, render(s))
                ids[s.ordinal] = p.load(f.path, 1)
            }
        }
    }

    fun play(s: Sound, rate: Float = 1f) {
        if (!enabled) return
        val id = ids[s.ordinal]
        if (id != 0) pool?.play(id, 1f, 1f, 1, 0, rate.coerceIn(0.5f, 2f))
    }

    // ------------------------------------------------------------ synthesis

    private class Buf(seconds: Double) {
        val d = FloatArray((seconds * RATE).toInt())
        fun add(start: Double, other: FloatArray, vol: Float = 1f) {
            val o = (start * RATE).toInt()
            for (i in other.indices) if (o + i in d.indices) d[o + i] += other[i] * vol
        }
    }

    private enum class Wave { SINE, SQUARE, TRI, SAW }

    private fun osc(w: Wave, phase: Double): Float {
        val p = phase - kotlin.math.floor(phase)
        return when (w) {
            Wave.SINE -> sin(2 * PI * p).toFloat()
            Wave.SQUARE -> if (p < 0.5) 0.6f else -0.6f
            Wave.TRI -> (if (p < 0.5) 4 * p - 1 else 3 - 4 * p).toFloat()
            Wave.SAW -> (2 * p - 1).toFloat() * 0.7f
        }
    }

    /** A tone sweeping from f0 to f1 with attack + exponential decay. */
    private fun tone(f0: Double, f1: Double, dur: Double, w: Wave = Wave.SINE, attack: Double = 0.005, decay: Double = 6.0): FloatArray {
        val n = (dur * RATE).toInt()
        val out = FloatArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i / RATE.toDouble()
            val k = t / dur
            val f = f0 * (f1 / f0).pow(k)
            phase += f / RATE
            val env = (if (t < attack) t / attack else 1.0) * exp(-decay * k) * (1 - k).coerceAtLeast(0.0).pow(0.3)
            out[i] = osc(w, phase) * env.toFloat()
        }
        return out
    }

    /** Low-passed noise burst. */
    private fun noise(dur: Double, cutoff: Double = 0.3, decay: Double = 8.0, seed: Int = 1): FloatArray {
        val n = (dur * RATE).toInt()
        val r = Random(seed)
        val out = FloatArray(n)
        var y = 0f
        for (i in 0 until n) {
            val k = i / n.toDouble()
            y += (cutoff * ((r.nextFloat() * 2 - 1) - y)).toFloat()
            out[i] = y * exp(-decay * k).toFloat()
        }
        return out
    }

    private fun note(name: String): Double {
        val names = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
        val octave = name.last().digitToInt()
        val idx = names.indexOf(name.dropLast(1))
        val midi = 12 * (octave + 1) + idx
        return 440.0 * 2.0.pow((midi - 69) / 12.0)
    }

    private fun render(s: Sound): FloatArray = when (s) {
        Sound.TICK -> Buf(0.05).apply { add(0.0, tone(1500.0, 1300.0, 0.04, Wave.SINE, decay = 9.0), 0.35f) }.d
        Sound.CLICK -> Buf(0.03).apply { add(0.0, tone(900.0, 700.0, 0.025, Wave.SQUARE, decay = 10.0), 0.18f) }.d
        Sound.HIT -> Buf(0.2).apply {
            add(0.0, noise(0.09, 0.5, 7.0, 3), 0.7f)
            add(0.0, tone(190.0, 55.0, 0.16, Wave.SINE, decay = 4.0), 0.9f)
        }.d
        Sound.CRIT -> Buf(0.35).apply {
            add(0.0, noise(0.1, 0.6, 6.0, 5), 0.8f)
            add(0.0, tone(220.0, 50.0, 0.2, Wave.SINE, decay = 3.0), 1f)
            add(0.03, tone(1400.0, 2100.0, 0.06, Wave.SQUARE, decay = 3.0), 0.25f)
            add(0.08, tone(2093.0, 2093.0, 0.25, Wave.SINE, decay = 5.0), 0.35f)
        }.d
        Sound.DEATH -> Buf(0.9).apply {
            add(0.0, noise(0.6, 0.15, 4.0, 9), 0.8f)
            add(0.0, tone(420.0, 40.0, 0.7, Wave.SAW, decay = 2.5), 0.45f)
            add(0.55, tone(180.0, 90.0, 0.2, Wave.SINE, decay = 5.0), 0.6f)
        }.d
        Sound.VICTORY -> Buf(1.2).apply {
            listOf("C5", "E5", "G5", "C6").forEachIndexed { i, n -> add(i * 0.09, tone(note(n), note(n), 0.18, Wave.SQUARE, decay = 4.0), 0.22f) }
            listOf("C5", "E5", "G5", "C6").forEach { add(0.38, tone(note(it), note(it), 0.75, Wave.TRI, decay = 2.5), 0.22f) }
        }.d
        Sound.LEVEL_UP -> Buf(1.2).apply {
            add(0.0, tone(300.0, 1400.0, 0.3, Wave.TRI, decay = 1.0), 0.3f)
            listOf("G5", "B5", "D6", "G6", "B6", "D7").forEachIndexed { i, n -> add(0.25 + i * 0.06, tone(note(n), note(n), 0.3, Wave.SINE, decay = 4.0), 0.3f) }
            listOf("G4", "D5", "G5").forEach { add(0.62, tone(note(it), note(it), 0.55, Wave.SQUARE, decay = 3.0), 0.12f) }
        }.d
        Sound.UNLOCK -> Buf(0.8).apply {
            add(0.0, tone(note("A5"), note("A5"), 0.6, Wave.SINE, decay = 4.0), 0.35f)
            add(0.12, tone(note("E6"), note("E6"), 0.6, Wave.SINE, decay = 4.0), 0.3f)
            add(0.12, tone(note("E6") * 2.01, note("E6") * 2.01, 0.3, Wave.SINE, decay = 6.0), 0.1f)
        }.d
        Sound.LOOT -> Buf(0.7).apply {
            add(0.0, tone(note("B5"), note("B5"), 0.08, Wave.SQUARE, decay = 3.0), 0.2f)
            add(0.07, tone(note("E6"), note("E6"), 0.5, Wave.SQUARE, decay = 5.0), 0.2f)
            add(0.07, tone(note("E7"), note("E7"), 0.4, Wave.SINE, decay = 6.0), 0.12f)
        }.d
        Sound.LEGENDARY -> Buf(1.6).apply {
            listOf("C6", "G6", "E6", "C7", "G6", "E7").forEachIndexed { i, n -> add(i * 0.07, tone(note(n), note(n), 0.4, Wave.SINE, decay = 4.0), 0.25f) }
            listOf("C5", "G5", "C6", "E6").forEach { add(0.45, tone(note(it), note(it), 1.1, Wave.TRI, decay = 2.0), 0.16f) }
        }.d
        Sound.CHEST_SHAKE -> Buf(0.12).apply {
            add(0.0, tone(160.0, 110.0, 0.08, Wave.SINE, decay = 6.0), 0.7f)
            add(0.0, noise(0.04, 0.4, 8.0, 11), 0.4f)
        }.d
        Sound.PENALTY -> Buf(1.1).apply {
            add(0.0, tone(110.0, 70.0, 1.0, Wave.SAW, attack = 0.05, decay = 1.5), 0.4f)
            add(0.0, tone(116.5, 74.0, 1.0, Wave.SAW, attack = 0.05, decay = 1.5), 0.4f)
            add(0.0, noise(0.5, 0.08, 3.0, 13), 0.5f)
        }.d
        Sound.BEEP -> Buf(0.35).apply {
            add(0.0, tone(1000.0, 1000.0, 0.11, Wave.SQUARE, decay = 1.0), 0.18f)
            add(0.18, tone(1000.0, 1000.0, 0.11, Wave.SQUARE, decay = 1.0), 0.18f)
        }.d
        Sound.SHIELD -> Buf(0.9).apply {
            listOf(600.0, 905.0, 1340.0, 1780.0).forEachIndexed { i, f -> add(0.0, tone(f, f, 0.85, Wave.SINE, decay = 3.0 + i), 0.22f) }
            add(0.0, noise(0.05, 0.7, 8.0, 17), 0.3f)
        }.d
        Sound.USE -> Buf(0.5).apply {
            for (i in 0 until 5) add(i * 0.06, tone(400.0 + i * 120, 700.0 + i * 160, 0.07, Wave.SINE, decay = 5.0), 0.3f)
            add(0.3, tone(note("C6"), note("C6"), 0.2, Wave.SINE, decay = 5.0), 0.25f)
        }.d
    }

    private fun writeWav(f: File, data: FloatArray) {
        val peak = data.maxOfOrNull { kotlin.math.abs(it) }?.coerceAtLeast(1f) ?: 1f
        val pcm = ByteBuffer.allocate(data.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        data.forEach { pcm.putShort(((it / peak) * 32000).toInt().toShort()) }
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + data.size * 2); put("WAVE".toByteArray())
            put("fmt ".toByteArray()); putInt(16); putShort(1); putShort(1); putInt(RATE); putInt(RATE * 2); putShort(2); putShort(16)
            put("data".toByteArray()); putInt(data.size * 2)
        }
        val tmp = File(f.path + ".tmp")
        FileOutputStream(tmp).use { it.write(h.array()); it.write(pcm.array()) }
        tmp.renameTo(f)
    }
}

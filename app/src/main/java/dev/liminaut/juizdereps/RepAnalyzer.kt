package dev.liminaut.juizdereps

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Ouve o microfone e julga cada "rep" (nota/par de cordas tocado) como
 * LIMPO ou SUJO usando o baseline calibrado em 2026-07-22 com 65 takes
 * reais de viola caipira: sustain(s) × rms >= 0.0099 separa limpo/sujo
 * com 92.1% de acerto. Os erros conhecidos do baseline são trasteio e
 * voz — mantêm energia e pedem feature espectral (próxima fase).
 */
class RepAnalyzer(
    private val onLevel: (rms: Double) -> Unit,
    private val onRep: (Rep) -> Unit,
) {
    data class Rep(
        val peakRms: Double,
        val meanRms: Double,
        val sustainSec: Double,
        val score: Double,
        val clean: Boolean,
    )

    companion object {
        const val SAMPLE_RATE = 44100
        const val CHUNK = 2048                    // ~46 ms por janela
        const val CLEAN_THRESHOLD = 0.0099        // baseline 22/07, 92.1%
        const val ONSET_FACTOR = 4.0              // rms > piso*4 dispara rep
        const val ONSET_MIN = 0.004               // nunca dispara abaixo disso
        const val SUSTAIN_FRACTION = 0.35         // sustain = tempo acima de 35% do pico
        const val RELEASE_MS = 350.0              // silêncio que encerra o rep
    }

    private var record: AudioRecord? = null
    private var thread: Thread? = null
    @Volatile private var running = false

    @SuppressLint("MissingPermission") // permissão checada pela Activity
    fun start() {
        if (running) return
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        val rec = AudioRecord(
            MediaRecorder.AudioSource.MIC, SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
            max(minBuf, CHUNK * 4)
        )
        record = rec
        running = true
        rec.startRecording()
        thread = Thread { loop(rec) }.also { it.start() }
    }

    fun stop() {
        running = false
        thread?.join(500)
        thread = null
        record?.run { runCatching { stop() }; release() }
        record = null
    }

    private fun loop(rec: AudioRecord) {
        val buf = ShortArray(CHUNK)
        val chunkSec = CHUNK.toDouble() / SAMPLE_RATE

        var noiseFloor = 0.002        // piso de ruído (EMA quando quieto)
        var inRep = false
        var peak = 0.0
        var sustainSec = 0.0
        var sumRms = 0.0
        var sustainWindows = 0
        var quietMs = 0.0

        while (running) {
            val n = rec.read(buf, 0, CHUNK)
            if (n <= 0) continue

            var acc = 0.0
            for (i in 0 until n) {
                val s = buf[i] / 32768.0
                acc += s * s
            }
            val rms = sqrt(acc / n)
            onLevel(rms)

            val onset = max(noiseFloor * ONSET_FACTOR, ONSET_MIN)

            if (!inRep) {
                if (rms > onset) {
                    inRep = true
                    peak = rms
                    sustainSec = 0.0
                    sumRms = 0.0
                    sustainWindows = 0
                    quietMs = 0.0
                } else {
                    // só aprende o piso fora de rep
                    noiseFloor = 0.95 * noiseFloor + 0.05 * rms
                }
            }

            if (inRep) {
                peak = max(peak, rms)
                if (rms >= peak * SUSTAIN_FRACTION) {
                    sustainSec += chunkSec
                    sumRms += rms
                    sustainWindows++
                    quietMs = 0.0
                } else if (rms < onset) {
                    quietMs += chunkSec * 1000
                    if (quietMs >= RELEASE_MS) {
                        inRep = false
                        if (sustainWindows > 0) {
                            val meanRms = sumRms / sustainWindows
                            val score = sustainSec * meanRms
                            onRep(
                                Rep(
                                    peakRms = peak,
                                    meanRms = meanRms,
                                    sustainSec = sustainSec,
                                    score = score,
                                    clean = score >= CLEAN_THRESHOLD,
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

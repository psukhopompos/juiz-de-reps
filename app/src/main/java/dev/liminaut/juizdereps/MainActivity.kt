package dev.liminaut.juizdereps

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlin.math.min

class MainActivity : AppCompatActivity() {

    private lateinit var verdictText: TextView
    private lateinit var detailText: TextView
    private lateinit var counterText: TextView
    private lateinit var levelBar: ProgressBar
    private lateinit var toggleButton: Button

    private var analyzer: RepAnalyzer? = null
    private var tone: ToneGenerator? = null
    private var cleanCount = 0
    private var dirtyCount = 0

    private val askMic = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) startListening() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        verdictText = findViewById(R.id.verdict)
        detailText = findViewById(R.id.detail)
        counterText = findViewById(R.id.counter)
        levelBar = findViewById(R.id.level)
        toggleButton = findViewById(R.id.toggle)

        tone = ToneGenerator(AudioManager.STREAM_MUSIC, 80)

        toggleButton.setOnClickListener {
            if (analyzer == null) ensurePermissionThenStart() else stopListening()
        }
        updateCounter()
    }

    private fun ensurePermissionThenStart() {
        val ok = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (ok) startListening() else askMic.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun startListening() {
        analyzer = RepAnalyzer(
            onLevel = { rms ->
                runOnUiThread { levelBar.progress = min(100, (rms * 800).toInt()) }
            },
            onRep = { rep ->
                runOnUiThread { showRep(rep) }
            },
        ).also { it.start() }
        toggleButton.text = getString(R.string.stop)
        verdictText.text = getString(R.string.listening)
        detailText.text = ""
    }

    private fun stopListening() {
        analyzer?.stop()
        analyzer = null
        toggleButton.text = getString(R.string.start)
        verdictText.text = getString(R.string.idle)
        levelBar.progress = 0
    }

    private fun showRep(rep: RepAnalyzer.Rep) {
        if (rep.clean) {
            cleanCount++
            verdictText.text = getString(R.string.clean)
            verdictText.setTextColor(getColor(R.color.clean))
            tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 120)
        } else {
            dirtyCount++
            verdictText.text = getString(R.string.dirty)
            verdictText.setTextColor(getColor(R.color.dirty))
            tone?.startTone(ToneGenerator.TONE_PROP_NACK, 200)
        }
        detailText.text = String.format(
            Locale.US,
            "score %.4f  ·  sustain %.2fs  ·  rms %.4f",
            rep.score, rep.sustainSec, rep.meanRms
        )
        updateCounter()
    }

    private fun updateCounter() {
        counterText.text = getString(R.string.counter, cleanCount, dirtyCount)
    }

    override fun onDestroy() {
        stopListening()
        tone?.release()
        tone = null
        super.onDestroy()
    }
}

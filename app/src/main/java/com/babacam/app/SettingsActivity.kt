package com.babacam.app

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import androidx.media3.common.util.UnstableApi
import com.babacam.app.databinding.ActivitySettingsBinding

@UnstableApi
class SettingsActivity : AppCompatActivity() {

    private lateinit var b: ActivitySettingsBinding
    private lateinit var prefs: Prefs

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_BabaCam_Settings)
        super.onCreate(savedInstanceState)
        b = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(b.root)
        prefs = Prefs(this)

        b.ip.setText(prefs.ip)
        b.port.setText(prefs.port.toString())
        b.path.setText(prefs.path)
        b.user.setText(prefs.user)
        b.password.setText(prefs.password)
        b.customUrl.setText(prefs.customUrl)
        b.forceTcp.isChecked = prefs.forceTcp
        b.alertEnabled.isChecked = prefs.alertEnabled
        b.threshold.value = prefs.threshold.toFloat().coerceIn(10f, 95f)
        b.sustain.value = prefs.sustainSeconds.toFloat().coerceIn(1f, 10f)

        listOf(b.ip, b.port, b.path, b.customUrl).forEach { it.doAfterTextChanged { updatePreview() } }
        b.threshold.addOnChangeListener { _, _, _ -> updateLabels() }
        b.sustain.addOnChangeListener { _, _, _ -> updateLabels() }
        updatePreview()
        updateLabels()

        b.save.setOnClickListener {
            save()
            MonitorService.start(this, reconnect = true)
            finish()
        }
    }

    private fun save() {
        prefs.ip = b.ip.text.toString()
        prefs.port = b.port.text.toString().toIntOrNull() ?: Prefs.DEFAULT_PORT
        prefs.path = b.path.text.toString().ifBlank { Prefs.DEFAULT_PATH }
        prefs.user = b.user.text.toString()
        prefs.password = b.password.text.toString()
        prefs.customUrl = b.customUrl.text.toString()
        prefs.forceTcp = b.forceTcp.isChecked
        prefs.alertEnabled = b.alertEnabled.isChecked
        prefs.threshold = b.threshold.value.toInt()
        prefs.sustainSeconds = b.sustain.value.toInt()
    }

    private fun updatePreview() {
        val custom = b.customUrl.text.toString().trim()
        val p = b.path.text.toString().trim().ifEmpty { Prefs.DEFAULT_PATH }
        val url = custom.ifEmpty {
            "rtsp://${b.ip.text.toString().trim()}:${b.port.text}" + (if (p.startsWith("/")) p else "/$p")
        }
        b.urlPreview.text = "Endereço usado: $url"
    }

    private fun updateLabels() {
        b.thresholdText.text = "Sensibilidade: alerta quando o som passar de ${b.threshold.value.toInt()}"
        b.sustainText.text = "Por pelo menos ${b.sustain.value.toInt()} s seguidos"
    }
}

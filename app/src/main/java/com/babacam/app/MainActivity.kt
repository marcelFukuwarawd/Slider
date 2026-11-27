package com.babacam.app

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.view.TextureView
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.babacam.app.databinding.ActivityMainBinding

@UnstableApi
class MainActivity : AppCompatActivity(), MonitorService.PlayerHost {

    private lateinit var b: ActivityMainBinding
    private lateinit var prefs: Prefs
    private var service: MonitorService? = null

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val s = (binder as MonitorService.LocalBinder).service
            service = s
            s.addListener(this@MainActivity)
            b.playerView.player = s.player
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            b.playerView.player = null
        }
    }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)
        prefs = Prefs(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        b.btnMute.setOnClickListener {
            val muted = !prefs.muted
            service?.setMuted(muted) ?: run { prefs.muted = muted }
            updateMuteButton()
        }
        b.btnPhoto.setOnClickListener { takePhoto() }
        b.btnRecord.setOnClickListener {
            service?.toggleRecording { msg -> toast(msg) } ?: toast("Conecte à câmera primeiro")
        }
        b.btnReconnect.setOnClickListener { MonitorService.start(this, reconnect = true) }
        b.btnSettings.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }
        b.btnStop.setOnClickListener {
            service?.stopEverything()
            finish()
        }

        askPermissions()
        if (!prefs.isConfigured()) {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
    }

    override fun onStart() {
        super.onStart()
        updateMuteButton()
        b.thresholdLabel.text = if (prefs.alertEnabled) "limite ${prefs.threshold}" else "alerta off"
        if (prefs.isConfigured()) {
            MonitorService.start(this)
            bindService(Intent(this, MonitorService::class.java), connection, 0)
        } else {
            b.status.text = "Toque em Config. para cadastrar a câmera"
        }
    }

    override fun onStop() {
        service?.removeListener(this)
        b.playerView.player = null
        if (service != null) unbindService(connection)
        service = null
        super.onStop()
    }

    private fun askPermissions() {
        val needed = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 33) needed += Manifest.permission.POST_NOTIFICATIONS
        if (Build.VERSION.SDK_INT <= 28) needed += Manifest.permission.WRITE_EXTERNAL_STORAGE
        val missing = needed.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray())
    }

    private fun takePhoto() {
        val tv = b.playerView.videoSurfaceView as? TextureView
        val bmp = tv?.bitmap
        if (bmp == null || service?.player == null) {
            toast("Sem imagem da câmera ainda")
            return
        }
        Thread {
            val ok = Gallery.savePhoto(this, bmp)
            runOnUiThread { toast(if (ok) "Foto salva na galeria (BabaCam)" else "Erro ao salvar foto") }
        }.start()
    }

    private fun updateMuteButton() {
        b.btnMute.text = if (prefs.muted) "Ativar som" else "Mudo"
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    // ---------- MonitorService.PlayerHost ----------

    override fun onStatus(text: String) {
        b.status.text = text
    }

    override fun onLevel(level: Int) {
        b.level.progress = level
    }

    override fun onRecording(recording: Boolean) {
        b.recBadge.visibility = if (recording) android.view.View.VISIBLE else android.view.View.GONE
        b.btnRecord.text = if (recording) "Parar gravação" else "Gravar"
    }

    override fun onPlayerChanged(player: ExoPlayer?) {
        b.playerView.player = player
    }

    override fun onServiceStopped() {
        b.playerView.player = null
        b.status.text = "Monitoramento parado"
    }
}

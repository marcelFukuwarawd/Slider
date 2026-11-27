package com.babacam.app

import android.Manifest
import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.util.Rational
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
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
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
            onPlayerChanged(s.player)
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

        // Voltar também minimiza para a janela flutuante, em vez de fechar.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!enterPip()) {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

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
        attachedPlayer?.removeListener(videoSizeListener)
        attachedPlayer = null
        b.playerView.player = null
        if (service != null) unbindService(connection)
        service = null
        super.onStop()
    }

    // ---------- Janela flutuante (Picture-in-Picture) ----------

    private var attachedPlayer: ExoPlayer? = null
    private val videoSizeListener = object : Player.Listener {
        override fun onVideoSizeChanged(videoSize: VideoSize) = updatePipParams()
    }

    private fun pipSupported() = Build.VERSION.SDK_INT >= 26 &&
        packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    private fun canPip() = pipSupported() && service?.player != null

    private fun buildPipParams(): PictureInPictureParams? {
        if (Build.VERSION.SDK_INT < 26) return null
        val size = service?.player?.videoSize
        var ratio = if (size != null && size.width > 0 && size.height > 0)
            Rational(size.width, size.height) else Rational(16, 9)
        // O Android só aceita proporções entre 1:2,39 e 2,39:1.
        val r = ratio.toFloat()
        if (r > 2.39f) ratio = Rational(239, 100)
        if (r < 1 / 2.39f) ratio = Rational(100, 239)
        val builder = PictureInPictureParams.Builder().setAspectRatio(ratio)
        if (Build.VERSION.SDK_INT >= 31) {
            // Entra sozinho na janela flutuante ao ir para a tela inicial.
            builder.setAutoEnterEnabled(canPip()).setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    private fun updatePipParams() {
        if (!pipSupported()) return
        buildPipParams()?.let { setPictureInPictureParams(it) }
    }

    /** Abre a janela flutuante. Retorna false se não for possível. */
    private fun enterPip(): Boolean {
        if (!canPip() || Build.VERSION.SDK_INT < 26) return false
        if (isInPictureInPictureMode) return true
        return runCatching { enterPictureInPictureMode(buildPipParams()!!) }.getOrDefault(false)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Android 12+ já entra sozinho (setAutoEnterEnabled); antes disso entramos aqui.
        if (Build.VERSION.SDK_INT in 26..30) enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPip: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPip, newConfig)
        val vis = if (isInPip) android.view.View.GONE else android.view.View.VISIBLE
        b.controls.visibility = vis
        b.status.visibility = vis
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
        attachedPlayer?.removeListener(videoSizeListener)
        attachedPlayer = player
        player?.addListener(videoSizeListener)
        b.playerView.player = player
        updatePipParams()
    }

    override fun onServiceStopped() {
        onPlayerChanged(null)
        b.status.text = "Monitoramento parado"
    }
}

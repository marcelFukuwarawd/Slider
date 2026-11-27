package com.babacam.app

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.wifi.WifiManager
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import java.util.concurrent.Executors

/**
 * Mantém a conexão com a câmera em segundo plano: toca o áudio/vídeo,
 * mede o som para o alerta de choro e cuida da gravação.
 */
@UnstableApi
class MonitorService : Service() {

    interface Listener {
        fun onStatus(text: String) {}
        fun onLevel(level: Int) {}
        fun onRecording(recording: Boolean) {}
    }

    inner class LocalBinder : Binder() {
        val service get() = this@MonitorService
    }

    private val binder = LocalBinder()
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val listeners = mutableSetOf<Listener>()
    private lateinit var prefs: Prefs
    private lateinit var recorder: Recorder

    var player: ExoPlayer? = null
        private set
    var status: String = "Desconectado"
        private set
    val isRecording get() = recorder.isRecording

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    // Estado do alerta
    @Volatile private var lastUiLevelAt = 0L
    @Volatile private var aboveSince = 0L
    @Volatile private var lastAboveAt = 0L
    @Volatile private var lastAlertAt = 0L

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        recorder = Recorder(this)
        createChannels()
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopEverything()
            return START_NOT_STICKY
        }
        ServiceCompat.startForeground(
            this, NOTIF_ID, buildOngoingNotification(),
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        )
        acquireLocks()
        if (intent?.action == ACTION_RECONNECT || player == null) connect()
        return START_STICKY
    }

    fun addListener(l: Listener) {
        listeners += l
        l.onStatus(status)
        l.onRecording(isRecording)
    }

    fun removeListener(l: Listener) {
        listeners -= l
    }

    fun setMuted(muted: Boolean) {
        prefs.muted = muted
        player?.volume = if (muted) 0f else 1f
    }

    // ---------- Conexão ----------

    fun connect() {
        main.removeCallbacks(reconnectRunnable)
        releasePlayer()
        if (!prefs.isConfigured()) {
            setStatus("Configure a câmera")
            return
        }
        setStatus("Conectando…")
        val processor = SoundLevelProcessor { level -> onSoundLevel(level) }
        val renderers = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setAudioProcessors(arrayOf(processor))
                .build()
        }
        val exo = ExoPlayer.Builder(this, renderers).build()
        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                when (state) {
                    Player.STATE_BUFFERING -> setStatus("Carregando…")
                    Player.STATE_READY -> setStatus("Ao vivo")
                    Player.STATE_ENDED -> scheduleReconnect("Transmissão encerrada")
                    else -> {}
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                scheduleReconnect("Erro: ${error.errorCodeName}")
            }
        })
        val source = RtspMediaSource.Factory()
            .setForceUseRtpTcp(prefs.forceTcp)
            .setTimeoutMs(10_000)
            .createMediaSource(MediaItem.fromUri(prefs.streamUrl()))
        exo.setMediaSource(source)
        exo.volume = if (prefs.muted) 0f else 1f
        exo.playWhenReady = true
        exo.prepare()
        player = exo
        listeners.forEach { (it as? PlayerHost)?.onPlayerChanged(exo) }
    }

    private val reconnectRunnable = Runnable { connect() }

    private fun scheduleReconnect(reason: String) {
        setStatus("$reason — tentando de novo em 5 s")
        main.removeCallbacks(reconnectRunnable)
        main.postDelayed(reconnectRunnable, 5_000)
    }

    private fun releasePlayer() {
        player?.release()
        player = null
        listeners.forEach { (it as? PlayerHost)?.onPlayerChanged(null) }
    }

    private fun setStatus(text: String) {
        main.post {
            status = text
            listeners.forEach { it.onStatus(text) }
            getSystemService(NotificationManager::class.java)
                .notify(NOTIF_ID, buildOngoingNotification())
        }
    }

    // ---------- Alerta de choro ----------

    /** Chamado na thread de áudio para cada bloco de som. */
    private fun onSoundLevel(level: Int) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastUiLevelAt > 100) {
            lastUiLevelAt = now
            main.post { listeners.forEach { it.onLevel(level) } }
        }
        if (!prefs.alertEnabled) return
        if (level >= prefs.threshold) {
            lastAboveAt = now
            if (aboveSince == 0L) aboveSince = now
            val sustainMs = prefs.sustainSeconds * 1000L
            if (now - aboveSince >= sustainMs && now - lastAlertAt > ALERT_COOLDOWN_MS) {
                lastAlertAt = now
                aboveSince = 0L
                main.post { showCryAlert() }
            }
        } else if (now - lastAboveAt > 800) {
            // Pequenas pausas (respiração entre choros) não zeram a contagem.
            aboveSince = 0L
        }
    }

    private fun showCryAlert() {
        val n = NotificationCompat.Builder(this, CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Bebê pode estar chorando")
            .setContentText("Som acima do limite detectado. Toque para ver a câmera.")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setVibrate(longArrayOf(0, 600, 300, 600, 300, 600))
            .setContentIntent(openAppIntent())
            .build()
        getSystemService(NotificationManager::class.java).notify(ALERT_ID, n)
    }

    // ---------- Gravação ----------

    fun toggleRecording(onDone: (String) -> Unit) {
        if (recorder.isRecording) {
            io.execute {
                val file = recorder.stop()
                val ok = file != null && Gallery.publishVideo(this, file)
                main.post {
                    listeners.forEach { it.onRecording(false) }
                    onDone(if (ok) "Vídeo salvo na galeria (BabaCam)" else "Não foi possível salvar o vídeo")
                }
            }
        } else {
            if (!prefs.isConfigured()) return onDone("Configure a câmera primeiro")
            recorder.start(prefs.streamUrl(), prefs.forceTcp) {
                main.post {
                    if (recorder.isRecording) io.execute { recorder.stop()?.delete() }
                    listeners.forEach { l -> l.onRecording(false) }
                    onDone("Erro na gravação (a câmera pode não aceitar 2 conexões)")
                }
            }
            listeners.forEach { it.onRecording(true) }
            onDone("Gravando…")
        }
    }

    // ---------- Ciclo de vida ----------

    fun stopEverything() {
        main.removeCallbacks(reconnectRunnable)
        if (recorder.isRecording) io.execute {
            recorder.stop()?.let { Gallery.publishVideo(this, it) }
        }
        releasePlayer()
        releaseLocks()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
        listeners.forEach { (it as? PlayerHost)?.onServiceStopped() }
    }

    override fun onDestroy() {
        main.removeCallbacks(reconnectRunnable)
        releasePlayer()
        releaseLocks()
        io.shutdown()
        super.onDestroy()
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireLocks() {
        if (wakeLock == null) {
            wakeLock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "BabaCam::monitor")
                .apply { acquire() }
        }
        if (wifiLock == null) {
            @Suppress("DEPRECATION")
            val mode = if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            else WifiManager.WIFI_MODE_FULL_HIGH_PERF
            wifiLock = (applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager)
                .createWifiLock(mode, "BabaCam::wifi")
                .apply { acquire() }
        }
    }

    private fun releaseLocks() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
        wifiLock?.takeIf { it.isHeld }?.release()
        wifiLock = null
    }

    // ---------- Notificações ----------

    private fun createChannels() {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_MONITOR, "Monitoramento", NotificationManager.IMPORTANCE_LOW)
        )
        val alert = NotificationChannel(CHANNEL_ALERT, "Alerta de choro", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Avisa quando a câmera detecta som alto"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 600, 300, 600, 300, 600)
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
            )
        }
        nm.createNotificationChannel(alert)
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun buildOngoingNotification(): Notification {
        val stop = PendingIntent.getService(
            this, 1, Intent(this, MonitorService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_MONITOR)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("BabaCam monitorando")
            .setContentText(status)
            .setOngoing(true)
            .setContentIntent(openAppIntent())
            .addAction(0, "Parar", stop)
            .build()
    }

    /** Implementado pela tela que mostra o vídeo. */
    interface PlayerHost : Listener {
        fun onPlayerChanged(player: ExoPlayer?)
        fun onServiceStopped()
    }

    companion object {
        const val ACTION_STOP = "com.babacam.app.STOP"
        const val ACTION_RECONNECT = "com.babacam.app.RECONNECT"
        private const val CHANNEL_MONITOR = "monitor"
        private const val CHANNEL_ALERT = "alert_cry"
        private const val NOTIF_ID = 1
        private const val ALERT_ID = 2
        private const val ALERT_COOLDOWN_MS = 30_000L

        fun start(context: Context, reconnect: Boolean = false) {
            val i = Intent(context, MonitorService::class.java)
            if (reconnect) i.action = ACTION_RECONNECT
            ContextCompat.startForegroundService(context, i)
        }
    }
}

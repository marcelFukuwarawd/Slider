package com.babacam.app

import android.content.Context
import android.net.Uri
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import java.io.File

/**
 * Grava o stream RTSP direto em MP4 (sem recodificar) usando a libVLC,
 * numa segunda conexão com a câmera.
 */
class Recorder(private val context: Context) {
    private var libVlc: LibVLC? = null
    private var player: MediaPlayer? = null
    var file: File? = null
        private set

    val isRecording get() = player != null

    fun start(url: String, forceTcp: Boolean, onError: () -> Unit) {
        if (isRecording) return
        val options = arrayListOf("--no-video-title-show", "--network-caching=1000")
        if (forceTcp) options += "--rtsp-tcp"
        val vlc = LibVLC(context, options)
        val out = Gallery.newRecordingFile(context)
        val media = Media(vlc, Uri.parse(url)).apply {
            addOption(":sout=#std{access=file,mux=mp4,dst='${out.absolutePath}'}")
            addOption(":sout-all")
            addOption(":sout-keep")
        }
        val mp = MediaPlayer(vlc)
        mp.media = media
        media.release()
        mp.setEventListener { ev ->
            if (ev.type == MediaPlayer.Event.EncounteredError) onError()
        }
        mp.play()
        libVlc = vlc
        player = mp
        file = out
    }

    /** Para a gravação (bloqueia; chame fora da thread principal). */
    fun stop(): File? {
        val mp = player ?: return null
        player = null
        mp.setEventListener(null)
        mp.stop()
        mp.release()
        libVlc?.release()
        libVlc = null
        return file.also { file = null }
    }
}

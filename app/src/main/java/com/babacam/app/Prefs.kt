package com.babacam.app

import android.content.Context
import android.net.Uri

/** Configurações salvas da câmera e do alerta. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("babacam", Context.MODE_PRIVATE)

    var ip: String
        get() = sp.getString("ip", "") ?: ""
        set(v) = sp.edit().putString("ip", v.trim()).apply()
    var port: Int
        get() = sp.getInt("port", DEFAULT_PORT)
        set(v) = sp.edit().putInt("port", v).apply()
    var path: String
        get() = sp.getString("path", DEFAULT_PATH) ?: DEFAULT_PATH
        set(v) = sp.edit().putString("path", v.trim()).apply()
    var user: String
        get() = sp.getString("user", "") ?: ""
        set(v) = sp.edit().putString("user", v.trim()).apply()
    var password: String
        get() = sp.getString("password", "") ?: ""
        set(v) = sp.edit().putString("password", v).apply()
    /** Se preenchida, substitui IP/porta/caminho. */
    var customUrl: String
        get() = sp.getString("customUrl", "") ?: ""
        set(v) = sp.edit().putString("customUrl", v.trim()).apply()
    var forceTcp: Boolean
        get() = sp.getBoolean("forceTcp", true)
        set(v) = sp.edit().putBoolean("forceTcp", v).apply()
    var alertEnabled: Boolean
        get() = sp.getBoolean("alertEnabled", true)
        set(v) = sp.edit().putBoolean("alertEnabled", v).apply()
    /** Limiar do alerta, 0–100 na mesma escala do medidor de som. */
    var threshold: Int
        get() = sp.getInt("threshold", 55)
        set(v) = sp.edit().putInt("threshold", v).apply()
    /** Segundos de som contínuo acima do limiar para disparar o alerta. */
    var sustainSeconds: Int
        get() = sp.getInt("sustain", 2)
        set(v) = sp.edit().putInt("sustain", v).apply()
    var muted: Boolean
        get() = sp.getBoolean("muted", false)
        set(v) = sp.edit().putBoolean("muted", v).apply()

    fun isConfigured() = customUrl.isNotEmpty() || ip.isNotEmpty()

    /** Monta a URL RTSP final, com usuário/senha quando informados. */
    fun streamUrl(): String {
        val base = customUrl.ifEmpty {
            val p = if (path.startsWith("/")) path else "/$path"
            "rtsp://$ip:$port$p"
        }
        if (user.isEmpty() || base.contains("@")) return base
        val uri = Uri.parse(base)
        val auth = Uri.encode(user) + ":" + Uri.encode(password)
        return uri.buildUpon().encodedAuthority(auth + "@" + uri.encodedAuthority).build().toString()
    }

    companion object {
        // Padrão conhecido das câmeras Motorola/Hubble (pode variar por modelo/firmware).
        const val DEFAULT_PORT = 6667
        const val DEFAULT_PATH = "/blinkhd"
    }
}

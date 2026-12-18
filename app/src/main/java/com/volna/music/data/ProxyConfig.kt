package com.volna.music.data

import org.json.JSONObject
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI

enum class ProxyType { HTTP, SOCKS5 }

data class ProxyConfig(
    val enabled: Boolean = false,
    val type: ProxyType = ProxyType.HTTP,
    val host: String = "",
    val port: Int = 8080,
    val username: String = "",
    val password: String = "",
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("enabled", enabled)
        put("type", type.name)
        put("host", host)
        put("port", port)
        put("username", username)
        put("password", password)
    }

    companion object {
        fun fromJson(raw: String?): ProxyConfig {
            if (raw.isNullOrBlank()) return ProxyConfig()
            return try {
                val o = JSONObject(raw)
                ProxyConfig(
                    enabled = o.optBoolean("enabled", false),
                    type = runCatching { ProxyType.valueOf(o.optString("type", "HTTP")) }.getOrDefault(ProxyType.HTTP),
                    host = o.optString("host", ""),
                    port = o.optInt("port", 8080),
                    username = o.optString("username", ""),
                    password = o.optString("password", ""),
                )
            } catch (t: Throwable) {
                ProxyConfig()
            }
        }
    }
}

/**
 * Hosts on the local network (the user's own Subsonic server, localhost, etc.)
 * are always reached directly: a proxy configured for YouTube Music is usually
 * remote and cannot route LAN addresses.
 */
internal fun isLocalNetworkHost(host: String?): Boolean {
    val h = host?.trim()?.trim('[', ']')?.lowercase().orEmpty()
    if (h.isEmpty()) return false
    if (h == "localhost" || h == "::1" || h == "0:0:0:0:0:0:0:1") return true
    if (h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".home") || h.endsWith(".internal")) return true
    if (!h.contains('.') && !h.contains(':')) return true // single-label hostname like "nas" or "myserver"
    val parts = h.split('.')
    if (parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }) {
        val a = parts[0].toInt()
        val b = parts[1].toInt()
        return when {
            a == 10 || a == 127 -> true
            a == 192 && b == 168 -> true
            a == 172 && b in 16..31 -> true
            a == 169 && b == 254 -> true
            else -> false
        }
    }
    if (h.contains(':')) {
        // IPv6 unique local (fc00::/7) and link-local (fe80::/10)
        return h.startsWith("fc") || h.startsWith("fd") || h.startsWith("fe8") ||
            h.startsWith("fe9") || h.startsWith("fea") || h.startsWith("feb")
    }
    return false
}

/**
 * Routes every HTTP/HTTPS connection made by our OkHttp client through the proxy
 * selected in the settings. Because the configuration is read on every request,
 * changes in the settings take effect immediately, without restarting the player.
 */
class DynamicProxySelector(private val provider: () -> ProxyConfig) : ProxySelector() {
    override fun select(uri: URI?): MutableList<Proxy> {
        if (isLocalNetworkHost(uri?.host)) {
            return mutableListOf(Proxy.NO_PROXY)
        }
        val cfg = provider()
        if (!cfg.enabled || cfg.host.isBlank() || cfg.port !in 1..65535) {
            return mutableListOf(Proxy.NO_PROXY)
        }
        val type = if (cfg.type == ProxyType.SOCKS5) Proxy.Type.SOCKS else Proxy.Type.HTTP
        // Resolve the proxy host here: both OkHttp's HTTP proxy route and the
        // JDK SOCKS implementation expect a resolved socket address.
        val address = InetSocketAddress(cfg.host.trim(), cfg.port)
        return mutableListOf(Proxy(type, address))
    }

    override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) {
        // Nothing to do: the request itself fails with IOException and the UI shows the error.
    }
}

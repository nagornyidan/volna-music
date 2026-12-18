package com.volna.music.data

import org.json.JSONObject

/**
 * Normalises a pasted Deezer ARL cookie value: trims whitespace, surrounding
 * quotes and an optional "arl=" prefix. The token itself is kept as-is.
 */
fun normalizeDeezerArl(raw: String): String {
    var value = raw.trim()
    if (value.startsWith("arl=", ignoreCase = true)) value = value.substring(4).trim()
    if (value.length >= 2 && (
            (value.startsWith("\"") && value.endsWith("\"")) ||
                (value.startsWith("'") && value.endsWith("'"))
            )
    ) {
        value = value.substring(1, value.length - 1).trim()
    }
    return value
}

/** A resolved Deezer audio URL. [crypted] means the stream must be decrypted with DeezerCrypto. */
data class DeezerResolvedStream(
    val url: String,
    val crypted: Boolean,
    val format: String = "",
)

/** Configuration of a Subsonic-compatible music server (Navidrome, Airsonic, Gonic, ...). */
data class SubsonicConfig(
    val url: String = "",
    val username: String = "",
    val password: String = "",
) {
    val isConfigured: Boolean
        get() = url.isNotBlank() && username.isNotBlank()

    fun toJson(): JSONObject = JSONObject().apply {
        put("url", url)
        put("username", username)
        put("password", password)
    }

    companion object {
        fun fromJson(raw: String?): SubsonicConfig {
            if (raw.isNullOrBlank()) return SubsonicConfig()
            return try {
                val o = JSONObject(raw)
                SubsonicConfig(
                    url = o.optString("url", ""),
                    username = o.optString("username", ""),
                    password = o.optString("password", ""),
                )
            } catch (t: Throwable) {
                SubsonicConfig()
            }
        }
    }
}

data class SubsonicAlbum(
    val id: String,
    val name: String,
    val artist: String,
    val coverUrl: String = "",
    val songCount: Int = 0,
    val year: Int = 0,
)

data class LyricLine(
    val timeMs: Long,
    val text: String,
)

data class Lyrics(
    val plain: String,
    val synced: List<LyricLine> = emptyList(),
)

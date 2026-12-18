package com.volna.music.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Random
import java.util.concurrent.ConcurrentHashMap

/** Subsonic API error (code + message from the server). */
class SubsonicException(val code: Int, message: String) : IOException(message)

private const val API_USER_AGENT = "VolnaMusic/1.1 (Android; personal music client)"

// Deezer's web client is picky about the User-Agent of internal API calls.
private const val DEEZER_USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/79.0.3945.130 Safari/537.36"
private const val DEEZER_GW_URL = "https://www.deezer.com/ajax/gw-light.php"
private const val DEEZER_MEDIA_URL = "https://media.deezer.com/v1/get_url"
private val JSON_BODY_TYPE = "application/json; charset=utf-8".toMediaType()

private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

private fun md5Hex(input: String): String =
    MessageDigest.getInstance("MD5")
        .digest(input.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

private fun subsonicBase(raw: String): String {
    var base = raw.trim().trimEnd('/')
    if (base.isEmpty()) return ""
    if (!base.startsWith("http://", ignoreCase = true) && !base.startsWith("https://", ignoreCase = true)) {
        base = "http://$base"
    }
    if (base.endsWith("/rest", ignoreCase = true)) base = base.dropLast(5)
    return base.trimEnd('/')
}

/**
 * Builds a Subsonic API URL with salted MD5 token authentication. Works with
 * Navidrome, Airsonic, Gonic, Subsonic and other compatible servers.
 */
fun subsonicUrl(cfg: SubsonicConfig, endpoint: String, params: List<Pair<String, String>> = emptyList()): String {
    val base = subsonicBase(cfg.url)
    val salt = Random().nextInt(0x7fffffff).toString(16).padStart(8, '0')
    val token = md5Hex(cfg.password + salt)
    val query = buildList {
        add("u" to cfg.username)
        add("t" to token)
        add("s" to salt)
        add("v" to "1.16.1")
        add("c" to "Volna")
        addAll(params)
    }.joinToString("&") { (key, value) -> "$key=${enc(value)}" }
    return "$base/rest/$endpoint?$query"
}

fun subsonicStreamUrl(cfg: SubsonicConfig, songId: String): String =
    subsonicUrl(cfg, "stream.view", listOf("id" to songId))

fun subsonicCoverUrl(cfg: SubsonicConfig, coverId: String, size: Int = 400): String =
    subsonicUrl(cfg, "getCoverArt.view", listOf("id" to coverId, "size" to size.toString()))

/**
 * Integrations with external libraries and lyrics: Subsonic-compatible servers,
 * VK (audio API with user's access token) and LRCLIB lyrics.
 */
class ExternalRepository(private val client: OkHttpClient) {

    // ------------------------------------------------------------------ HTTP helpers

    private fun getText(url: String, headers: Map<String, String> = emptyMap()): Pair<Int, String> {
        val builder = Request.Builder().url(url).header("User-Agent", API_USER_AGENT)
        headers.forEach { (key, value) -> builder.header(key, value) }
        client.newCall(builder.build()).execute().use { response ->
            return response.code to (response.body?.string().orEmpty())
        }
    }

    private fun getJsonObject(url: String, headers: Map<String, String> = emptyMap()): JSONObject {
        val (code, body) = getText(url, headers)
        if (code !in 200..299) throw IOException("Сервер ответил кодом $code")
        return try {
            JSONObject(body)
        } catch (t: Throwable) {
            throw IOException("Некорректный ответ сервера")
        }
    }

    // ------------------------------------------------------------------ Subsonic

    private fun subsonicApi(
        cfg: SubsonicConfig,
        endpoint: String,
        params: List<Pair<String, String>> = emptyList(),
    ): JSONObject {
        val url = subsonicUrl(cfg, endpoint, params + ("f" to "json"))
        val root = getJsonObject(url)
        val resp = root.optJSONObject("subsonic-response")
            ?: throw IOException("Неожиданный ответ Subsonic-сервера")
        if (resp.optString("status") != "ok") {
            val err = resp.optJSONObject("error")
            val code = err?.optInt("code", 0) ?: 0
            val msg = err?.optString("message").orEmpty().ifBlank { "Ошибка Subsonic ($code)" }
            throw SubsonicException(code, msg)
        }
        return resp
    }

    suspend fun subsonicPing(cfg: SubsonicConfig): TestResult = withContext(Dispatchers.IO) {
        try {
            if (!cfg.isConfigured) {
                TestResult(false, "Укажите адрес сервера и логин")
            } else {
                val resp = subsonicApi(cfg, "ping.view")
                val type = resp.optString("type")
                val version = resp.optString("version")
                val extra = listOf(type, version).filter { it.isNotBlank() }.joinToString(" ")
                TestResult(true, "Сервер доступен" + if (extra.isNotBlank()) " · $extra" else "")
            }
        } catch (t: Throwable) {
            TestResult(false, humanizeError(t))
        }
    }

    suspend fun subsonicSearch(cfg: SubsonicConfig, query: String, limit: Int = 30): List<Track> =
        withContext(Dispatchers.IO) {
            val resp = subsonicApi(
                cfg,
                "search3.view",
                listOf(
                    "query" to query,
                    "songCount" to limit.toString(),
                    "albumCount" to "0",
                    "artistCount" to "0",
                    "videoCount" to "0",
                ),
            )
            val songs = resp.optJSONObject("searchResult3")?.optJSONArray("song") ?: JSONArray()
            parseSubsonicSongs(cfg, songs)
        }

    suspend fun subsonicRandom(cfg: SubsonicConfig, limit: Int = 50): List<Track> =
        withContext(Dispatchers.IO) {
            val resp = subsonicApi(cfg, "getRandomSongs.view", listOf("size" to limit.toString()))
            val songs = resp.optJSONObject("randomSongs")?.optJSONArray("song") ?: JSONArray()
            parseSubsonicSongs(cfg, songs)
        }

    suspend fun subsonicAlbums(cfg: SubsonicConfig, limit: Int = 20): List<SubsonicAlbum> =
        withContext(Dispatchers.IO) {
            val resp = subsonicApi(
                cfg,
                "getAlbumList2.view",
                listOf("type" to "newest", "size" to limit.toString()),
            )
            val arr = resp.optJSONObject("albumList2")?.optJSONArray("album") ?: JSONArray()
            val out = ArrayList<SubsonicAlbum>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                if (id.isBlank()) continue
                val coverId = o.optString("coverArt").ifBlank { id }
                out += SubsonicAlbum(
                    id = id,
                    name = o.optString("name").ifBlank { "Альбом" },
                    artist = o.optString("artist").ifBlank { "Неизвестный исполнитель" },
                    coverUrl = subsonicCoverUrl(cfg, coverId),
                    songCount = o.optInt("songCount"),
                    year = o.optInt("year"),
                )
            }
            out
        }

    suspend fun subsonicAlbum(cfg: SubsonicConfig, albumId: String): List<Track> =
        withContext(Dispatchers.IO) {
            val resp = subsonicApi(cfg, "getAlbum.view", listOf("id" to albumId))
            val songs = resp.optJSONObject("album")?.optJSONArray("song") ?: JSONArray()
            parseSubsonicSongs(cfg, songs)
        }

    private fun parseSubsonicSongs(cfg: SubsonicConfig, arr: JSONArray): List<Track> {
        val out = ArrayList<Track>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val rawId = o.optString("id")
            if (rawId.isBlank()) continue
            val coverId = o.optString("coverArt").ifBlank { rawId }
            out += Track(
                id = "sub_$rawId",
                title = o.optString("title").ifBlank { "Без названия" },
                artist = o.optString("artist").ifBlank {
                    o.optString("displayArtist").ifBlank { "Неизвестный исполнитель" }
                },
                durationSec = o.optLong("duration"),
                thumbnailUrl = subsonicCoverUrl(cfg, coverId),
                source = TrackSource.SUBSONIC,
                album = o.optString("album"),
            )
        }
        return out.distinctBy { it.id }
    }

    // ------------------------------------------------------------------ VK

    /**
     * Loads VK audio: the user's own music library when [query] is blank, or
     * search results otherwise. Requires a user access token with audio access.
     */
    suspend fun vkLoad(token: String, query: String, limit: Int = 30): List<Track> =
        withContext(Dispatchers.IO) {
            val accessToken = token.trim()
            if (accessToken.isEmpty()) throw IOException("VK: укажите access token в настройках источника")
            val method = if (query.isBlank()) "audio.get" else "audio.search"
            val params = mutableListOf(
                "access_token" to accessToken,
                "v" to "5.131",
                "count" to limit.toString(),
            )
            if (query.isNotBlank()) params += "q" to query
            val url = "https://api.vk.com/method/$method?" +
                params.joinToString("&") { (key, value) -> "$key=${enc(value)}" }
            val json = getJsonObject(url)
            json.optJSONObject("error")?.let { err ->
                val msg = err.optString("error_msg").ifBlank { "ошибка API" }
                throw IOException("VK: $msg")
            }
            val items: JSONArray = when (val resp = json.opt("response")) {
                is JSONArray -> resp
                is JSONObject -> resp.optJSONArray("items") ?: JSONArray()
                else -> JSONArray()
            }
            val out = ArrayList<Track>()
            for (i in 0 until items.length()) {
                val o = items.optJSONObject(i) ?: continue
                val stream = o.optString("url")
                // VK does not return playable URLs for every token/app; skip those.
                if (stream.isBlank()) continue
                val artist = o.optString("artist").ifBlank { o.optString("performer") }
                val albumObj = o.optJSONObject("album")
                val thumb = albumObj?.optJSONObject("thumb")
                val cover = thumb?.optString("photo_600").orEmpty()
                    .ifBlank { thumb?.optString("photo_300").orEmpty() }
                val rawId = "${o.optLong("owner_id")}_${o.optLong("id")}"
                out += Track(
                    id = "vk_$rawId",
                    title = o.optString("title").ifBlank { "Без названия" },
                    artist = artist.ifBlank { "Неизвестный исполнитель" },
                    durationSec = o.optLong("duration"),
                    thumbnailUrl = cover,
                    source = TrackSource.VK,
                    streamUrl = stream,
                    album = albumObj?.optString("title").orEmpty(),
                )
            }
            out
        }

    // ------------------------------------------------------------------ Deezer (ARL + internal API)

    /**
     * Per-ARL session for Deezer's internal gw-light API. The ARL cookie itself
     * is the only stored credential; the CSRF token (checkForm), the media
     * license token and the account's quality rights are refreshed from it.
     */
    private class DeezerSession(val arl: String) {
        @Volatile var checkForm: String = ""
        @Volatile var licenseToken: String = ""
        @Volatile var canStreamHq: Boolean = false
        @Volatile var canStreamLossless: Boolean = false
        @Volatile var country: String = ""
        @Volatile var offerName: String = ""
        @Volatile var userName: String = ""
        @Volatile var userId: Long = 0L
        val cookies = ConcurrentHashMap<String, String>()
    }

    private val deezerSessions = ConcurrentHashMap<String, DeezerSession>()
    private val deezerLock = Any()

    private fun deezerHttp(url: String, body: JSONObject, session: DeezerSession): JSONObject {
        val cookie = buildString {
            append("arl=").append(session.arl)
            session.cookies.forEach { (name, value) ->
                if (name != "arl") append("; ").append(name).append('=').append(value)
            }
        }
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", DEEZER_USER_AGENT)
            .header("Accept", "application/json, text/plain, */*")
            .header("Cookie", cookie)
            .post(body.toString().toRequestBody(JSON_BODY_TYPE))
            .build()
        client.newCall(request).execute().use { response ->
            response.headers.values("Set-Cookie").forEach { raw ->
                val pair = raw.substringBefore(';')
                val eq = pair.indexOf('=')
                if (eq > 0) {
                    val name = pair.substring(0, eq).trim()
                    val value = pair.substring(eq + 1).trim()
                    val expired = raw.contains("Max-Age=0", ignoreCase = true)
                    if (name.isNotEmpty()) {
                        if (expired) session.cookies.remove(name) else session.cookies[name] = value
                    }
                }
            }
            if (response.code !in 200..299) {
                when (response.code) {
                    403 -> throw IOException(
                        "Deezer: доступ запрещён (403). Возможно, сервис недоступен в вашем регионе — включите прокси."
                    )
                    429 -> throw IOException("Deezer: слишком много запросов (429). Подождите немного.")
                    else -> throw IOException("Deezer: сервер ответил кодом ${response.code}")
                }
            }
            val text = response.body?.string().orEmpty()
            if (text.isBlank()) throw IOException("Deezer: пустой ответ сервера")
            return try {
                JSONObject(text)
            } catch (t: Throwable) {
                throw IOException("Deezer: некорректный ответ сервера")
            }
        }
    }

    private fun deezerHasValue(value: Any?): Boolean = when (value) {
        null, JSONObject.NULL -> false
        is JSONArray -> value.length() > 0
        is JSONObject -> value.length() > 0
        is String -> value.isNotBlank() && value != "null"
        else -> true
    }

    private fun deezerDescribeRawError(value: Any?): String = when (value) {
        null, JSONObject.NULL -> ""
        is JSONArray -> {
            val first = value.optJSONObject(0)
            if (first != null) {
                val code = first.optInt("code", 0)
                val message = first.optString("message")
                when {
                    message.isNotBlank() && code != 0 -> "код $code: $message"
                    message.isNotBlank() -> message
                    code != 0 -> "код $code"
                    else -> first.toString()
                }
            } else value.toString()
        }
        is JSONObject -> {
            val message = value.optString("message")
            if (message.isNotBlank()) {
                message
            } else {
                val key = value.keys().asSequence().firstOrNull().orEmpty()
                if (key.isBlank()) value.toString() else key
            }
        }
        else -> value.toString()
    }

    private fun deezerErrorText(raw: JSONObject): String {
        val err = raw.opt("error") ?: return ""
        if (!deezerHasValue(err)) return ""
        if (err is JSONObject) {
            val key = err.keys().asSequence().firstOrNull().orEmpty()
            if (key.isBlank()) return err.toString()
            val value = err.opt(key)
            val detail = if (value == null || value == JSONObject.NULL) "" else value.toString()
            return if (detail.isBlank() || detail == "null") key else "$key: $detail"
        }
        return deezerDescribeRawError(err)
    }

    private fun deezerIsTokenError(text: String): Boolean {
        val lower = text.lowercase()
        return lower.contains("gateway_error") || lower.contains("valid_token_required") ||
            lower.contains("invalid api token") || lower.contains("invalid csrf token")
    }

    /** POST deezer.getUserData for [session], updating its token, rights and profile. */
    private fun deezerFetchUserData(session: DeezerSession): JSONObject {
        val url = "$DEEZER_GW_URL?api_version=1.0&api_token=null&input=3&method=deezer.getUserData"
        val raw = deezerHttp(url, JSONObject(), session)
        val errText = deezerErrorText(raw)
        if (errText.isNotBlank()) throw IOException("Deezer: $errText")
        val results = raw.optJSONObject("results") ?: throw IOException("Deezer: неожиданный ответ сервера")
        val user = results.optJSONObject("USER")
        val userId = user?.optLong("USER_ID", 0L) ?: 0L
        if (userId == 0L) {
            throw IOException("Deezer: ARL не подошёл или аккаунт не авторизован. Получите новый ARL на deezer.com.")
        }
        val checkForm = results.optString("checkForm")
        if (checkForm.isBlank()) throw IOException("Deezer: сервер не выдал токен сессии")
        val options = user?.optJSONObject("OPTIONS")
        val first = user?.optString("FIRSTNAME").orEmpty().trim()
        val last = user?.optString("LASTNAME").orEmpty().trim()
        session.checkForm = checkForm
        session.licenseToken = options?.optString("license_token").orEmpty()
        session.canStreamHq = options?.optBoolean("web_hq", false) == true ||
            options?.optBoolean("mobile_hq", false) == true
        session.canStreamLossless = options?.optBoolean("web_lossless", false) == true ||
            options?.optBoolean("mobile_lossless", false) == true
        session.country = options?.optString("license_country").orEmpty()
            .ifBlank { results.optString("COUNTRY") }
        session.offerName = results.optString("OFFER_NAME")
        session.userName = user?.optString("BLOG_NAME").orEmpty().trim()
            .ifBlank { listOf(first, last).filter { it.isNotBlank() }.joinToString(" ") }
            .ifBlank { user?.optString("EMAIL").orEmpty().trim() }
        session.userId = userId
        return results
    }

    private fun deezerGetSession(arlRaw: String, forceRefresh: Boolean = false): DeezerSession {
        val arl = normalizeDeezerArl(arlRaw)
        if (arl.isBlank()) throw IOException("Deezer: укажите ARL в настройках источника")
        if (!forceRefresh) deezerSessions[arl]?.let { return it }
        synchronized(deezerLock) {
            if (!forceRefresh) deezerSessions[arl]?.let { return it }
            val session = if (forceRefresh) DeezerSession(arl) else deezerSessions[arl] ?: DeezerSession(arl)
            deezerFetchUserData(session)
            if (deezerSessions.size >= 4) deezerSessions.clear()
            deezerSessions[arl] = session
            return session
        }
    }

    /** Calls an internal gw-light method, refreshing the CSRF token once if needed. */
    private fun deezerGwCall(
        session: DeezerSession,
        method: String,
        args: JSONObject = JSONObject(),
    ): JSONObject {
        synchronized(session) {
            var refreshed = false
            while (true) {
                val token = session.checkForm.ifBlank { "null" }
                val url = "$DEEZER_GW_URL?api_version=1.0&api_token=${enc(token)}&input=3&method=${enc(method)}"
                val raw = deezerHttp(url, args, session)
                val errText = deezerErrorText(raw)
                if (errText.isNotBlank()) {
                    if (deezerIsTokenError(errText) && !refreshed) {
                        refreshed = true
                        deezerFetchUserData(session)
                        continue
                    }
                    throw IOException("Deezer: $errText")
                }
                return raw.optJSONObject("results") ?: throw IOException("Deezer: неожиданный ответ сервера")
            }
        }
    }

    /** Checks the ARL cookie and reports the account, region and allowed audio quality. */
    suspend fun deezerTest(arlRaw: String): TestResult = withContext(Dispatchers.IO) {
        try {
            val arl = normalizeDeezerArl(arlRaw)
            if (arl.isBlank()) {
                TestResult(false, "Вставьте ARL из cookie сайта deezer.com")
            } else {
                synchronized(deezerLock) { deezerSessions.remove(arl) }
                val session = deezerGetSession(arl, forceRefresh = true)
                val who = session.userName.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                val region = session.country.takeIf { it.isNotBlank() }?.let { " · регион $it" }.orEmpty()
                val tier = session.offerName.ifBlank { "аккаунт Deezer" }
                val quality = when {
                    session.canStreamLossless -> "FLAC и MP3 320 кбит/с"
                    session.canStreamHq -> "MP3 320 кбит/с"
                    else -> "MP3 128 кбит/с"
                }
                TestResult(true, "Вход выполнен$who$region · $tier · доступно: $quality")
            }
        } catch (t: Throwable) {
            TestResult(false, humanizeError(t))
        }
    }

    /** Searches Deezer tracks via the account's internal web API. */
    suspend fun deezerSearch(arlRaw: String, query: String, limit: Int = 40): List<Track> =
        withContext(Dispatchers.IO) {
            val q = query.trim()
            if (q.isBlank()) return@withContext emptyList()
            val session = deezerGetSession(arlRaw)
            val args = JSONObject().apply {
                put("query", q)
                put("start", 0)
                put("nb", limit)
                put("suggest", true)
                put("artist_suggest", true)
                put("top_tracks", true)
            }
            val results = deezerGwCall(session, "deezer.pageSearch", args)
            val arr = results.optJSONObject("TRACK")?.optJSONArray("data") ?: JSONArray()
            val out = ArrayList<Track>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val rawId = o.optString("SNG_ID").ifBlank {
                    o.optLong("SNG_ID", 0L).takeIf { it > 0 }?.toString().orEmpty()
                }
                if (rawId.isBlank() || rawId == "0") continue
                val artists = o.optJSONArray("ARTISTS")
                val artistNames = ArrayList<String>()
                if (artists != null) {
                    for (j in 0 until artists.length()) {
                        artists.optJSONObject(j)?.optString("ART_NAME").orEmpty().trim()
                            .takeIf { it.isNotBlank() }?.let { artistNames += it }
                    }
                }
                val artist = artistNames.distinct().joinToString(" & ")
                    .ifBlank { o.optString("ART_NAME").trim() }
                    .ifBlank { "Неизвестный исполнитель" }
                val cover = o.optString("ALB_PICTURE").trim()
                out += Track(
                    id = "dz_$rawId",
                    title = o.optString("SNG_TITLE").trim().ifBlank { "Без названия" },
                    artist = artist,
                    durationSec = o.optLong("DURATION", 0L).coerceAtLeast(0L),
                    thumbnailUrl = if (cover.isBlank()) "" else
                        "https://e-cdns-images.dzcdn.net/images/cover/$cover/500x500-000000-80-0-0.jpg",
                    source = TrackSource.DEEZER,
                    album = o.optString("ALB_TITLE").trim(),
                )
            }
            out.distinctBy { it.id }.take(limit)
        }

    private fun deezerTrackData(session: DeezerSession, trackId: String): JSONObject {
        val args = JSONObject().put("SNG_ID", trackId)
        val page = try {
            deezerGwCall(session, "deezer.pageTrack", args)
        } catch (t: Throwable) {
            null
        }
        val fromPage = page?.optJSONObject("DATA")
        if (fromPage != null && fromPage.optString("TRACK_TOKEN").isNotBlank()) return fromPage
        val direct = deezerGwCall(session, "song.getData", args)
        if (direct.optString("TRACK_TOKEN").isBlank() && direct.optString("SNG_ID").isBlank()) {
            throw IOException("Deezer: трек не найден или недоступен")
        }
        return direct
    }

    /**
     * Obtains a full-length stream URL for a Deezer track through media.deezer.com/v1/get_url.
     * Format preference follows the app quality toggle and account rights:
     * high → FLAC (if lossless) → MP3_320 (if HQ) → MP3_128; saver → MP3_128.
     * The returned [DeezerResolvedStream.crypted] flag tells the player to decrypt
     * the stream with [DeezerCrypto] (CDN URLs containing "/mobile/" or "/media/").
     */
    suspend fun deezerResolveStream(
        arlRaw: String,
        trackId: String,
        highQuality: Boolean,
    ): DeezerResolvedStream = withContext(Dispatchers.IO) {
        val id = trackId.trim().removePrefix("dz_")
        if (id.isBlank() || id.any { !it.isDigit() }) {
            throw IOException("Deezer: некорректный идентификатор трека")
        }
        val session = deezerGetSession(arlRaw)
        val data = deezerTrackData(session, id)
        val trackToken = data.optString("TRACK_TOKEN")
        if (trackToken.isBlank()) throw IOException("Deezer: трек недоступен (нет токена воспроизведения)")
        if (session.licenseToken.isBlank()) deezerFetchUserData(session)

        val formats = ArrayList<String>()
        if (highQuality) {
            if (session.canStreamLossless) formats += "FLAC"
            if (session.canStreamHq) formats += "MP3_320"
        }
        formats += "MP3_128"

        var geolocked = false
        var lastError = ""
        var refreshed = false
        var resolved: DeezerResolvedStream? = null
        while (resolved == null) {
            geolocked = false
            lastError = ""
            for (format in formats) {
                val body = JSONObject().apply {
                    put("license_token", session.licenseToken)
                    put("media", JSONArray().put(JSONObject().apply {
                        put("type", "FULL")
                        put("formats", JSONArray().put(JSONObject().apply {
                            put("cipher", "BF_CBC_STRIPE")
                            put("format", format)
                        }))
                    }))
                    put("track_tokens", JSONArray().put(trackToken))
                }
                val raw = try {
                    deezerHttp(DEEZER_MEDIA_URL, body, session)
                } catch (e: IOException) {
                    lastError = e.message.orEmpty()
                    continue
                }
                val topErr = raw.opt("errors")
                if (deezerHasValue(topErr)) {
                    lastError = deezerDescribeRawError(topErr)
                    continue
                }
                val data0 = raw.optJSONArray("data")?.optJSONObject(0)
                if (data0 == null) {
                    lastError = "сервер не вернул данные о потоке"
                    continue
                }
                val itemErr = data0.opt("errors")
                if (deezerHasValue(itemErr)) {
                    val errObj = if (itemErr is JSONArray) itemErr.optJSONObject(0) else itemErr as? JSONObject
                    val code = errObj?.optInt("code", 0) ?: 0
                    val message = errObj?.optString("message").orEmpty()
                    if (code == 2002) geolocked = true
                    lastError = if (message.isNotBlank()) "код $code: $message" else "код $code"
                    continue
                }
                val srcUrl = data0.optJSONObject("media")?.optJSONArray("sources")
                    ?.optJSONObject(0)?.optString("url").orEmpty()
                if (srcUrl.isBlank()) {
                    lastError = "сервер не вернул ссылку на поток"
                    continue
                }
                val crypted = srcUrl.contains("/mobile/") || srcUrl.contains("/media/")
                resolved = DeezerResolvedStream(srcUrl, crypted, format)
                break
            }
            if (resolved != null) break
            // The cached license token can go stale; refresh it once and retry.
            // Geolocation blocks will not change, so skip the pointless retry then.
            if (!refreshed && !geolocked) {
                refreshed = true
                val ok = runCatching { deezerFetchUserData(session) }.isSuccess
                if (!ok) break
                continue
            }
            break
        }
        resolved?.let { return@withContext it }

        val lowerError = lastError.lowercase()
        when {
            geolocked || lowerError.contains("country") || lowerError.contains("geoloc") ->
                throw IOException(
                    "Deezer: трек недоступен в вашем регионе. Включите прокси в стране, где Deezer работает, и проверьте ARL."
                )
            lowerError.contains("sufficient rights") || lowerError.contains("license") ->
                throw IOException("Deezer: аккаунт не имеет прав на этот трек. Проверьте ARL и тариф Deezer.")
            else -> throw IOException(
                "Deezer: не удалось получить поток" + (if (lastError.isNotBlank()) " ($lastError)" else "")
            )
        }
    }

    // ------------------------------------------------------------------ lyrics (LRCLIB)

    suspend fun fetchLyrics(track: Track): Lyrics? = withContext(Dispatchers.IO) {
        val title = track.title.trim()
        if (title.isBlank()) return@withContext null
        val artist = track.artist.trim()
            .takeUnless { it.equals("Неизвестный исполнитель", ignoreCase = true) }
            .orEmpty()
        val hasRealDuration = track.durationSec > 45
        val headers = mapOf("User-Agent" to API_USER_AGENT)
        val candidates = mutableListOf<JSONObject>()

        fun load(url: String) {
            val (code, body) = getText(url, headers)
            if (code !in 200..299) return
            val arr = runCatching { JSONArray(body) }.getOrNull() ?: return
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { candidates += it }
        }

        val first = StringBuilder("https://lrclib.net/api/search?track_name=${enc(title)}")
        if (artist.isNotBlank()) first.append("&artist_name=${enc(artist)}")
        load(first.toString())
        if (candidates.none { hasAnyLyrics(it) }) {
            load("https://lrclib.net/api/search?q=${enc((artist + " " + title).trim())}")
        }

        val usable = candidates.filter { hasAnyLyrics(it) }
        if (usable.isEmpty()) return@withContext null
        val chosen = if (hasRealDuration) {
            usable.minByOrNull { candidate ->
                val instrumental = candidate.optBoolean("instrumental", false)
                if (instrumental || candidate.optDouble("duration", 0.0) <= 0.0) {
                    Double.MAX_VALUE / 2
                } else {
                    kotlin.math.abs(candidate.optDouble("duration", 0.0) - track.durationSec.toDouble())
                }
            } ?: usable.first()
        } else {
            usable.firstOrNull { it.optString("syncedLyrics").isNotBlank() } ?: usable.first()
        }

        val instrumental = chosen.optBoolean("instrumental", false)
        val synced = parseSyncedLyrics(chosen.optString("syncedLyrics"))
        var plain = chosen.optString("plainLyrics").trim()
        if (plain.isBlank() && synced.isNotEmpty()) {
            plain = synced.joinToString("\n") { it.text }.trim()
        }
        if (plain.isBlank() && synced.isEmpty()) {
            if (instrumental) Lyrics("Инструментальная композиция", emptyList()) else null
        } else {
            Lyrics(plain, synced)
        }
    }

    private fun hasAnyLyrics(o: JSONObject): Boolean =
        o.optString("plainLyrics").isNotBlank() ||
            o.optString("syncedLyrics").isNotBlank() ||
            o.optBoolean("instrumental", false)
}

private val SYNCED_LINE_REGEX = Regex("""^\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]\s*(.*)$""")
private val WORD_TIME_REGEX = Regex("""<\d+(?::\d+){0,2}(?:[.,]\d+)?>""")

/** Parses LRC-format synced lyrics ("[mm:ss.xx] text") into timed lines. */
fun parseSyncedLyrics(raw: String): List<LyricLine> {
    if (raw.isBlank()) return emptyList()
    val out = ArrayList<LyricLine>()
    for (line in raw.lineSequence()) {
        val match = SYNCED_LINE_REGEX.find(line.trim()) ?: continue
        val minutes = match.groupValues[1].toLongOrNull() ?: continue
        val seconds = match.groupValues[2].toLongOrNull() ?: 0L
        val fraction = match.groupValues[3]
        val millis = when (fraction.length) {
            0 -> 0L
            1 -> (fraction.toLongOrNull() ?: 0L) * 100L
            2 -> (fraction.toLongOrNull() ?: 0L) * 10L
            else -> fraction.take(3).toLongOrNull() ?: 0L
        }
        val text = match.groupValues[4].replace(WORD_TIME_REGEX, "").trim()
        out += LyricLine(minutes * 60_000L + seconds * 1000L + millis, text)
    }
    return out.sortedBy { it.timeMs }
}

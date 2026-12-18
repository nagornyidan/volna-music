package com.volna.music.data

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** Pure unit tests for the new source helpers (no network). */
class ExternalSourcesUnitTest {

    @Test
    fun parsesSyncedLyrics() {
        val raw = """
            [ti:Demo]
            [ar:Artist]
            [00:12.34]First line
            [01:02.5]Second line
            [00:05]Zero
            [00:20.00]<00:20.00>Word <00:20.80>timed
            [01:00.123]Millis
        """.trimIndent()
        val lines = parseSyncedLyrics(raw)
        assertEquals(5, lines.size)
        assertEquals(5_000L, lines[0].timeMs)
        assertEquals("Zero", lines[0].text)
        assertEquals(12_340L, lines[1].timeMs)
        assertEquals("First line", lines[1].text)
        assertEquals(20_000L, lines[2].timeMs)
        assertEquals("Word timed", lines[2].text)
        assertEquals(60_123L, lines[3].timeMs)
        assertEquals("Millis", lines[3].text)
        assertEquals(62_500L, lines[4].timeMs)
        assertEquals("Second line", lines[4].text)
        assertTrue(parseSyncedLyrics("").isEmpty())
        assertTrue(parseSyncedLyrics("no timestamps here").isEmpty())
    }

    @Test
    fun buildsSubsonicUrlWithSaltedToken() {
        val cfg = SubsonicConfig(url = "http://192.168.1.10:4533/", username = "alice", password = "secret")
        val url = subsonicStreamUrl(cfg, "song 42")
        assertTrue(url.startsWith("http://192.168.1.10:4533/rest/stream.view?"))
        val query = url.substringAfter("?").split("&").associate {
            val idx = it.indexOf('=')
            it.substring(0, idx) to java.net.URLDecoder.decode(it.substring(idx + 1), "UTF-8")
        }
        assertEquals("alice", query["u"])
        assertEquals("1.16.1", query["v"])
        assertEquals("Volna", query["c"])
        assertEquals("song 42", query["id"])
        val salt = query.getValue("s")
        assertEquals(8, salt.length)
        val expected = MessageDigest.getInstance("MD5")
            .digest(("secret$salt").toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        assertEquals(expected, query["t"])
        // Base URL with trailing /rest is normalised.
        assertEquals(
            "http://host:4533/rest/ping.view?",
            subsonicUrl(SubsonicConfig("host:4533/rest/", "u", "p"), "ping.view").substringBefore("u="),
        )
    }

    @Test
    fun detectsLocalNetworkHosts() {
        assertTrue(isLocalNetworkHost("192.168.1.5"))
        assertTrue(isLocalNetworkHost("10.0.0.7"))
        assertTrue(isLocalNetworkHost("172.16.0.1"))
        assertTrue(isLocalNetworkHost("172.31.255.254"))
        assertTrue(isLocalNetworkHost("127.0.0.1"))
        assertTrue(isLocalNetworkHost("localhost"))
        assertTrue(isLocalNetworkHost("nas"))
        assertTrue(isLocalNetworkHost("music.local"))
        assertFalse(isLocalNetworkHost("172.32.0.1"))
        assertFalse(isLocalNetworkHost("8.8.8.8"))
        assertFalse(isLocalNetworkHost("api.vk.com"))
        assertFalse(isLocalNetworkHost(null))
    }
}

/** Live checks for the external sources that need no credentials. */
class ExternalSourcesLiveTest {

    private fun client() = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    @Test
    fun lrclibLyrics() = runBlocking {
        val external = ExternalRepository(client())
        val track = Track(
            id = "test",
            title = "In the End",
            artist = "Linkin Park",
            durationSec = 216,
            thumbnailUrl = "",
        )
        val lyrics = external.fetchLyrics(track)
        println("LYRICS found=${lyrics != null} synced=${lyrics?.synced?.size} plainLen=${lyrics?.plain?.length}")
        assertNotNull("Expected lyrics from LRCLIB", lyrics)
        assertTrue(lyrics!!.plain.isNotBlank())
        assertTrue(lyrics.synced.isNotEmpty())
    }

    @Test
    fun soundCloudSearchAndResolve() = runBlocking {
        val client = client()
        NewPipe.init(OkHttpDownloader { client }, Localization("ru", "RU"), ContentCountry("RU"))
        val repo = MusicRepository(client)
        val tracks = repo.searchSoundCloud("NoCopyrightSounds", 5)
        println("SC tracks=${tracks.size} first=${tracks.firstOrNull()?.title} / ${tracks.firstOrNull()?.artist} url=${tracks.firstOrNull()?.streamUrl}")
        assertTrue("Expected SoundCloud results", tracks.isNotEmpty())
        val first = tracks.first()
        assertEquals(TrackSource.SOUNDCLOUD, first.source)
        assertTrue(first.streamUrl.startsWith("http"))
        // Some results are Go+ (paid) tracks: they fail with a clear message, so
        // try the results until a free playable track is found.
        var resolved: Pair<Track, MusicRepository.ResolvedStream>? = null
        for (candidate in tracks) {
            try {
                val stream = repo.resolveSoundCloudStream(candidate.streamUrl)
                resolved = candidate to stream
                println("SC resolved track=${candidate.title} / ${candidate.artist} hls=${stream.isHls} url=${stream.url.take(120)}")
                break
            } catch (e: java.io.IOException) {
                println("SC skip ${candidate.title}: ${e.message}")
            }
        }
        assertNotNull("Expected at least one playable SoundCloud result", resolved)
        val stream = resolved!!.second
        assertTrue(stream.url.startsWith("http"))
        // Free SoundCloud tracks are HLS-only today; the player must pick HLS.
        assertTrue("Expected HLS stream, got ${stream.url}", stream.isHls)
        val request = Request.Builder().url(stream.url).build()
        client.newCall(request).execute().use { response ->
            val bytes = response.body?.bytes() ?: ByteArray(0)
            println("SC playlist code=${response.code} bytes=${bytes.size} type=${response.header("Content-Type")}")
            assertTrue("SoundCloud playlist failed with ${response.code}", response.code == 200)
            assertTrue(bytes.isNotEmpty())
            val playlist = String(bytes, Charsets.UTF_8)
            assertTrue(playlist.contains("#EXTM3U"))
            val segment = playlist.lineSequence()
                .map { it.trim() }
                .firstOrNull { it.startsWith("https://") && !it.contains("init.mp4") }
            assertNotNull("Expected a segment URL in the HLS playlist", segment)
            val segReq = Request.Builder().url(segment!!).header("Range", "bytes=0-4095").build()
            client.newCall(segReq).execute().use { segResp ->
                val segBytes = segResp.body?.bytes() ?: ByteArray(0)
                println("SC segment code=${segResp.code} bytes=${segBytes.size} type=${segResp.header("Content-Type")}")
                assertTrue("SoundCloud segment failed with ${segResp.code}", segResp.code == 200 || segResp.code == 206)
                assertTrue(segBytes.isNotEmpty())
            }
        }
    }

    @Test
    fun deezerRejectsInvalidArl() = runBlocking {
        // No real ARL is available in the build environment: this exercises the real
        // deezer.getUserData endpoint through ExternalRepository and verifies that a
        // bad cookie is rejected with a human-readable Russian message.
        val external = ExternalRepository(client())
        val result = external.deezerTest("invalid-arl-for-volna-test")
        println("DEEZER auth check ok=${result.ok} msg=${result.message}")
        assertFalse("Invalid ARL must not be accepted", result.ok)
        assertTrue(
            "Expected a clear Deezer/ARL message, got: ${result.message}",
            result.message.contains("Deezer", ignoreCase = true) || result.message.contains("ARL", ignoreCase = true),
        )
    }
}

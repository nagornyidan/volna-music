package com.volna.music.data

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import java.util.concurrent.TimeUnit

/**
 * JVM smoke test for the data layer: search/home feeds, playlist extraction,
 * stream-URL resolution and an actual ranged audio request. Runs against the
 * live YouTube Music endpoints without a proxy (the same code path the app
 * uses when the proxy is disabled).
 */
class RepositorySmokeTest {

    @Test
    fun homePlaylistAndStreamWork() = runBlocking {
        val client = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
        NewPipe.init(OkHttpDownloader { client }, Localization("ru", "RU"), ContentCountry("RU"))
        val repo = MusicRepository(client)

        val home = repo.getHome()
        println("HOME sections=" + home.map { section ->
            when (section) {
                is HomeSection.TopTracks -> "${section.title}:${section.tracks.size}"
                is HomeSection.TrackShelf -> "${section.title}:${section.tracks.size}"
                is HomeSection.Cards -> "${section.title}:${section.items.size}"
            }
        })
        assertTrue("Home should contain at least 3 sections", home.size >= 3)

        val firstTrack = home.filterIsInstance<HomeSection.TopTracks>().firstOrNull()?.tracks?.firstOrNull()
            ?: home.filterIsInstance<HomeSection.TrackShelf>().firstOrNull()?.tracks?.firstOrNull()
        assertNotNull("Expected at least one track in home feed", firstTrack)
        println("TRACK id=${firstTrack!!.id} title=${firstTrack.title} artist=${firstTrack.artist} dur=${firstTrack.durationSec} thumb=${firstTrack.thumbnailUrl.take(70)}")
        assertTrue(firstTrack.id.isNotBlank())
        assertTrue(firstTrack.thumbnailUrl.startsWith("http"))

        val resolved = repo.resolveAudio(firstTrack.id, true)
        println("RESOLVED bitrate=${resolved.bitrate} dur=${resolved.durationSec} host=${resolved.url.substringBefore("/videoplayback")}")
        assertTrue(resolved.url.startsWith("http"))

        val streamRequest = Request.Builder()
            .url(resolved.url)
            .header("User-Agent", MusicRepository.TEST_USER_AGENT)
            .header("Range", "bytes=0-32767")
            .build()
        client.newCall(streamRequest).execute().use { response ->
            val bytes = response.body?.bytes() ?: ByteArray(0)
            println("STREAM code=${response.code} bytes=${bytes.size} type=${response.header("Content-Type")}")
            assertTrue("Stream request failed with ${response.code}", response.code == 206 || response.code == 200)
            assertTrue("Expected audio bytes", bytes.isNotEmpty())
        }

        val card = home.filterIsInstance<HomeSection.Cards>()
            .firstOrNull { it.items.any { c -> c.kind == PlaylistKind.ALBUM } }
            ?.items?.firstOrNull { it.kind == PlaylistKind.ALBUM }
        assertNotNull("Expected at least one album card", card)
        val detail = repo.getPlaylist(card!!.url, card.title, card.author, limit = 40)
        println("PLAYLIST title=${detail.title} author=${detail.author} tracks=${detail.tracks.size} kind=${detail.kind}")
        assertTrue(detail.title.isNotBlank())
        assertTrue("Expected tracks in album", detail.tracks.isNotEmpty())
        assertTrue(detail.tracks.first().id.isNotBlank())
        assertEquals(detail.tracks.size, detail.tracks.distinctBy { it.id }.size)

        val searchResults = repo.searchTracks("Linkin Park", 5)
        println("SEARCH tracks=${searchResults.size}")
        assertEquals(5, searchResults.size)

        val artist = repo.getArtist(firstTrack.artist, firstTrack.thumbnailUrl)
        println("ARTIST ${artist.name}: top=${artist.topTracks.size} albums=${artist.albums.size} playlists=${artist.playlists.size}")
        assertTrue(artist.topTracks.isNotEmpty() || artist.albums.isNotEmpty() || artist.playlists.isNotEmpty())
    }
}

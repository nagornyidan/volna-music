package com.volna.music.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

data class LocalImportResult(val added: List<Track>, val failed: Int)

private val KNOWN_AUDIO_EXTENSIONS = setOf(
    "mp3", "m4a", "m4b", "aac", "flac", "ogg", "oga", "opus", "wav", "webm", "mp4", "mka",
)

private fun extensionFor(displayName: String?, mime: String): String {
    val fromName = displayName?.substringAfterLast('.', "")?.lowercase().orEmpty()
    if (fromName in KNOWN_AUDIO_EXTENSIONS) return fromName
    val m = mime.lowercase()
    return when {
        m.contains("mpeg") || m.contains("mp3") -> "mp3"
        m.contains("flac") -> "flac"
        m.contains("ogg") && m.contains("opus") -> "opus"
        m.contains("ogg") -> "ogg"
        m.contains("opus") -> "opus"
        m.contains("wav") -> "wav"
        m.contains("webm") -> "webm"
        m.contains("mp4") || m.contains("m4a") || m.contains("aac") -> "m4a"
        else -> "audio"
    }
}

/**
 * "Uploading" own tracks: picks audio files from the device (via the system file
 * picker) and copies them into the app's private storage, reading title, artist,
 * duration and embedded cover art. No runtime permissions are required because
 * the Storage Access Framework grants read access to the picked documents.
 */
suspend fun importLocalTracks(context: Context, uris: List<Uri>): LocalImportResult =
    withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val musicDir = File(appContext.filesDir, "music").apply { mkdirs() }
        val coverDir = File(appContext.filesDir, "covers").apply { mkdirs() }
        val added = ArrayList<Track>()
        var failed = 0
        for (uri in uris) {
            val track = try {
                importOne(appContext, uri, musicDir, coverDir)
            } catch (t: Throwable) {
                null
            }
            if (track != null) added += track else failed++
        }
        LocalImportResult(added, failed)
    }

private fun importOne(context: Context, uri: Uri, musicDir: File, coverDir: File): Track? {
    val resolver = context.contentResolver
    val displayName = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()
    val mime = runCatching { resolver.getType(uri) }.getOrNull().orEmpty()
    val ext = extensionFor(displayName, mime)
    val uuid = UUID.randomUUID().toString()
    val file = File(musicDir, "$uuid.$ext")
    try {
        val input = resolver.openInputStream(uri) ?: throw IOException("Не удалось открыть файл")
        input.use { source ->
            file.outputStream().use { target -> source.copyTo(target) }
        }
        if (file.length() == 0L) throw IOException("Пустой файл")

        var title: String? = null
        var artist: String? = null
        var album: String? = null
        var durationSec = 0L
        var coverBytes: ByteArray? = null
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
            album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
            durationSec = (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L) / 1000L
            coverBytes = retriever.embeddedPicture
        } catch (t: Throwable) {
            // Some containers cannot be parsed; the file is still added using its name.
        } finally {
            runCatching { retriever.release() }
        }

        var coverFile: File? = null
        if (coverBytes != null && coverBytes.isNotEmpty() && coverBytes.size <= 4_000_000) {
            val candidate = File(coverDir, "$uuid.jpg")
            if (runCatching { candidate.writeBytes(coverBytes) }.isSuccess) coverFile = candidate
        }

        val fallbackTitle = displayName?.substringBeforeLast('.')?.trim().orEmpty()
            .ifBlank { uri.lastPathSegment.orEmpty().substringBeforeLast('.').substringAfterLast('/') }
        return Track(
            id = "local_$uuid",
            title = title?.trim().orEmpty().ifBlank { fallbackTitle }.ifBlank { "Без названия" },
            artist = artist?.trim().orEmpty().ifBlank { "Неизвестный исполнитель" },
            durationSec = durationSec.coerceAtLeast(0L),
            thumbnailUrl = coverFile?.let { Uri.fromFile(it).toString() }.orEmpty(),
            source = TrackSource.LOCAL,
            streamPath = file.absolutePath,
            album = album?.trim().orEmpty(),
        )
    } catch (t: Throwable) {
        runCatching { file.delete() }
        throw t
    }
}

/** Deletes the private copies of a local track (audio file and extracted cover). */
fun deleteLocalTrackFiles(context: Context, track: Track) {
    val root = runCatching { context.applicationContext.filesDir.canonicalFile }.getOrNull() ?: return
    fun deleteIfInside(path: String?) {
        if (path.isNullOrBlank()) return
        val file = runCatching { File(path).canonicalFile }.getOrNull() ?: return
        if (file.path.startsWith(root.path + File.separator)) {
            runCatching { if (file.isFile) file.delete() }
        }
    }
    deleteIfInside(track.streamPath)
    val coverPath = runCatching {
        if (track.thumbnailUrl.startsWith("file:")) Uri.parse(track.thumbnailUrl).path else null
    }.getOrNull()
    deleteIfInside(coverPath)
}

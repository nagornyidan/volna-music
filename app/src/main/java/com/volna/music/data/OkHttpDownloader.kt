package com.volna.music.data

import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response

/**
 * NewPipeExtractor downloader backed by OkHttp. It uses the shared OkHttp client,
 * so all extraction requests (search, playlists, stream URLs) go through the
 * configured proxy as well.
 */
class OkHttpDownloader(private val clientProvider: () -> OkHttpClient) : Downloader() {

    override fun execute(request: Request): Response {
        val builder = okhttp3.Request.Builder().url(request.url())
        val headers: Map<String, List<String>> = request.headers() ?: emptyMap()
        var contentType: String? = null
        var hasAcceptLanguage = false
        for ((name, values) in headers) {
            if (name.equals("Content-Type", ignoreCase = true)) {
                contentType = values.firstOrNull()
                continue
            }
            if (name.equals("Accept-Language", ignoreCase = true)) hasAcceptLanguage = true
            for (value in values) builder.addHeader(name, value)
        }
        request.localization()?.let { loc ->
            if (!hasAcceptLanguage) {
                val lang = loc.languageCode + (loc.countryCode?.let { "-$it" } ?: "")
                builder.header("Accept-Language", lang)
            }
        }
        val data = request.dataToSend()
        val method = request.httpMethod()
        if (data != null) {
            val mediaType = (contentType ?: "application/octet-stream").toMediaTypeOrNull()
            builder.method(method, data.toRequestBody(mediaType))
        } else if (method == "POST" || method == "PUT") {
            builder.method(method, ByteArray(0).toRequestBody(contentType?.toMediaTypeOrNull()))
        } else {
            builder.method(method, null)
        }

        clientProvider().newCall(builder.build()).execute().use { response ->
            val body = response.body?.string() ?: ""
            val responseHeaders = LinkedHashMap<String, List<String>>()
            for (name in response.headers.names()) {
                responseHeaders[name] = response.headers.values(name)
            }
            return Response(
                response.code,
                response.message,
                responseHeaders,
                body,
                response.request.url.toString(),
            )
        }
    }
}

package com.volna.music

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.volna.music.data.AppGraph

class MusicApp : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        AppGraph.init(this)
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .okHttpClient(AppGraph.httpClient)
            .crossfade(true)
            .build()
}

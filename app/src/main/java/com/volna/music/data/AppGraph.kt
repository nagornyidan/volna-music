package com.volna.music.data

import android.app.Application
import android.util.Log
import okhttp3.Credentials
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import java.net.Authenticator
import java.net.PasswordAuthentication
import java.net.ProxySelector
import java.util.concurrent.TimeUnit

/**
 * Tiny manual dependency graph for the whole app.
 */
object AppGraph {
    lateinit var app: Application
        private set
    lateinit var settings: SettingsStore
        private set
    lateinit var httpClient: OkHttpClient
        private set
    lateinit var repository: MusicRepository
        private set
    lateinit var external: ExternalRepository
        private set
    lateinit var resolver: StreamUrlResolver
        private set

    @Synchronized
    fun init(application: Application) {
        if (::app.isInitialized) return
        app = application
        settings = SettingsStore(application)

        val selector = DynamicProxySelector { settings.proxyConfig }
        ProxySelector.setDefault(selector)

        val client = OkHttpClient.Builder()
            .proxySelector(selector)
            .proxyAuthenticator { _, response ->
                val cfg = settings.proxyConfig
                if (!cfg.enabled || cfg.username.isBlank()) return@proxyAuthenticator null
                if (response.request.header("Proxy-Authorization") != null) return@proxyAuthenticator null
                response.request.newBuilder()
                    .header("Proxy-Authorization", Credentials.basic(cfg.username, cfg.password, Charsets.UTF_8))
                    .build()
            }
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
        httpClient = client
        applySocksAuth(settings.proxyConfig)
        // One dynamic Authenticator for SOCKS5 username/password auth. It reads
        // the current proxy settings every time, so changes apply immediately.
        try {
            Authenticator.setDefault(object : Authenticator() {
                override fun getPasswordAuthentication(): PasswordAuthentication? {
                    // The JDK/Android SOCKS implementation asks the default Authenticator
                    // for credentials with requestorType == SERVER, so the type is not checked.
                    val cfg = settings.proxyConfig
                    if (!cfg.enabled || cfg.type != ProxyType.SOCKS5 || cfg.username.isBlank()) return null
                    return PasswordAuthentication(cfg.username, cfg.password.toCharArray())
                }
            })
        } catch (t: Throwable) {
            Log.w("Volna", "SOCKS authenticator setup failed", t)
        }

        NewPipe.init(OkHttpDownloader { client }, Localization("ru", "RU"), ContentCountry("RU"))

        repository = MusicRepository(client)
        external = ExternalRepository(client)
        resolver = StreamUrlResolver(repository, external, settings)
    }

    fun onProxyChanged(cfg: ProxyConfig) {
        applySocksAuth(cfg)
    }

    /**
     * Username/password authentication for SOCKS5 proxies is handled by the JDK
     * socket implementation through system properties and the default Authenticator.
     * HTTP proxy auth (407) is handled by OkHttp's proxyAuthenticator above.
     */
    @Synchronized
    private fun applySocksAuth(cfg: ProxyConfig) {
        try {
            // The JDK SOCKS implementation reads these system properties. The
            // credentials itself are served by the dynamic Authenticator above.
            if (cfg.enabled && cfg.type == ProxyType.SOCKS5 && cfg.username.isNotBlank()) {
                System.setProperty("java.net.socks.username", cfg.username)
                System.setProperty("java.net.socks.password", cfg.password)
            } else {
                System.clearProperty("java.net.socks.username")
                System.clearProperty("java.net.socks.password")
            }
        } catch (t: Throwable) {
            Log.w("Volna", "SOCKS auth setup failed", t)
        }
    }
}

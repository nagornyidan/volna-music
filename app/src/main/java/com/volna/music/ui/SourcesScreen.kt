package com.volna.music.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.volna.music.data.AppGraph
import com.volna.music.data.SubsonicConfig
import com.volna.music.data.TestResult
import com.volna.music.data.normalizeDeezerArl
import com.volna.music.ui.theme.Palette
import kotlinx.coroutines.launch

/**
 * "Источники музыки": connection of the user's own Subsonic server, importing
 * own audio files, Deezer (ARL cookie + internal API), and credentials for VK.
 * SoundCloud works out of the box. YouTube Music is always available.
 */
@Composable
fun SourcesScreen(onBack: () -> Unit, onNavigate: (Screen) -> Unit) {
    val settings = AppGraph.settings
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val subsonic by settings.subsonicFlow.collectAsState()
    val vkToken by settings.vkTokenFlow.collectAsState()
    val deezerArl by settings.deezerArlFlow.collectAsState()
    val localTracks by settings.localTracks.collectAsState()

    // ---- own server form
    var serverUrl by remember { mutableStateOf(subsonic.url) }
    var serverUser by remember { mutableStateOf(subsonic.username) }
    var serverPass by remember { mutableStateOf(subsonic.password) }
    var serverError by remember { mutableStateOf<String?>(null) }
    var serverTesting by remember { mutableStateOf(false) }
    var serverTest by remember { mutableStateOf<TestResult?>(null) }

    // ---- VK form
    var vkInput by remember { mutableStateOf(vkToken) }
    var vkError by remember { mutableStateOf<String?>(null) }

    // ---- Deezer form
    var deezerInput by remember { mutableStateOf(deezerArl) }
    var deezerError by remember { mutableStateOf<String?>(null) }
    var deezerTesting by remember { mutableStateOf(false) }
    var deezerTest by remember { mutableStateOf<TestResult?>(null) }

    val importer = rememberLocalImportLauncher { result ->
        Toast.makeText(context, importResultMessage(result), Toast.LENGTH_SHORT).show()
    }

    fun buildSubsonic(): SubsonicConfig? {
        val cfg = SubsonicConfig(
            url = serverUrl.trim(),
            username = serverUser.trim(),
            password = serverPass,
        )
        if (cfg.url.isBlank() || cfg.username.isBlank()) {
            serverError = "Укажите адрес сервера и логин"
            return null
        }
        if (!cfg.url.startsWith("http://", ignoreCase = true) &&
            !cfg.url.startsWith("https://", ignoreCase = true)
        ) {
            serverError = "Адрес должен начинаться с http:// или https://"
            return null
        }
        serverError = null
        return cfg
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(title = "Источники музыки", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = "YouTube Music работает всегда. Здесь можно подключить собственную фонотеку на своём сервере, загрузить свои треки и добавить другие каталоги. Все внешние источники используют прокси из настроек; локальные адреса (192.168.x.x, 10.x.x.x, localhost) всегда открываются напрямую.",
                color = Palette.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
            )

            // ---------------------------------------------------- own server
            SourceHeader(
                title = "Свой сервер",
                subtitle = "Subsonic-совместимый сервер (Navidrome, Airsonic, Gonic, Subsonic). Треки транслируются с вашего сервера.",
            )
            SourceCard {
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = {
                        serverUrl = it
                        serverError = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Адрес сервера") },
                    placeholder = { Text("http://192.168.1.10:4533") },
                    colors = darkFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = serverUser,
                    onValueChange = {
                        serverUser = it
                        serverError = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Логин") },
                    colors = darkFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = serverPass,
                    onValueChange = {
                        serverPass = it
                        serverError = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Пароль") },
                    colors = darkFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
                serverError?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = Palette.Red, fontSize = 12.sp)
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PillButton(
                        text = "Сохранить",
                        onClick = {
                            val cfg = buildSubsonic()
                            if (cfg != null) {
                                settings.updateSubsonic(cfg)
                                AppGraph.resolver.clear()
                                serverTest = null
                                Toast.makeText(context, "Сервер сохранён", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    PillButton(
                        text = if (serverTesting) "Проверяем…" else "Проверить",
                        onClick = {
                            if (!serverTesting) {
                                val cfg = buildSubsonic()
                                if (cfg != null) {
                                    serverTesting = true
                                    serverTest = null
                                    scope.launch {
                                        serverTest = AppGraph.external.subsonicPing(cfg)
                                        serverTesting = false
                                    }
                                }
                            }
                        },
                        filled = false,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (serverTesting) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            color = Palette.Yellow,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Подключаемся к серверу…", color = Palette.TextSecondary, fontSize = 13.sp)
                    }
                } else {
                    serverTest?.let { TestResultView(it) }
                }
                if (subsonic.isConfigured) {
                    Spacer(Modifier.height(10.dp))
                    PillButton(
                        text = "Открыть библиотеку сервера",
                        onClick = { onNavigate(Screen.ServerLibrary) },
                        icon = Icons.Rounded.Dns,
                        filled = false,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // ---------------------------------------------------- own files
            SourceHeader(
                title = "Мои треки",
                subtitle = "Загрузите аудиофайлы с устройства (MP3, M4A, FLAC, OGG, WAV…). Файлы копируются в приложение, играют без интернета и доступны в поиске по источнику «Мои треки».",
            )
            SourceCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Загружено в приложение", color = Palette.TextSecondary, fontSize = 12.sp)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tracksCountLabel(localTracks.size),
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (importer.importing) {
                        CircularProgressIndicator(
                            color = Palette.Yellow,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                PillButton(
                    text = if (importer.importing) "Загружаем…" else "Загрузить треки",
                    onClick = { importer.launch() },
                    icon = Icons.Rounded.UploadFile,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (localTracks.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    PillButton(
                        text = "Открыть мои треки",
                        onClick = { onNavigate(Screen.LocalFiles) },
                        icon = Icons.Rounded.LibraryMusic,
                        filled = false,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // ---------------------------------------------------- Deezer
            SourceHeader(
                title = "Deezer",
                subtitle = "Полные треки Deezer через ваш аккаунт: вход по cookie ARL и внутреннему API Deezer (неофициально). Бесплатный аккаунт — обычно MP3 128 кбит/с, Premium — 320 кбит/с, Hi‑Fi — FLAC. Нужен регион, где Deezer доступен; из России может понадобиться прокси.",
            )
            SourceCard {
                OutlinedTextField(
                    value = deezerInput,
                    onValueChange = {
                        deezerInput = it
                        deezerError = null
                        deezerTest = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Cookie ARL") },
                    placeholder = { Text("Значение cookie arl с deezer.com") },
                    colors = darkFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
                Text(
                    text = "Где взять ARL: войдите на deezer.com в браузере → откройте cookie сайта (DevTools → Application → Cookies → https://www.deezer.com → arl) и скопируйте значение. ARL хранится только на этом устройстве и даёт доступ к аккаунту — никому его не передавайте.",
                    color = Palette.TextSecondary,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
                deezerError?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = Palette.Red, fontSize = 12.sp)
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PillButton(
                        text = "Сохранить",
                        onClick = {
                            val arl = normalizeDeezerArl(deezerInput)
                            if (arl.isBlank()) {
                                deezerError = "Вставьте ARL из cookie deezer.com"
                            } else {
                                deezerError = null
                                settings.updateDeezerArl(arl)
                                AppGraph.resolver.clear()
                                deezerTest = null
                                Toast.makeText(context, "Deezer сохранён", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    PillButton(
                        text = if (deezerTesting) "Проверяем…" else "Проверить",
                        onClick = {
                            if (!deezerTesting) {
                                val arl = normalizeDeezerArl(deezerInput)
                                if (arl.isBlank()) {
                                    deezerError = "Вставьте ARL из cookie deezer.com"
                                } else {
                                    deezerError = null
                                    deezerTesting = true
                                    deezerTest = null
                                    scope.launch {
                                        deezerTest = AppGraph.external.deezerTest(arl)
                                        deezerTesting = false
                                    }
                                }
                            }
                        },
                        filled = false,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (deezerTesting) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            color = Palette.Yellow,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Проверяем аккаунт Deezer…", color = Palette.TextSecondary, fontSize = 13.sp)
                    }
                } else {
                    deezerTest?.let { TestResultView(it) }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Зашифрованные CDN-ссылки Deezer (Blowfish) расшифровываются в приложении на лету. Неофициальный внутренний API может измениться в любой момент; на бесплатном аккаунте обычно доступны полные треки в MP3 128 кбит/с, 320 кбит/с и FLAC — по подписке аккаунта. Если Deezer не открывается из вашего региона, включите прокси в настройках.",
                    color = Palette.TextSecondary,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
            }

            // ---------------------------------------------------- SoundCloud
            SourceHeader(
                title = "SoundCloud",
                subtitle = "Поиск и воспроизведение публичных треков SoundCloud. Работает без настройки. Треки, доступные только подписчикам SoundCloud Go+, воспроизвести нельзя.",
            )
            SourceCard {
                Text(
                    text = "Источник доступен. Выберите «SoundCloud» в строке источников на вкладке «Поиск».",
                    color = Palette.TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
            }

            // ---------------------------------------------------- VK
            SourceHeader(
                title = "VK",
                subtitle = "Своя музыка и поиск через API VK. Нужен access token с правами audio (например, полученный через vkhost.github.io → «Музыка»). Полные треки отдаются не для всех токенов и приложений.",
            )
            SourceCard {
                OutlinedTextField(
                    value = vkInput,
                    onValueChange = {
                        vkInput = it
                        vkError = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Access token") },
                    colors = darkFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    visualTransformation = PasswordVisualTransformation(),
                )
                vkError?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = Palette.Red, fontSize = 12.sp)
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PillButton(
                        text = "Сохранить",
                        onClick = {
                            val token = vkInput.trim()
                            if (token.isBlank()) {
                                vkError = "Вставьте access token"
                            } else {
                                vkError = null
                                settings.updateVkToken(token)
                                Toast.makeText(context, "Токен VK сохранён", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    PillButton(
                        text = "Моя музыка VK",
                        onClick = {
                            val token = vkInput.trim()
                            if (token.isBlank()) {
                                vkError = "Вставьте и сохраните access token"
                            } else {
                                vkError = null
                                if (token != vkToken) settings.updateVkToken(token)
                                onNavigate(Screen.VkLibrary)
                            }
                        },
                        filled = false,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Text(
                text = "VK, SoundCloud и Deezer воспроизводят треки в зависимости от прав аккаунта или токена и доступности трека. Треки, доступные только подписчикам SoundCloud Go+, воспроизвести нельзя. Deezer работает через неофициальный внутренний API и ваш ARL — это секрет аккаунта.",
                color = Palette.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(top = 18.dp, bottom = 28.dp),
            )
        }
    }
}

@Composable
private fun SourceHeader(title: String, subtitle: String) {
    Column(Modifier.padding(top = 18.dp, bottom = 8.dp)) {
        Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, color = Palette.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
    }
}

@Composable
private fun SourceCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(
                shape = RoundedCornerShape(20.dp),
                fillAlpha = 0.42f,
                borderAlpha = 0.28f,
                glow = 8.dp,
                glowColor = Color.Black,
            )
            .padding(14.dp),
        content = content,
    )
}

@Composable
private fun TestResultView(result: TestResult) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .liquidGlass(
                shape = RoundedCornerShape(14.dp),
                tint = if (result.ok) Color(0xFF0E2A18) else Color(0xFF2C1216),
                fillAlpha = 0.72f,
                borderAlpha = 0.28f,
            )
            .padding(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = if (result.ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = if (result.ok) Palette.Green else Palette.Red,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(result.message, color = Color.White, fontSize = 12.sp, lineHeight = 17.sp)
    }
}

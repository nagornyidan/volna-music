package com.volna.music.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.volna.music.data.AppGraph
import com.volna.music.data.ProxyConfig
import com.volna.music.data.ProxyType
import com.volna.music.data.SettingsStore
import com.volna.music.data.TestResult
import com.volna.music.ui.theme.Palette
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(onBack: () -> Unit, onOpenSources: (() -> Unit)? = null) {
    val settings = AppGraph.settings
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val quality by settings.qualityFlow.collectAsState()
    val initial = remember { settings.proxyConfig }

    var enabled by remember { mutableStateOf(initial.enabled) }
    var type by remember { mutableStateOf(initial.type) }
    var host by remember { mutableStateOf(initial.host) }
    var port by remember {
        mutableStateOf(if (initial.port > 0) initial.port.toString() else "8080")
    }
    var username by remember { mutableStateOf(initial.username) }
    var password by remember { mutableStateOf(initial.password) }
    var showPassword by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<TestResult?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    fun buildConfig(): ProxyConfig? {
        val parsedPort = port.trim().toIntOrNull()
        if (enabled && host.isBlank()) {
            errorText = "Укажите адрес прокси-сервера"
            return null
        }
        if (enabled && (parsedPort == null || parsedPort !in 1..65535)) {
            errorText = "Порт должен быть числом от 1 до 65535"
            return null
        }
        errorText = null
        return ProxyConfig(
            enabled = enabled,
            type = type,
            host = host.trim(),
            port = parsedPort ?: 8080,
            username = username.trim(),
            password = password,
        )
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(title = "Настройки", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            if (onOpenSources != null) {
                SettingsSectionTitle(title = "Музыка и источники")
                SettingsCard(modifier = Modifier.liquidClickable(onClick = onOpenSources)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.CloudQueue,
                            contentDescription = null,
                            tint = Palette.Yellow,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Источники музыки",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Свой сервер, загрузка треков, Deezer, VK, SoundCloud",
                                color = Palette.TextSecondary,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                            )
                        }
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = Palette.TextSecondary,
                        )
                    }
                }
            }

            SettingsSectionTitle(
                title = "Прокси-сервер",
                subtitle = "Через прокси идут поиск, загрузка обложек и аудиопоток. Укажите собственный рабочий HTTP- или SOCKS5-прокси.",
            )

            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Использовать прокси",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Включите, если YouTube Music недоступен напрямую",
                            color = Palette.TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Switch(
                        checked = enabled,
                        onCheckedChange = { enabled = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.Black,
                            checkedTrackColor = Palette.Yellow,
                            uncheckedThumbColor = Palette.TextSecondary,
                            uncheckedTrackColor = Palette.Stroke,
                        ),
                    )
                }

                Spacer(Modifier.height(12.dp))
                Text("Тип прокси", color = Palette.TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ProxyTypeChip(
                        label = "HTTP / HTTPS",
                        selected = type == ProxyType.HTTP,
                        modifier = Modifier.weight(1f),
                        onClick = { type = ProxyType.HTTP },
                    )
                    ProxyTypeChip(
                        label = "SOCKS5",
                        selected = type == ProxyType.SOCKS5,
                        modifier = Modifier.weight(1f),
                        onClick = { type = ProxyType.SOCKS5 },
                    )
                }

                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = host,
                    onValueChange = {
                        host = it
                        errorText = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Адрес (host или IP)") },
                    placeholder = { Text("например, 203.0.113.10") },
                    colors = darkFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = port,
                    onValueChange = {
                        port = it.filter { ch -> ch.isDigit() }.take(5)
                        errorText = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Порт") },
                    placeholder = { Text("8080") },
                    colors = darkFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Логин (необязательно)") },
                    placeholder = { Text("user") },
                    colors = darkFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Пароль (необязательно)") },
                    placeholder = { Text("••••••••") },
                    colors = darkFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showPassword) "Скрыть пароль" else "Показать пароль",
                                tint = Palette.TextSecondary,
                            )
                        }
                    },
                )
            }

            errorText?.let { message ->
                Spacer(Modifier.height(8.dp))
                Text(message, color = Palette.Red, fontSize = 12.sp)
            }

            Spacer(Modifier.height(14.dp))
            PillButton(
                text = "Сохранить",
                onClick = {
                    val cfg = buildConfig()
                    if (cfg != null) {
                        settings.updateProxy(cfg)
                        testResult = null
                        Toast.makeText(
                            context,
                            if (cfg.enabled) "Настройки прокси сохранены" else "Прокси отключён",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            PillButton(
                text = if (testing) "Проверяем…" else "Проверить подключение",
                onClick = {
                    if (!testing) {
                        val cfg = buildConfig()
                        if (cfg != null) {
                            settings.updateProxy(cfg)
                            testResult = null
                            testing = true
                            scope.launch {
                                val result = AppGraph.repository.testConnection()
                                testResult = result
                                testing = false
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                icon = if (testing) null else Icons.Rounded.CheckCircle,
                filled = false,
            )

            if (testing) {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        color = Palette.Yellow,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Проверяем подключение к YouTube Music…", color = Palette.TextSecondary, fontSize = 13.sp)
                }
            } else {
                testResult?.let { result ->
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlass(
                                shape = RoundedCornerShape(14.dp),
                                tint = if (result.ok) Color(0xFF0E2A18) else Color(0xFF2C1216),
                                fillAlpha = 0.72f,
                                borderAlpha = 0.28f,
                            )
                            .padding(14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = if (result.ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = if (result.ok) Palette.Green else Palette.Red,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = if (result.ok) "Подключение работает" else "Не удалось подключиться",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = result.message,
                                color = Palette.TextSecondary,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                            )
                        }
                    }
                }
            }

            SettingsSectionTitle(
                title = "Качество звука",
                subtitle = "Влияет на расход трафика и скорость загрузки треков.",
            )
            SettingsCard {
                QualityOption(
                    title = "Высокое качество",
                    subtitle = "YouTube Music — до 160 кбит/с · Deezer — до FLAC/320 кбит/с по правам аккаунта",
                    selected = quality == SettingsStore.QUALITY_HIGH,
                    onClick = { settings.setQuality(SettingsStore.QUALITY_HIGH) },
                )
                Spacer(Modifier.height(4.dp))
                QualityOption(
                    title = "Экономия трафика",
                    subtitle = "Около 96–128 кбит/с (Deezer — MP3 128 кбит/с) · меньше трафика",
                    selected = quality == SettingsStore.QUALITY_SAVER,
                    onClick = { settings.setQuality(SettingsStore.QUALITY_SAVER) },
                )
            }

            SettingsSectionTitle(title = "О приложении")
            SettingsCard {
                Text("Волна 1.1.3", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Неофициальный музыкальный клиент. Треки и метаданные YouTube Music загружаются с помощью NewPipeExtractor (лицензия GPLv3). Дополнительно поддерживаются своя фонотека на Subsonic-сервере, загруженные файлы, SoundCloud, VK, Deezer (по ARL) и тексты песен из LRCLIB. Приложение не связано с Яндексом, YouTube, VK, SoundCloud и Deezer.",
                    color = Palette.TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Для стабильной работы YouTube Music из России используйте собственный прокси-сервер в разделе выше. Локальные адреса серверов всегда открываются напрямую.",
                    color = Palette.TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
            }

            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun SettingsSectionTitle(title: String, subtitle: String? = null) {
    Column(Modifier.padding(top = 18.dp, bottom = 8.dp)) {
        Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(subtitle, color = Palette.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun SettingsCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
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
private fun ProxyTypeChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .height(42.dp)
            .liquidClickable(pressedScale = 0.95f, onClick = onClick)
            .then(
                if (selected) {
                    Modifier.liquidGold(shape, glow = 6.dp)
                } else {
                    Modifier.liquidGlass(
                        shape = shape,
                        fillAlpha = 0.34f,
                        borderAlpha = 0.28f,
                    )
                }
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) Color.Black else Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun QualityOption(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(
                selectedColor = Palette.Yellow,
                unselectedColor = Palette.TextSecondary,
            ),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp),
        ) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = Palette.TextSecondary, fontSize = 12.sp)
        }
    }
}

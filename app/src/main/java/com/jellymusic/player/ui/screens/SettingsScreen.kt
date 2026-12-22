package com.jellymusic.player.ui.screens

import com.jellymusic.player.ui.theme.Ti

import androidx.compose.foundation.layout.PaddingValues
import com.jellymusic.player.ui.LocalBottomInset
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jellymusic.player.data.AccentColorOption
import com.jellymusic.player.data.AppSettings
import com.jellymusic.player.data.PlaybackQuality
import com.jellymusic.player.data.Session
import com.jellymusic.player.data.HomeShelfMode
import com.jellymusic.player.data.ThemeMode
import com.jellymusic.player.data.AppLanguage
import com.jellymusic.player.BuildConfig
import kotlin.math.roundToInt
import com.jellymusic.player.R
import com.jellymusic.player.ui.theme.AccentColorStore
import com.jellymusic.player.ui.theme.AccentGreen
import com.jellymusic.player.ui.theme.OnAccent

@Composable
fun SettingsScreen(
    server: Session?,
    settings: AppSettings,
    onSetQuality: (PlaybackQuality) -> Unit,
    onSetWifiOnly: (Boolean) -> Unit,
    downloads: List<com.jellymusic.player.download.DownloadRecord> = emptyList(),
    onManageDownloads: () -> Unit = {},
    onOpenOfflineMode: () -> Unit = {},
    onSetLrclibEnabled: (Boolean) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetHomeShelfMode: (HomeShelfMode) -> Unit,
    onSetRecentAlbumsEnabled: (Boolean) -> Unit = {},
    onSetRediscoverEnabled: (Boolean) -> Unit = {},
    onSetRediscoverReason: (com.jellymusic.player.data.RediscoverReason, Boolean) -> Unit = { _, _ -> },
    podcastLibraries: List<com.jellymusic.player.network.model.BaseItemDto> = emptyList(),
    onSetPodcastLibrary: (libraryId: String, enabled: Boolean) -> Unit = { _, _ -> },
    musicLibraries: List<com.jellymusic.player.network.model.BaseItemDto> = emptyList(),
    scanningLibraries: Set<String> = emptySet(),
    onRefreshMusicLibrary: (libraryId: String) -> Unit = {},
    onSetAccentColor: (AccentColorOption) -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetArtworkCacheMb: (Int) -> Unit = {},
    onSetLoggingEnabled: (Boolean) -> Unit = {},
    onSignOut: () -> Unit,
    // Hoisted by the caller rather than left as the LazyColumn's own default
    // state: this composable is fully disposed and recreated when the user
    // opens Gerir transferências and comes back (a different branch of the
    // root's navigation `when`), so a plain default state here would reset
    // the scroll position back to the top every time - same fix already
    // applied to the Biblioteca and Artista screens.
    listState: androidx.compose.foundation.lazy.LazyListState = androidx.compose.foundation.lazy.rememberLazyListState(),
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = LocalBottomInset.current),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        item {
            Text(
                "Definições",
                style = MaterialTheme.typography.headlineMedium,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp),
            )
        }

        // ---------- Servers ----------
        if (server != null) {
            item {
                SettingsSection(stringResource(R.string.settings_section_servers), Ti.Server) {
                    ServerInfoRow(server)
                }
            }
        }

        // ---------- Playback quality / transcoding ----------
        item {
            SettingsSection(stringResource(R.string.settings_section_playback), Ti.CloudDownload) {
                SettingsDropdownRow(
                    title = stringResource(R.string.settings_quality_label),
                    currentLabel = settings.playbackQuality.label,
                    options = PlaybackQuality.entries,
                    isSelected = { it == settings.playbackQuality },
                    onSelect = onSetQuality,
                    optionLabel = { it.label },
                    info = "Muito alto: até 320 kbps · Alto: até 160 kbps · Normal: até 96 kbps · " +
                            "Baixo: até 24 kbps. " +
                            "Isto define apenas o limite de bitrate pedido ao servidor. " +
                            "Quando a faixa original não pode ser enviada tal como está " +
                            "(codec incompatível ou acima do limite escolhido), o " +
                            "Jellyfin faz sempre o transcode no servidor — nunca no " +
                            "telemóvel ou tablet.",
                )
            }
        }

        // ---------- Cache ----------
        item {
            SettingsSection("Cache", Ti.Database) {
                CacheSizeRow(
                    title = "Capas (álbuns e artistas)",
                    options = AppSettings.ARTWORK_CACHE_OPTIONS_MB,
                    valueMb = settings.artworkCacheMb,
                    onChange = onSetArtworkCacheMb,
                    info = "A música em streaming não é guardada no telemóvel: a app só " +
                            "mantém na memória cerca de 2 minutos à frente e 30 segundos " +
                            "atrás da faixa atual. Para ouvir sem rede, usa as " +
                            "transferências. As alterações das capas aplicam-se da " +
                            "próxima vez que abrires a app.",
                )
            }
        }

        // ---------- Downloads ----------
        item {
            SettingsSection(stringResource(R.string.settings_section_downloads), Ti.CloudDownload) {
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_wifi_only),
                    checked = settings.downloadOnWifiOnly,
                    onCheckedChange = onSetWifiOnly,
                    info = "As transferências continuam em segundo plano através do " +
                            "sistema Android mesmo que a aplicação seja fechada; ao " +
                            "terminar, a app é acordada apenas para confirmar o " +
                            "ficheiro e marcar a faixa como disponível offline.",
                )
                RowDivider()
                SettingsLinkRow(
                    title = stringResource(R.string.settings_manage_downloads),
                    subtitle = if (downloads.isEmpty()) stringResource(R.string.settings_no_downloads_yet) else stringResource(R.string.settings_downloads_count, downloads.size),
                    enabled = downloads.isNotEmpty(),
                    onClick = onManageDownloads,
                )
                RowDivider()
                val completedCount = downloads.count { it.status == com.jellymusic.player.download.DownloadStatus.COMPLETED }
                SettingsLinkRow(
                    title = "Modo offline",
                    subtitle = "Navegar e ouvir só o que já tens transferido",
                    enabled = completedCount > 0,
                    onClick = onOpenOfflineMode,
                )
            }
        }

        // ---------- Lyrics ----------
        item {
            SettingsSection(stringResource(R.string.settings_section_lyrics), Ti.Lyrics) {
                SettingsSwitchRow(
                    title = "Obter letras sincronizadas do LRCLIB",
                    checked = settings.lrclibEnabled,
                    onCheckedChange = onSetLrclibEnabled,
                    info = "Quando ativado, o título, artista e duração da faixa são " +
                            "enviados ao serviço externo lrclib.net (fora do teu " +
                            "servidor Jellyfin) para obter letras sincronizadas. " +
                            "Desligado por defeito.",
                )
            }
        }

        // ---------- Appearance ----------
        item {
            SettingsSection(stringResource(R.string.settings_section_appearance), Ti.Palette) {
                SettingsDropdownRow(
                    title = stringResource(R.string.settings_theme),
                    currentLabel = settings.themeMode.label,
                    options = ThemeMode.entries,
                    isSelected = { it == settings.themeMode },
                    onSelect = onSetThemeMode,
                    optionLabel = { it.label },
                )
                RowDivider()
                Text(
                    stringResource(R.string.settings_accent_color),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 14.dp, bottom = 12.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    AccentColorOption.entries.forEach { option ->
                        AccentSwatch(
                            option = option,
                            selected = settings.accentColor == option,
                            onClick = { onSetAccentColor(option) },
                        )
                    }
                }
            }
        }

        // ---------- Language ----------
        item {
            SettingsSection(stringResource(R.string.settings_section_language), Ti.World) {
                SettingsDropdownRow(
                    title = stringResource(R.string.settings_section_language),
                    currentLabel = stringResource(
                        when (settings.language) {
                            AppLanguage.SYSTEM -> R.string.settings_language_system
                            AppLanguage.PORTUGUESE -> R.string.settings_language_pt
                            AppLanguage.ENGLISH -> R.string.settings_language_en
                        },
                    ),
                    options = AppLanguage.entries,
                    isSelected = { it == settings.language },
                    onSelect = onSetLanguage,
                    optionLabel = { language ->
                        stringResource(
                            when (language) {
                                AppLanguage.SYSTEM -> R.string.settings_language_system
                                AppLanguage.PORTUGUESE -> R.string.settings_language_pt
                                AppLanguage.ENGLISH -> R.string.settings_language_en
                            },
                        )
                    },
                )
            }
        }

        // ---------- Home screen ----------
        item {
            SettingsSection("Início", Ti.Home) {
                SettingsDropdownRow(
                    title = "Terceira prateleira",
                    currentLabel = settings.homeShelfMode.label,
                    options = HomeShelfMode.entries,
                    isSelected = { it == settings.homeShelfMode },
                    onSelect = onSetHomeShelfMode,
                    optionLabel = { it.label },
                )
                SettingsSwitchRow(
                    title = "Mostrar Álbuns recentes",
                    checked = settings.recentAlbumsEnabled,
                    onCheckedChange = onSetRecentAlbumsEnabled,
                )
                SettingsSwitchRow(
                    title = "Mostrar Redescobrir",
                    checked = settings.rediscoverEnabled,
                    onCheckedChange = onSetRediscoverEnabled,
                )
                if (settings.rediscoverEnabled) {
                    InfoNote("O que pode aparecer na linha Redescobrir, no topo do Início:")
                    com.jellymusic.player.data.RediscoverReason.entries.forEach { reason ->
                        SettingsSwitchRow(
                            title = reason.label,
                            checked = reason in settings.rediscoverReasons,
                            onCheckedChange = { onSetRediscoverReason(reason, it) },
                        )
                    }
                }
            }
        }

        // ---------- Libraries ----------
        item {
            SettingsSection("Bibliotecas", Ti.Library) {
                InfoNote("A música está sempre ativa.")
                musicLibraries.forEach { library ->
                    val scanning = library.id in scanningLibraries
                    SettingsLinkRow(
                        title = "Atualizar «${library.name ?: ""}»",
                        subtitle = if (scanning) "A pedir ao servidor…" else "Pede ao Jellyfin para procurar músicas novas ou alteradas",
                        enabled = !scanning,
                        onClick = { onRefreshMusicLibrary(library.id) },
                        info = "Precisa de uma conta de administrador. A pesquisa corre no servidor e pode demorar alguns minutos; as novidades aparecem na app quando terminar.",
                    )
                    RowDivider()
                }
                if (podcastLibraries.isEmpty()) {
                    InfoNote("O servidor não tem bibliotecas de séries para mostrar como podcasts.")
                } else {
                    InfoNote("Bibliotecas de séries do servidor mostradas como Podcasts, na Biblioteca e na Pesquisa:")
                    podcastLibraries.forEach { library ->
                        SettingsSwitchRow(
                            title = library.name ?: "",
                            checked = library.id in settings.podcastLibraryIds,
                            onCheckedChange = { onSetPodcastLibrary(library.id, it) },
                        )
                    }
                }
            }
        }

        // ---------- Registo ----------
        item {
            val context = androidx.compose.ui.platform.LocalContext.current
            var logVersion by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
            val logSize = androidx.compose.runtime.remember(logVersion, settings.loggingEnabled) {
                com.jellymusic.player.util.AppLog.sizeBytes()
            }
            SettingsSection("Registo", Ti.FileText) {
                SettingsSwitchRow(
                    title = "Guardar registo de diagnóstico",
                    checked = settings.loggingEnabled,
                    onCheckedChange = onSetLoggingEnabled,
                    info = "Guarda no telemóvel o que a app vai fazendo (ligações do Android Auto, " +
                            "erros de reprodução, falhas), para ajudar a perceber problemas. Ocupa no " +
                            "máximo 2 MB, não guarda palavras-passe nem chaves e só sai do telemóvel " +
                            "se o partilhares.",
                )
                RowDivider()
                SettingsLinkRow(
                    title = "Partilhar registo",
                    subtitle = if (logSize == 0L) "Ainda não há nada guardado" else formatLogSize(logSize),
                    enabled = logSize > 0L,
                    onClick = {
                        val file = com.jellymusic.player.util.AppLog.exportFile()
                        if (file != null) {
                            val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".logs", file)
                            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                                putExtra(android.content.Intent.EXTRA_SUBJECT, "Registo JellyMusic")
                                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(android.content.Intent.createChooser(send, "Partilhar registo"))
                        }
                    },
                )
                RowDivider()
                SettingsLinkRow(
                    title = "Guardar no telemóvel",
                    subtitle = "Copia para a pasta Transferências/JellyMusic",
                    enabled = logSize > 0L,
                    onClick = {
                        val saved = com.jellymusic.player.util.AppLog.saveToDownloads(context)
                        android.widget.Toast.makeText(
                            context,
                            if (saved != null) "Guardado em Transferências/JellyMusic/$saved" else "Não foi possível guardar o registo",
                            android.widget.Toast.LENGTH_LONG,
                        ).show()
                    },
                )
                RowDivider()
                SettingsLinkRow(
                    title = "Limpar registo",
                    subtitle = "Apaga o que está guardado",
                    enabled = logSize > 0L,
                    onClick = {
                        com.jellymusic.player.util.AppLog.clear()
                        logVersion++
                    },
                )
            }
        }

        item {
            val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(if (dark) Color(0xFF3A1B1B) else Color(0xFFFDECEC))
                        .clickable(onClick = onSignOut),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.settings_sign_out_all),
                        color = if (dark) Color(0xFFFF8A80) else Color(0xFFB42318),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center,
                    )
                }
                Text(
                    stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                )
            }
        }
    }
}

/** A titled group: small tinted icon + title, then a white rounded card. */
@Composable
private fun SettingsSection(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(28.dp).clip(RoundedCornerShape(9.dp)).background(AccentGreen.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = AccentGreen, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        val shape = RoundedCornerShape(20.dp)
        Column(
            Modifier
                .fillMaxWidth()
                .shadow(2.dp, shape)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 16.dp, vertical = 4.dp),
            content = content,
        )
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
}

/** A tappable row with title, subtitle and a chevron (greyed out when disabled). */
@Composable
private fun SettingsLinkRow(title: String, subtitle: String, enabled: Boolean, onClick: () -> Unit, info: String? = null) {
    var showInfo by remember { mutableStateOf(false) }
    Column {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(enabled = enabled, onClick = onClick),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            TitleWithInfo(title, info != null, showInfo, { showInfo = !showInfo })
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (enabled) {
            Icon(Ti.ArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    InfoReveal(showInfo, info)
    }
}

@Composable
private fun AccentSwatch(option: AccentColorOption, selected: Boolean, onClick: () -> Unit) {
    val color = Color(option.argb(AccentColorStore.dark))
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(color)
            .clickable(onClick = onClick)
            .then(
                if (selected) {
                    Modifier.border(3.dp, MaterialTheme.colorScheme.surface, androidx.compose.foundation.shape.CircleShape)
                        .border(1.5.dp, color, androidx.compose.foundation.shape.CircleShape)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(Ti.Check, contentDescription = option.label, tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
}

/** A slider that snaps to the given sizes (MB); 0 means off. The new value is
 * only saved when the finger lifts, so dragging doesn't write settings on
 * every step. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CacheSizeRow(title: String, options: List<Int>, valueMb: Int, onChange: (Int) -> Unit, info: String? = null) {
    var showInfo by remember { mutableStateOf(false) }
    var index by remember(valueMb) {
        mutableStateOf(options.indices.minByOrNull { kotlin.math.abs(options[it] - valueMb) } ?: 0)
    }
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 2.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TitleWithInfo(title, info != null, showInfo, { showInfo = !showInfo })
            Text(
                formatCacheSize(options[index]),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = AccentGreen,
            )
        }
        Slider(
            value = index.toFloat(),
            onValueChange = { index = it.roundToInt().coerceIn(0, options.lastIndex) },
            onValueChangeFinished = { onChange(options[index]) },
            valueRange = 0f..options.lastIndex.toFloat(),
            steps = (options.size - 2).coerceAtLeast(0),
            thumb = {
                Box(
                    Modifier
                        .size(20.dp)
                        .shadow(3.dp, androidx.compose.foundation.shape.CircleShape)
                        .background(AccentGreen, androidx.compose.foundation.shape.CircleShape),
                )
            },
            track = { state ->
                val range = state.valueRange.endInclusive - state.valueRange.start
                val frac = if (range > 0f) ((state.value - state.valueRange.start) / range).coerceIn(0f, 1f) else 0f
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(trackColor),
                ) {
                    Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(AccentGreen))
                }
            },
            colors = SliderDefaults.colors(thumbColor = AccentGreen, activeTrackColor = AccentGreen),
        )
        InfoReveal(showInfo, info)
    }
}

private fun formatLogSize(bytes: Long): String =
    if (bytes < 1024 * 1024) "${(bytes / 1024).coerceAtLeast(1)} KB" else String.format(java.util.Locale.US, "%.1f MB", bytes / 1048576.0)

private fun formatCacheSize(mb: Int): String = when {
    mb <= 0 -> "Desligada"
    mb < 1024 -> "$mb MB"
    mb % 1024 == 0 -> "${mb / 1024} GB"
    else -> String.format(java.util.Locale.getDefault(), "%.1f GB", mb / 1024.0)
}

/** The small (i) next to a setting's title; tapping it shows or hides that setting's explanation. */
@Composable
private fun InfoButton(shown: Boolean, onToggle: () -> Unit) {
    IconButton(onClick = onToggle, modifier = Modifier.size(36.dp)) {
        Icon(
            Ti.InfoCircle,
            contentDescription = if (shown) "Esconder informação" else "Mostrar informação",
            tint = AccentGreen.copy(alpha = if (shown) 1f else 0.75f),
            modifier = Modifier.size(20.dp),
        )
    }
}

/** A setting's title, followed by its (i) button when it has an explanation. */
@Composable
private fun TitleWithInfo(title: String, hasInfo: Boolean, shown: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f, fill = false))
        if (hasInfo) InfoButton(shown, onToggle)
    }
}

/** The explanation opened by the (i), under the setting's row. */
@Composable
private fun InfoReveal(shown: Boolean, text: String?) {
    androidx.compose.animation.AnimatedVisibility(visible = shown && text != null) {
        InfoNote(text.orEmpty())
    }
}

@Composable
private fun InfoNote(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp, bottom = 14.dp),
    )
}

/** The server the app is signed into (name or address, and the user). */
@Composable
private fun ServerInfoRow(server: Session) {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            server.serverName.ifBlank { server.serverUrl },
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            "${server.username} · ${server.serverUrl}",
            style = MaterialTheme.typography.bodyMedium,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}

/** A compact settings row: shows the title and the current value on one
 * line, and tapping it opens a small popup right there with the other
 * options - instead of always showing every option expanded underneath,
 * which was making Definições unnecessarily long for choices that only
 * ever have one answer at a time (quality, theme, language). */
@Composable
private fun <T> SettingsDropdownRow(
    title: String,
    currentLabel: String,
    options: List<T>,
    isSelected: (T) -> Boolean,
    onSelect: (T) -> Unit,
    optionLabel: @Composable (T) -> String,
    info: String? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    Column {
    Box(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable { expanded = true },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TitleWithInfo(title, info != null, showInfo, { showInfo = !showInfo }, Modifier.weight(1f, fill = false))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(currentLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = AccentGreen)
                Icon(
                    Ti.CaretDown,
                    contentDescription = null,
                    tint = AccentGreen,
                )
            }
        }
        Box(Modifier.align(Alignment.CenterEnd)) {
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(optionLabel(option)) },
                        // Every row reserves the tick's space (invisible when not
                        // selected), so the menu keeps the same size and the labels
                        // the same position whichever option is selected.
                        leadingIcon = {
                            Icon(
                                Ti.Check,
                                contentDescription = null,
                                tint = if (isSelected(option)) AccentGreen else androidx.compose.ui.graphics.Color.Transparent,
                            )
                        },
                        onClick = {
                            onSelect(option)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
    InfoReveal(showInfo, info)
    }
}

@Composable
private fun SettingsSwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, info: String? = null) {
    var showInfo by remember { mutableStateOf(false) }
    Column {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TitleWithInfo(title, info != null, showInfo, { showInfo = !showInfo }, Modifier.weight(1f).padding(end = 12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = AccentGreen,
                checkedThumbColor = Color.White,
                checkedBorderColor = Color.Transparent,
                uncheckedTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f),
                uncheckedThumbColor = Color.White,
                uncheckedBorderColor = Color.Transparent,
            ),
        )
    }
    InfoReveal(showInfo, info)
    }
}

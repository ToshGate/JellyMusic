package com.jellyfinmusic.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Https
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jellyfinmusic.player.data.AccentColorOption
import com.jellyfinmusic.player.data.AppSettings
import com.jellyfinmusic.player.data.PlaybackQuality
import com.jellyfinmusic.player.data.Session
import com.jellyfinmusic.player.data.HomeShelfMode
import com.jellyfinmusic.player.data.ThemeMode
import com.jellyfinmusic.player.data.AppLanguage
import com.jellyfinmusic.player.BuildConfig
import com.jellyfinmusic.player.R
import com.jellyfinmusic.player.ui.theme.AccentGreen

@Composable
fun SettingsScreen(
    servers: List<Session>,
    activeServerId: String?,
    settings: AppSettings,
    onSwitchServer: (String) -> Unit,
    onRemoveServer: (String) -> Unit,
    onAddServer: (server: String, user: String, pass: String) -> Unit,
    addServerError: String?,
    isAddingServer: Boolean,
    onSetQuality: (PlaybackQuality) -> Unit,
    onSetWifiOnly: (Boolean) -> Unit,
    downloads: List<com.jellyfinmusic.player.download.DownloadRecord> = emptyList(),
    onManageDownloads: () -> Unit = {},
    onOpenOfflineMode: () -> Unit = {},
    onSetLrclibEnabled: (Boolean) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetHomeShelfMode: (HomeShelfMode) -> Unit,
    onSetAccentColor: (AccentColorOption) -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onSignOutAll: () -> Unit,
    // Hoisted by the caller rather than left as the LazyColumn's own default
    // state: this composable is fully disposed and recreated when the user
    // opens Gerir transferências and comes back (a different branch of the
    // root's navigation `when`), so a plain default state here would reset
    // the scroll position back to the top every time - same fix already
    // applied to the Biblioteca and Artista screens.
    listState: androidx.compose.foundation.lazy.LazyListState = androidx.compose.foundation.lazy.rememberLazyListState(),
) {
    var showAddServer by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize().padding(bottom = 100.dp), state = listState) {
        item {
            Text(
                "Definições",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(20.dp),
            )
        }

        // ---------- Servers ----------
        item { SectionHeader(stringResource(R.string.settings_section_servers), Icons.Default.Dns) }
        items(servers, key = { it.profileId }) { server ->
            ServerRow(
                server = server,
                isActive = server.profileId == activeServerId,
                onSelect = { onSwitchServer(server.profileId) },
                onRemove = { onRemoveServer(server.profileId) },
            )
        }
        item {
            TextButton(
                onClick = { showAddServer = !showAddServer },
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Text(if (showAddServer) "Cancelar" else "+ Ligar a outro servidor")
            }
        }
        if (showAddServer) {
            item {
                AddServerForm(
                    isLoading = isAddingServer,
                    error = addServerError,
                    onSubmit = onAddServer,
                )
            }
        }

        item { HorizontalDivider(Modifier.padding(vertical = 12.dp)) }

        // ---------- Playback quality / transcoding ----------
        item { SectionHeader(stringResource(R.string.settings_section_playback), Icons.Default.CloudDownload) }
        item {
            Column(Modifier.padding(horizontal = 20.dp)) {
                SettingsDropdownRow(
                    title = stringResource(R.string.settings_quality_label),
                    currentLabel = settings.playbackQuality.label,
                    options = PlaybackQuality.entries,
                    isSelected = { it == settings.playbackQuality },
                    onSelect = onSetQuality,
                    optionLabel = { it.label },
                )
                Spacer(Modifier.height(4.dp))
                InfoNote(
                    "Isto define apenas o limite de bitrate pedido ao servidor. " +
                        "Quando a faixa original não pode ser enviada tal como está " +
                        "(codec incompatível ou acima do limite escolhido), o " +
                        "Jellyfin faz sempre o transcode no servidor — nunca no " +
                        "telemóvel ou tablet.",
                )
            }
        }

        item { HorizontalDivider(Modifier.padding(vertical = 12.dp)) }

        // ---------- Downloads ----------
        item { SectionHeader(stringResource(R.string.settings_section_downloads), Icons.Default.CloudDownload) }
        item {
            Column(Modifier.padding(horizontal = 20.dp)) {
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_wifi_only),
                    checked = settings.downloadOnWifiOnly,
                    onCheckedChange = onSetWifiOnly,
                )
                InfoNote(
                    "As transferências continuam em segundo plano através do " +
                        "sistema Android mesmo que a aplicação seja fechada; ao " +
                        "terminar, a app é acordada apenas para confirmar o " +
                        "ficheiro e marcar a faixa como disponível offline.",
                )
            }
        }
        item {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = downloads.isNotEmpty(), onClick = onManageDownloads)
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(stringResource(R.string.settings_manage_downloads), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            if (downloads.isEmpty()) stringResource(R.string.settings_no_downloads_yet) else stringResource(R.string.settings_downloads_count, downloads.size),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (downloads.isNotEmpty()) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                val completedCount = downloads.count { it.status == com.jellyfinmusic.player.download.DownloadStatus.COMPLETED }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = completedCount > 0, onClick = onOpenOfflineMode)
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("Modo offline", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Navegar e ouvir só o que já tens transferido",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (completedCount > 0) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        item { HorizontalDivider(Modifier.padding(vertical = 12.dp)) }

        // ---------- Lyrics ----------
        item { SectionHeader(stringResource(R.string.settings_section_lyrics), Icons.Default.Lyrics) }
        item {
            Column(Modifier.padding(horizontal = 20.dp)) {
                SettingsSwitchRow(
                    title = "Obter letras sincronizadas do LRCLIB",
                    checked = settings.lrclibEnabled,
                    onCheckedChange = onSetLrclibEnabled,
                )
                InfoNote(
                    "Quando ativado, o título, artista e duração da faixa são " +
                        "enviados ao serviço externo lrclib.net (fora do teu " +
                        "servidor Jellyfin) para obter letras sincronizadas. " +
                        "Desligado por defeito.",
                )
            }
        }

        item { HorizontalDivider(Modifier.padding(vertical = 12.dp)) }

        // ---------- Appearance ----------
        item { SectionHeader(stringResource(R.string.settings_section_appearance), Icons.Default.Palette) }
        item {
            Column(Modifier.padding(horizontal = 20.dp)) {
                SettingsDropdownRow(
                    title = stringResource(R.string.settings_theme),
                    currentLabel = settings.themeMode.label,
                    options = ThemeMode.entries,
                    isSelected = { it == settings.themeMode },
                    onSelect = onSetThemeMode,
                    optionLabel = { it.label },
                )
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.settings_accent_color), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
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

        item { HorizontalDivider(Modifier.padding(vertical = 12.dp)) }

        // ---------- Language ----------
        item { SectionHeader(stringResource(R.string.settings_section_language), Icons.Default.Language) }
        item {
            Column(Modifier.padding(horizontal = 20.dp)) {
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

        item { HorizontalDivider(Modifier.padding(vertical = 12.dp)) }

        // ---------- Home screen ----------
        item { SectionHeader("Início", Icons.Default.Home) }
        item {
            Column(Modifier.padding(horizontal = 20.dp)) {
                SettingsDropdownRow(
                    title = "Terceira prateleira",
                    currentLabel = settings.homeShelfMode.label,
                    options = HomeShelfMode.entries,
                    isSelected = { it == settings.homeShelfMode },
                    onSelect = onSetHomeShelfMode,
                    optionLabel = { it.label },
                )
            }
        }

        item { HorizontalDivider(Modifier.padding(vertical = 12.dp)) }

        item {
            TextButton(
                onClick = onSignOutAll,
                contentPadding = PaddingValues(vertical = 4.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            ) {
                Text(stringResource(R.string.settings_sign_out_all), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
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

@Composable
private fun AccentSwatch(option: AccentColorOption, selected: Boolean, onClick: () -> Unit) {
    val color = Color(option.argb)
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(color)
            .clickable(onClick = onClick)
            .then(
                if (selected) {
                    Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, androidx.compose.foundation.shape.CircleShape)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(Icons.Default.CheckCircle, contentDescription = option.label, tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun SectionHeader(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(
        Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = AccentGreen, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun InfoNote(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
    )
}

@Composable
private fun ServerRow(server: Session, isActive: Boolean, onSelect: () -> Unit, onRemove: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (isActive) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (isActive) AccentGreen else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                server.serverName.ifBlank { server.serverUrl },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
            )
            Text(
                "${server.username} · ${server.serverUrl}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onRemove) {
            Icon(Icons.Default.Delete, contentDescription = "Remover servidor")
        }
    }
}

@Composable
private fun AddServerForm(
    isLoading: Boolean,
    error: String?,
    onSubmit: (String, String, String) -> Unit,
) {
    var server by remember { mutableStateOf("https://") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        OutlinedTextField(
            value = server,
            onValueChange = { server = it },
            label = { Text("Endereço do servidor") },
            leadingIcon = { Icon(Icons.Default.Https, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = username,
            onValueChange = { username = it },
            label = { Text("Utilizador") },
            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Palavra-passe") },
            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (error != null) {
            Spacer(Modifier.height(6.dp))
            Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { onSubmit(server, username, password) },
            enabled = !isLoading && server.isNotBlank() && username.isNotBlank() && password.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = AccentGreen, contentColor = Color.Black),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (isLoading) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp), color = Color.Black)
            } else {
                Text("Ligar", fontWeight = FontWeight.Bold)
            }
        }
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
) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable { expanded = true }
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(currentLabel, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Icon(
                    Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Box(Modifier.align(Alignment.CenterEnd)) {
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(optionLabel(option)) },
                        leadingIcon = if (isSelected(option)) {
                            { Icon(Icons.Default.Check, contentDescription = null, tint = AccentGreen) }
                        } else {
                            null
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
}

@Composable
private fun SettingsSwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(end = 12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = AccentGreen, checkedThumbColor = Color.White),
        )
    }
}

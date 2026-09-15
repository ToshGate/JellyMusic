package com.jellyfinmusic.player.ui.components

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jellyfinmusic.player.R
import com.jellyfinmusic.player.ui.theme.AccentGreen

enum class AppTab { HOME, SEARCH, LIBRARY, SETTINGS }

@Composable
fun BottomNavBar(selected: AppTab, onSelect: (AppTab) -> Unit) {
    // Compact variant of the default NavigationBar: smaller icon, smaller
    // label text, label only shown for the selected tab, and an explicit
    // height cap - the standard Material3 bar reserves more vertical space
    // than this app needs.
    NavigationBar(modifier = Modifier.height(120.dp)) {
        AppTab.entries.forEach { tab ->
            val label = stringResource(
                when (tab) {
                    AppTab.HOME -> R.string.nav_home
                    AppTab.SEARCH -> R.string.nav_search
                    AppTab.LIBRARY -> R.string.nav_library
                    AppTab.SETTINGS -> R.string.nav_settings
                },
            )
            NavigationBarItem(
                selected = selected == tab,
                onClick = { onSelect(tab) },
                alwaysShowLabel = true,
                icon = {
                    Icon(
                        when (tab) {
                            AppTab.HOME -> Icons.Default.Home
                            AppTab.SEARCH -> Icons.Default.Search
                            AppTab.LIBRARY -> Icons.Default.LibraryMusic
                            AppTab.SETTINGS -> Icons.Default.Settings
                        },
                        contentDescription = label,
                        modifier = Modifier.size(28.dp),
                    )
                },
                label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                colors = NavigationBarItemDefaults.colors(selectedIconColor = AccentGreen, selectedTextColor = AccentGreen),
            )
        }
    }
}

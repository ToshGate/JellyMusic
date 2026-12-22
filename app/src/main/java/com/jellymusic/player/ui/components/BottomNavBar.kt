package com.jellymusic.player.ui.components

import com.jellymusic.player.ui.theme.Ti

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jellymusic.player.R
import com.jellymusic.player.ui.theme.AccentGreen

enum class AppTab { HOME, LIBRARY, SEARCH, SETTINGS }

@Composable
fun BottomNavBar(selected: AppTab, onSelect: (AppTab) -> Unit) {
    // Compact variant of the default NavigationBar: smaller icon, smaller
    // label text, label only shown for the selected tab, and an explicit
    // height cap - the standard Material3 bar reserves more vertical space
    // than this app needs.
    // Docked: flat surface with a hairline on top (no tonal tint), the
    // selected item gets a pill in a light tint of the accent colour.
    val hairline = MaterialTheme.colorScheme.outline
    NavigationBar(
        modifier = Modifier
            .height(120.dp)
            .drawBehind { drawLine(hairline, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx()) },
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
    ) {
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
                            AppTab.HOME -> Ti.Home
                            AppTab.SEARCH -> Ti.Search
                            AppTab.LIBRARY -> Ti.Library
                            AppTab.SETTINGS -> Ti.Settings
                        },
                        contentDescription = label,
                        modifier = Modifier.size(24.dp),
                    )
                },
                label = {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        fontSize = 11.sp,
                        fontWeight = if (selected == tab) FontWeight.Bold else FontWeight.SemiBold,
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = AccentGreen,
                    selectedTextColor = AccentGreen,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    indicatorColor = lerp(MaterialTheme.colorScheme.surface, AccentGreen, 0.14f),
                ),
            )
        }
    }
}

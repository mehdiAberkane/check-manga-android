package com.mangareminder.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.mangareminder.R

/** Onglets de la barre du bas. Un quatrième pourra s'ajouter ici. */
enum class MainTab(val label: Int, val icon: ImageVector) {
    HOME(R.string.tab_home, Icons.Default.Home),
    UPCOMING(R.string.tab_upcoming, Icons.Default.DateRange),
    OPTIONS(R.string.tab_options, Icons.Default.Settings),
}

/**
 * Écran d'un onglet au-dessus de la barre de navigation. La barre gère l'espace de la barre système du bas :
 * l'écran de l'onglet ne doit pas le réserver une seconde fois.
 */
@Composable
fun MainTabs(tab: MainTab, onTab: (MainTab) -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth().consumeWindowInsets(WindowInsets.navigationBars)) { content() }
        NavigationBar {
            MainTab.entries.forEach { entry ->
                NavigationBarItem(
                    selected = entry == tab,
                    onClick = { onTab(entry) },
                    icon = { Icon(entry.icon, contentDescription = null) },
                    label = { Text(stringResource(entry.label)) },
                )
            }
        }
    }
}

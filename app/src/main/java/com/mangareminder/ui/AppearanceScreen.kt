@file:OptIn(ExperimentalMaterial3Api::class)

package com.mangareminder.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mangareminder.R
import com.mangareminder.ui.theme.Accent
import com.mangareminder.ui.theme.AppTheme
import com.mangareminder.ui.theme.AppearanceSettings
import com.mangareminder.ui.theme.GridSize
import com.mangareminder.ui.theme.MAX_BACKGROUND_DIM
import com.mangareminder.ui.theme.ThemeMode
import com.mangareminder.ui.theme.accentPreview
import com.mangareminder.ui.theme.dynamicColorAvailable
import com.mangareminder.ui.theme.isDark
import com.mangareminder.ui.theme.themeScheme
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Page « Apparence » : thème, mode clair ou sombre, couleurs, taille de la grille, fond d'écran. */
@Composable
fun AppearanceScreen(
    settings: AppearanceSettings,
    onBack: () -> Unit,
    onAppTheme: (AppTheme) -> Unit,
    onThemeMode: (ThemeMode) -> Unit,
    onPureBlack: (Boolean) -> Unit,
    onDynamicColor: (Boolean) -> Unit,
    onAccent: (Accent) -> Unit,
    onGridSize: (GridSize) -> Unit,
    onPickBackground: suspend (Uri) -> Boolean,
    onRemoveBackground: () -> Unit,
    onBackgroundDim: (Float) -> Unit,
    onError: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val failed = stringResource(R.string.appearance_background_failed)
    // Sélecteur de photos d'Android : aucune permission, seule l'image choisie est accessible.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { if (!onPickBackground(uri)) onError(failed) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.appearance_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Noir pur, couleurs du téléphone et couleur principale ne règlent que le thème d'origine.
            val classic = settings.appTheme == AppTheme.CLASSIC
            val dark = settings.isDark(isSystemInDarkTheme())
            SectionTitle(R.string.appearance_theme)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.selectableGroup(),
            ) {
                AppTheme.entries.forEach { theme ->
                    ThemePreview(theme, settings.accent, dark, selected = settings.appTheme == theme) {
                        onAppTheme(theme)
                    }
                }
            }

            SectionTitle(R.string.appearance_mode)
            val bothModes = settings.appTheme.hasBothModes
            if (!bothModes) {
                Text(
                    stringResource(if (dark) R.string.appearance_only_dark else R.string.appearance_only_light),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            listOf(
                ThemeMode.SYSTEM to R.string.appearance_theme_system,
                ThemeMode.LIGHT to R.string.appearance_theme_light,
                ThemeMode.DARK to R.string.appearance_theme_dark,
            ).forEach { (mode, label) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = settings.themeMode == mode,
                            enabled = bothModes,
                            role = Role.RadioButton,
                        ) { onThemeMode(mode) },
                ) {
                    RadioButton(selected = settings.themeMode == mode, onClick = null, enabled = bothModes)
                    Text(
                        stringResource(label),
                        color = textColor(bothModes),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
            SwitchRow(
                R.string.appearance_pure_black,
                R.string.appearance_pure_black_hint,
                settings.pureBlack,
                onPureBlack,
                enabled = classic,
            )

            SectionTitle(R.string.appearance_colors)
            if (!classic) {
                Text(
                    stringResource(R.string.appearance_classic_only),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (dynamicColorAvailable) {
                SwitchRow(
                    R.string.appearance_dynamic,
                    R.string.appearance_dynamic_hint,
                    settings.dynamicColor,
                    onDynamicColor,
                    enabled = classic,
                )
            }
            val accentEnabled = classic && !(settings.dynamicColor && dynamicColorAvailable)
            Text(
                stringResource(R.string.appearance_accent),
                style = MaterialTheme.typography.bodyLarge,
                color = textColor(accentEnabled),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Accent.entries.forEach { accent ->
                    AccentDot(accent, selected = settings.accent == accent, enabled = accentEnabled) {
                        onAccent(accent)
                    }
                }
            }

            SectionTitle(R.string.appearance_grid)
            val sizes = listOf(
                GridSize.SMALL to R.string.appearance_grid_small,
                GridSize.MEDIUM to R.string.appearance_grid_medium,
                GridSize.LARGE to R.string.appearance_grid_large,
            )
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                sizes.forEachIndexed { index, (size, label) ->
                    SegmentedButton(
                        selected = settings.gridSize == size,
                        onClick = { onGridSize(size) },
                        shape = SegmentedButtonDefaults.itemShape(index, sizes.size),
                    ) { Text(stringResource(label)) }
                }
            }

            SectionTitle(R.string.appearance_background)
            Text(
                stringResource(R.string.appearance_background_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(shape = MaterialTheme.shapes.small, onClick = {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) {
                    Text(
                        stringResource(
                            if (settings.hasBackground) {
                                R.string.appearance_background_change
                            } else {
                                R.string.appearance_background_choose
                            },
                        ),
                    )
                }
                if (settings.hasBackground) {
                    TextButton(onClick = onRemoveBackground) {
                        Text(stringResource(R.string.appearance_background_remove))
                    }
                }
            }
            if (settings.hasBackground) {
                Text(
                    stringResource(R.string.appearance_background_dim, (settings.backgroundDim * 100).roundToInt()),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Slider(
                    value = settings.backgroundDim,
                    onValueChange = onBackgroundDim,
                    valueRange = 0f..MAX_BACKGROUND_DIM,
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 12.dp),
    )
}

/** Texte d'un réglage, estompé quand il ne s'applique pas. */
@Composable
private fun textColor(enabled: Boolean): Color =
    if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)

/** Vignette d'un thème : fond, carte, couleur principale et menu du bas, avec son nom. */
@Composable
private fun ThemePreview(theme: AppTheme, accent: Accent, dark: Boolean, selected: Boolean, onClick: () -> Unit) {
    val colors = themeScheme(theme, accent, dark)
    val app = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(10.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.width(92.dp).selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .height(72.dp)
                .clip(shape)
                .background(colors.background)
                .border(if (selected) 3.dp else 1.dp, if (selected) app.primary else app.outline, shape),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(8.dp)
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.surfaceContainerHighest)
                    .padding(horizontal = 6.dp),
            ) {
                Box(Modifier.size(14.dp).clip(CircleShape).background(colors.primary))
                Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(colors.onSurface))
            }
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().height(20.dp).background(colors.surfaceContainer),
            ) {
                Box(Modifier.size(18.dp, 10.dp).clip(CircleShape).background(colors.secondaryContainer))
                Box(Modifier.size(6.dp).clip(CircleShape).background(colors.onSurfaceVariant))
                Box(Modifier.size(6.dp).clip(CircleShape).background(colors.onSurfaceVariant))
            }
        }
        Text(
            stringResource(theme.label),
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            color = if (selected) app.primary else app.onSurface,
        )
    }
}

private val AppTheme.label: Int
    get() = when (this) {
        AppTheme.CLASSIC -> R.string.theme_classic
        AppTheme.MANGA -> R.string.theme_manga
        AppTheme.SAKURA -> R.string.theme_sakura
        AppTheme.OCEAN -> R.string.theme_ocean
        AppTheme.FOREST -> R.string.theme_forest
        AppTheme.NEON -> R.string.theme_neon
        AppTheme.PAPER -> R.string.theme_paper
        AppTheme.TERMINAL -> R.string.theme_terminal
        AppTheme.CONTRAST -> R.string.theme_contrast
    }

@Composable
private fun SwitchRow(title: Int, hint: Int, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge, color = textColor(enabled))
            Text(
                stringResource(hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun AccentDot(accent: Accent, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val name = stringResource(
        when (accent) {
            Accent.RED -> R.string.accent_red
            Accent.BLUE -> R.string.accent_blue
            Accent.GREEN -> R.string.accent_green
            Accent.PURPLE -> R.string.accent_purple
            Accent.ORANGE -> R.string.accent_orange
        },
    )
    val color = accentPreview(accent).let { if (enabled) it else it.copy(alpha = 0.35f) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(color)
            .border(if (selected) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            // Nom de la couleur lu par TalkBack, que la pastille soit choisie ou non.
            .semantics { contentDescription = name },
    ) {
        if (selected) Icon(Icons.Default.Check, contentDescription = null, tint = Color.White)
    }
}

package com.mangareminder.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.mangareminder.R
import com.mangareminder.data.BuyFormat
import com.mangareminder.data.BuyLinkSettings
import com.mangareminder.data.BuyVolume
import com.mangareminder.data.Retailer
import com.mangareminder.data.buyLinkSettingsFrom
import com.mangareminder.data.buyQuery
import com.mangareminder.data.buyUrl
import com.mangareminder.data.hiddenValue

private const val PREFS = "buy_links"

/** Réglages des liens d'achat, dans des préférences privées (hors collection). */
object BuyLinkPrefs {
    fun read(context: Context): BuyLinkSettings {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return buyLinkSettingsFrom(
            prefs.getString("default", null),
            prefs.getString("hidden", null),
            prefs.getString("format", null),
        )
    }

    fun write(context: Context, settings: BuyLinkSettings) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString("default", settings.default.name)
            putString("hidden", settings.hiddenValue())
            putString("format", settings.format.name)
        }
    }
}

/**
 * Tomes à acheter d'une série : « Acheter » ouvre la recherche chez le revendeur par défaut, le menu
 * « Chercher chez… » chez un autre. Rien ne part avant le clic ; le navigateur s'ouvre hors de l'app.
 */
@Composable
fun BuyDialog(seriesTitle: String, volumes: List<BuyVolume>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    var settings by remember { mutableStateOf(BuyLinkPrefs.read(context)) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val noBrowser = stringResource(R.string.buy_no_browser)
    val open = { retailer: Retailer, volume: BuyVolume ->
        // Sans navigateur (ou appli du revendeur), openUri lève une exception : on le dit.
        val format = settings.format
        runCatching {
            val url = buyUrl(retailer, buyQuery(seriesTitle, volume.volume, volume.isbn, format), format)
            uriHandler.openUri(checkNotNull(url))
        }
            .onFailure { Toast.makeText(context, noBrowser, Toast.LENGTH_LONG).show() }
        Unit
    }
    val change = { new: BuyLinkSettings ->
        settings = new
        BuyLinkPrefs.write(context, new)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            val title = if (editing) {
                stringResource(
                    R.string.buy_retailers,
                )
            } else {
                stringResource(R.string.buy_title, seriesTitle)
            }
            Text(title)
        },
        text = {
            if (editing) {
                RetailerSettings(settings, change)
            } else {
                LazyColumn(Modifier.heightIn(max = 400.dp)) {
                    item { FormatChoice(settings.format) { change(settings.copy(format = it)) } }
                    items(volumes, key = { it.volume }) { volume ->
                        BuyRow(volume, settings, onOpen = { open(it, volume) })
                    }
                    item {
                        Text(
                            stringResource(R.string.buy_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (editing) editing = false else onDismiss() }) {
                Text(stringResource(if (editing) R.string.action_back else R.string.action_close))
            }
        },
        dismissButton = {
            if (!editing) {
                TextButton(onClick = { editing = true }) { Text(stringResource(R.string.buy_retailers)) }
            }
        },
    )
}

/** Papier ou e-book : change la recherche et les revendeurs proposés, mémorisé avec les réglages. */
@Composable
private fun FormatChoice(format: BuyFormat, onChange: (BuyFormat) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(BuyFormat.PAPER to R.string.buy_format_paper, BuyFormat.EBOOK to R.string.buy_format_ebook)
            .forEach { (value, label) ->
                FilterChip(
                    selected = format == value,
                    onClick = { onChange(value) },
                    label = { Text(stringResource(label)) },
                )
            }
    }
}

@Composable
private fun BuyRow(volume: BuyVolume, settings: BuyLinkSettings, onOpen: (Retailer) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.volume_n, volume.volume), modifier = Modifier.weight(1f))
        val default = settings.defaultForFormat
        TextButton(onClick = { onOpen(default) }) {
            Text(default.label)
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(
                    Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.buy_search_at_volume, volume.volume),
                )
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                Text(
                    stringResource(R.string.buy_search_at),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
                settings.shownForFormat.forEach { retailer ->
                    DropdownMenuItem(
                        text = { Text(retailer.label) },
                        onClick = {
                            menu = false
                            onOpen(retailer)
                        },
                    )
                }
            }
        }
    }
}

/** Revendeurs affichés (cases) et revendeur du bouton « Acheter » (boutons radio). */
@Composable
private fun RetailerSettings(settings: BuyLinkSettings, onChange: (BuyLinkSettings) -> Unit) {
    LazyColumn(Modifier.heightIn(max = 400.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        item { Text(stringResource(R.string.buy_default_retailer), style = MaterialTheme.typography.titleSmall) }
        items(Retailer.entries, key = { "default-${it.name}" }) { retailer ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(
                        selected = retailer == settings.default,
                        role = Role.RadioButton,
                        onClick = { onChange(settings.withDefault(retailer)) },
                    ),
            ) {
                RadioButton(selected = retailer == settings.default, onClick = null)
                Text(retailer.label)
            }
        }
        item {
            HorizontalDivider()
            Text(stringResource(R.string.buy_shown_retailers), style = MaterialTheme.typography.titleSmall)
        }
        items(Retailer.entries, key = { "shown-${it.name}" }) { retailer ->
            val shown = retailer in settings.shown
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = shown,
                        // Le revendeur par défaut reste affiché.
                        enabled = retailer != settings.default,
                        role = Role.Checkbox,
                        onValueChange = { onChange(settings.toggle(retailer)) },
                    ),
            ) {
                Checkbox(checked = shown, onCheckedChange = null, enabled = retailer != settings.default)
                Text(retailer.label)
            }
        }
    }
}

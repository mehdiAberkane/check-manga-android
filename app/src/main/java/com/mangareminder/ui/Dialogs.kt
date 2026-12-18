package com.mangareminder.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mangareminder.R
import com.mangareminder.data.MAX_COMMENT_LENGTH
import com.mangareminder.data.MAX_LOCATION_LENGTH
import com.mangareminder.data.MAX_RATING
import com.mangareminder.data.MAX_VOLUME
import com.mangareminder.data.MergeResult
import com.mangareminder.data.PublicationStatus
import com.mangareminder.data.Series
import com.mangareminder.data.SeriesDetails
import com.mangareminder.data.SeriesRepository
import com.mangareminder.data.formatVolumes
import com.mangareminder.data.mergeCollections
import com.mangareminder.data.parsePrice
import com.mangareminder.data.parseVolumes
import com.mangareminder.data.priceInput
import com.mangareminder.releases.SeriesSuggestion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun SuggestionList(result: Result<List<SeriesSuggestion>>, onPick: (SeriesSuggestion) -> Unit) {
    val found = result.getOrNull()
    if (found.isNullOrEmpty()) {
        Text(
            stringResource(if (result.isFailure) R.string.cover_search_failed else R.string.suggest_none),
            style = MaterialTheme.typography.bodyMedium,
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        found.forEach { suggestion ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { onPick(suggestion) },
            ) {
                val coverModifier = Modifier.width(40.dp).aspectRatio(2f / 3f)
                if (suggestion.cover != null) {
                    CoverImage(suggestion.cover, null, coverModifier)
                } else {
                    Spacer(coverModifier)
                }
                Column {
                    Text(suggestion.title, style = MaterialTheme.typography.bodyLarge)
                    suggestion.lastVolume?.let {
                        Text(
                            stringResource(R.string.suggest_last_volume, it),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

internal fun statusLabel(status: PublicationStatus): Int = when (status) {
    PublicationStatus.ONGOING -> R.string.status_ongoing
    PublicationStatus.FINISHED -> R.string.status_finished
    PublicationStatus.PAUSED -> R.string.status_paused
}

@Composable
fun SeriesDialog(
    heading: String,
    initialTitle: String,
    initialTotal: Int?,
    onDismiss: () -> Unit,
    onConfirm: (title: String, totalVolumes: Int?, cover: String?, details: SeriesDetails) -> Unit,
    /** Recherche de séries (ajout seulement) ; null : pas de bouton « Rechercher ». */
    onSearch: (suspend (String) -> Result<List<SeriesSuggestion>>)? = null,
    /** Parution, note, commentaire et rangement (modification seulement) ; null : pas ces champs à l'ajout. */
    initialDetails: SeriesDetails? = null,
) {
    var title by rememberSaveable { mutableStateOf(initialTitle) }
    // Proposition choisie : sa couverture n'est gardée que si le titre n'est pas modifié ensuite.
    var chosenTitle by rememberSaveable { mutableStateOf<String?>(null) }
    var chosenCover by rememberSaveable { mutableStateOf<String?>(null) }
    var suggestions by remember { mutableStateOf<Result<List<SeriesSuggestion>>?>(null) }
    var searching by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var total by rememberSaveable { mutableStateOf(initialTotal?.toString() ?: "") }
    var status by rememberSaveable { mutableStateOf(initialDetails?.status ?: PublicationStatus.ONGOING) }
    // 0 : pas de note (un Int se sauvegarde sans adaptateur).
    var rating by rememberSaveable { mutableStateOf(initialDetails?.rating ?: 0) }
    var comment by rememberSaveable { mutableStateOf(initialDetails?.comment ?: "") }
    var location by rememberSaveable { mutableStateOf(initialDetails?.location ?: "") }
    var wish by rememberSaveable { mutableStateOf(initialDetails?.wish ?: false) }
    var priceText by rememberSaveable { mutableStateOf(priceInput(initialDetails?.price)) }
    val priceValue = if (priceText.isBlank()) null else parsePrice(priceText)
    val priceValid = priceText.isBlank() || priceValue != null
    val canWish = initialDetails == null || initialDetails.canWish
    val totalValue = total.toIntOrNull()
    val totalValid = total.isEmpty() || (totalValue != null && totalValue in 1..MAX_VOLUME)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(heading) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(SeriesRepository.MAX_TITLE_LENGTH) },
                    label = { Text(stringResource(R.string.field_title)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
                if (onSearch != null) {
                    TextButton(
                        enabled = !searching && title.isNotBlank(),
                        onClick = {
                            searching = true
                            suggestions = null
                            scope.launch {
                                suggestions = onSearch(title.trim())
                                searching = false
                            }
                        },
                    ) { Text(stringResource(R.string.suggest_search)) }
                    if (searching) CircularProgressIndicator()
                    suggestions?.let { result ->
                        SuggestionList(result) { picked ->
                            title = picked.title
                            chosenTitle = picked.title
                            chosenCover = picked.cover
                            picked.lastVolume?.let { total = it.toString() }
                            suggestions = null
                        }
                    }
                }
                OutlinedTextField(
                    value = total,
                    onValueChange = { total = it.filter(Char::isDigit).take(3) },
                    label = { Text(stringResource(R.string.field_total)) },
                    supportingText = { Text(stringResource(R.string.field_total_hint)) },
                    isError = !totalValid,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                // À la modification, seulement tant qu'aucun tome n'est possédé.
                if (canWish) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.toggleable(value = wish, role = Role.Checkbox, onValueChange = {
                            wish = it
                        }),
                    ) {
                        Checkbox(checked = wish, onCheckedChange = null)
                        Text(stringResource(R.string.wish_label), Modifier.padding(start = 8.dp))
                    }
                }
                if (initialDetails != null) {
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it.take(7) },
                        label = { Text(stringResource(R.string.price_label)) },
                        supportingText = { Text(stringResource(R.string.price_hint)) },
                        isError = !priceValid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                    )
                    Text(stringResource(R.string.status_label), style = MaterialTheme.typography.labelLarge)
                    // FlowRow : les puces passent à la ligne au lieu d'être écrasées dans la boîte étroite.
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PublicationStatus.entries.forEach { option ->
                            FilterChip(
                                selected = status == option,
                                onClick = { status = option },
                                label = { Text(stringResource(statusLabel(option))) },
                            )
                        }
                    }
                    Text(stringResource(R.string.rating_label), style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        (1..MAX_RATING).forEach { value ->
                            FilterChip(
                                selected = rating == value,
                                // Toucher la note choisie l'enlève.
                                onClick = { rating = if (rating == value) 0 else value },
                                label = { Text(stringResource(R.string.rating_chip, value)) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = location,
                        onValueChange = { location = it.take(MAX_LOCATION_LENGTH) },
                        label = { Text(stringResource(R.string.location_label)) },
                        supportingText = { Text(stringResource(R.string.location_hint)) },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it.take(MAX_COMMENT_LENGTH) },
                        label = { Text(stringResource(R.string.comment_label)) },
                        minLines = 2,
                        maxLines = 5,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val details =
                        SeriesDetails(
                            status,
                            rating.takeIf {
                                it > 0
                            },
                            comment,
                            location,
                            wish && canWish,
                            price = priceValue,
                        )
                    onConfirm(title.trim(), totalValue, chosenCover.takeIf { title == chosenTitle }, details)
                },
                enabled = title.isNotBlank() && totalValid && priceValid,
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
fun AddVolumesDialog(onDismiss: () -> Unit, onConfirm: (Set<Int>) -> Unit) {
    var input by rememberSaveable { mutableStateOf("") }
    val parsed = parseVolumes(input)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_volumes_title)) },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text(stringResource(R.string.field_owned)) },
                placeholder = { Text("ex : 1-12, 15, 17") },
                supportingText = {
                    when {
                        input.isBlank() -> Text(stringResource(R.string.volumes_hint))

                        parsed == null -> Text(stringResource(R.string.volumes_invalid))

                        else -> Text(
                            pluralStringResource(
                                R.plurals.volumes_preview,
                                parsed.size,
                                parsed.size,
                                formatVolumes(parsed),
                            ),
                            maxLines = 2,
                        )
                    }
                },
                isError = input.isNotBlank() && parsed == null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            )
        },
        confirmButton = {
            TextButton(onClick = {
                parsed?.let(onConfirm)
            }, enabled = parsed != null) { Text(stringResource(R.string.action_add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/**
 * Collection vide : un simple import. Sinon « Fusionner » (rien n'est retiré) ou « Remplacer ».
 * @param onMerge ignoré quand la collection est vide.
 */
@Composable
fun ImportDialog(
    imported: List<Series>,
    current: List<Series>,
    onDismiss: () -> Unit,
    onReplace: () -> Unit,
    onMerge: () -> Unit = {},
) {
    // Calculée hors du fil principal : une grosse sauvegarde figerait l'affichage.
    val merge by produceState<MergeResult?>(null, imported, current) {
        value = null
        if (current.isNotEmpty()) value = withContext(Dispatchers.Default) { mergeCollections(current, imported) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.import_title)) },
        text = {
            if (current.isEmpty()) {
                Text(pluralStringResource(R.plurals.import_add, imported.size, imported.size))
                return@AlertDialog
            }
            val merge = merge
            if (merge == null) {
                CircularProgressIndicator()
                return@AlertDialog
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (merge.changesNothing) {
                        stringResource(R.string.import_merge_nothing)
                    } else {
                        stringResource(
                            R.string.import_merge,
                            pluralStringResource(R.plurals.merge_added, merge.added, merge.added),
                            pluralStringResource(R.plurals.merge_completed, merge.completed, merge.completed),
                            pluralStringResource(R.plurals.merge_volumes, merge.volumesAdded, merge.volumesAdded),
                        )
                    },
                )
                if (merge.skipped > 0) {
                    Text(
                        stringResource(R.string.import_merge_full, merge.skipped),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Text(
                    stringResource(
                        R.string.import_replace,
                        pluralStringResource(R.plurals.series_count, current.size, current.size),
                        pluralStringResource(R.plurals.series_count, imported.size, imported.size),
                    ),
                )
            }
        },
        confirmButton = {
            if (current.isEmpty()) {
                TextButton(onClick = onReplace) { Text(stringResource(R.string.action_import)) }
            } else {
                TextButton(onClick = onReplace) { Text(stringResource(R.string.action_replace)) }
                TextButton(onClick = onMerge, enabled = merge?.changesNothing == false) {
                    Text(stringResource(R.string.action_merge))
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
fun SaveErrorDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.save_error_title)) },
        text = {
            Text(stringResource(R.string.save_error_text))
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) } },
    )
}

@Composable
fun CollectionFullDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.collection_full_title)) },
        text = {
            Text(
                pluralStringResource(
                    R.plurals.collection_full_text,
                    SeriesRepository.MAX_SERIES,
                    SeriesRepository.MAX_SERIES,
                ),
            )
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) } },
    )
}

@Composable
fun DeleteSeriesDialog(title: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delete_title)) },
        text = { Text(stringResource(R.string.delete_text, title)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

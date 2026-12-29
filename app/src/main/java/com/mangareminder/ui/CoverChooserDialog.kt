package com.mangareminder.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mangareminder.R
import com.mangareminder.data.SeriesRepository
import com.mangareminder.releases.CoverChoice

/** Choix de la couverture : parmi celles trouvées en ligne (titre corrigeable), une photo ou une image. */
@Composable
fun CoverChooserDialog(
    search: CoverSearch,
    seriesTitle: String,
    hasChosenCover: Boolean,
    onSearch: (String) -> Unit,
    onChoose: (String?) -> Unit,
    onTakePhoto: () -> Unit,
    onPickImage: () -> Unit,
    onDismiss: () -> Unit,
) {
    var title by rememberSaveable(seriesTitle) { mutableStateOf(seriesTitle) }
    val keyboard = LocalSoftwareKeyboardController.current
    val submit = {
        if (title.isNotBlank()) {
            keyboard?.hide()
            onSearch(title)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cover_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(SeriesRepository.MAX_TITLE_LENGTH) },
                    label = { Text(stringResource(R.string.cover_search_title)) },
                    supportingText = { Text(stringResource(R.string.cover_search_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submit() }),
                    trailingIcon = {
                        IconButton(onClick = submit, enabled = title.isNotBlank()) {
                            Icon(Icons.Default.Search, stringResource(R.string.cover_search_action))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                when (search) {
                    CoverSearch.Loading -> {
                        Text(stringResource(R.string.cover_searching))
                        CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                    }

                    is CoverSearch.Results -> {
                        search.failedSources.forEach {
                            Text(
                                stringResource(R.string.cover_source_failed, it),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (search.choices.isEmpty()) {
                            Text(stringResource(R.string.cover_none_found))
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 72.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                // La grille cède la place au clavier et aux boutons sur un petit écran.
                                modifier = Modifier.weight(1f, fill = false).heightIn(max = 360.dp),
                            ) {
                                items(search.choices, key = { it.url }) { choice ->
                                    CoverChoiceItem(choice, onClick = { onChoose(choice.url) })
                                }
                            }
                        }
                    }
                }
                FlowRow {
                    TextButton(onClick = onTakePhoto) { Text(stringResource(R.string.cover_take_photo)) }
                    TextButton(onClick = onPickImage) { Text(stringResource(R.string.cover_pick_image)) }
                }
            }
        },
        confirmButton = {
            if (hasChosenCover) {
                TextButton(onClick = { onChoose(null) }) { Text(stringResource(R.string.cover_auto)) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun CoverChoiceItem(choice: CoverChoice, onClick: () -> Unit) {
    val label = choice.volume?.let { stringResource(R.string.volume_n, it) } ?: choice.title
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
    ) {
        CoverImage(
            choice.url,
            contentDescription = label,
            modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f),
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            choice.source,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

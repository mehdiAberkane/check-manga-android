package com.mangareminder.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mangareminder.data.MAX_VOLUME
import com.mangareminder.data.Series

val PLANK_HEIGHT = 4.dp
private val MIN_SPINE = 3.5.dp
private val MAX_SPINE = 13.dp
private const val MAX_ROWS = 4

/** Emplacements de l'étagère : le total, ou jusqu'au prochain tome à acheter si le total est inconnu. */
fun shelfSize(series: Series): Int =
    (series.totalVolumes?.coerceAtLeast(series.lastOwned) ?: (series.lastOwned + 1)).coerceIn(1, MAX_VOLUME)

/**
 * Découpe les tomes 1..[count] en rangées de même longueur (la dernière peut être plus courte), sans
 * dépasser [perRow] tomes par rangée, sauf au-delà de [MAX_ROWS] rangées : les tranches s'amincissent alors.
 */
fun shelfRows(count: Int, perRow: Int): List<IntRange> {
    if (count <= 0) return emptyList()
    val rows = ceilDiv(count, perRow.coerceAtLeast(1)).coerceAtMost(MAX_ROWS)
    val length = ceilDiv(count, rows)
    return (1..count step length).map { it..minOf(it + length - 1, count) }
}

private fun ceilDiv(a: Int, b: Int) = (a + b - 1) / b

/** Étagère d'une série : une tranche par tome possédé, un emplacement pâle par tome manquant. */
@Composable
fun SeriesShelf(series: Series, modifier: Modifier = Modifier) {
    val count = shelfSize(series)
    val owned = MaterialTheme.colorScheme.primary
    val gap = MaterialTheme.colorScheme.surfaceContainerHighest
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val rows = shelfRows(count, (maxWidth / MIN_SPINE).toInt())
        val spine = minOf(maxWidth / (rows.first().last), MAX_SPINE)
        Column {
            rows.forEachIndexed { index, volumes ->
                Canvas(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = if (index == 0) 0.dp else 6.dp)
                        .height(if (rows.size == 1) 36.dp else 22.dp),
                ) {
                    val step = spine.toPx()
                    val space = if (spine < 3.dp) 0f else 1.dp.toPx()
                    volumes.forEachIndexed { i, volume ->
                        drawRect(
                            color = if (volume in series.ownedVolumes) owned else gap,
                            topLeft = Offset(i * step, 0f),
                            size = Size(step - space, size.height),
                        )
                    }
                }
                Plank()
            }
        }
    }
}

@Composable
fun Plank(modifier: Modifier = Modifier, height: Dp = PLANK_HEIGHT) {
    Spacer(modifier.fillMaxWidth().height(height).background(MaterialTheme.colorScheme.outline))
}

/** Avec une image de fond, un texte posé sans carte a besoin d'un fond uni pour rester lisible. */
@Composable
fun Modifier.readableOverImage(): Modifier {
    val colors = MaterialTheme.colorScheme
    return if (colors.background.alpha < 1f) {
        background(colors.surface, MaterialTheme.shapes.small).padding(12.dp)
    } else {
        this
    }
}

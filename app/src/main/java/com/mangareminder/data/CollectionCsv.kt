package com.mangareminder.data

// --- Export lisible de la collection (tableur), sans dépendance Android (testé en unitaire). ---

/** Textes du fichier : le CSV est produit hors d'un écran, ses libellés viennent de strings.xml. */
class CsvLabels(
    /** En-têtes, dans l'ordre des colonnes de [collectionCsv]. */
    val columns: List<String>,
    val status: (PublicationStatus) -> String,
)

/** Nombre de colonnes de [collectionCsv] : les en-têtes de [CsvLabels] doivent en fournir autant. */
const val CSV_COLUMNS = 9

/**
 * La collection en CSV pour un tableur : séparateur « ; » (celui des tableurs en français),
 * fins de ligne CRLF, UTF-8 avec marque d'ordre des octets (sans elle, Excel lit mal les accents).
 *
 * Un texte qui commence par =, +, - ou @ serait pris pour une formule par le tableur : il est
 * précédé d'une apostrophe. Les titres, emplacements et commentaires viennent de l'utilisateur
 * ou d'un fichier importé : ce sont des données non fiables.
 */
fun collectionCsv(series: List<Series>, labels: CsvLabels): String {
    require(labels.columns.size == CSV_COLUMNS) { "Il faut $CSV_COLUMNS en-têtes" }
    val rows = buildList {
        add(labels.columns)
        series.forEach { s ->
            add(
                listOf(
                    s.title,
                    s.ownedCount.toString(),
                    formatVolumes(s.ownedVolumes),
                    formatVolumes(s.missingVolumes),
                    s.totalVolumes?.toString().orEmpty(),
                    labels.status(s.status),
                    s.rating?.toString().orEmpty(),
                    s.location.orEmpty(),
                    s.comment.orEmpty(),
                ),
            )
        }
    }
    return CSV_BOM + rows.joinToString(CSV_EOL) { row ->
        row.mapIndexed { index, cell -> csvCell(cell, protectFormula = index in TEXT_COLUMNS) }.joinToString(";")
    } + CSV_EOL
}

val CSV_BOM: String = 0xFEFF.toChar().toString()
private const val CSV_EOL = "\r\n"

// Titre, parution, emplacement, commentaire : les colonnes de texte libre. Les autres sont des nombres
// ou des plages (« 1-3, 5 ») écrites par l'application.
private val TEXT_COLUMNS = setOf(0, 5, 7, 8)

private fun csvCell(value: String, protectFormula: Boolean): String {
    val safe = if (protectFormula && value.firstOrNull() in FORMULA_STARTS) "'$value" else value
    return if (safe.any { it == ';' || it == '"' || it == '\r' || it == '\n' }) {
        "\"" + safe.replace("\"", "\"\"") + "\""
    } else {
        safe
    }
}

// Tabulation et retour chariot : certains tableurs les ignorent avant de lire une formule.
private val FORMULA_STARTS = setOf('=', '+', '-', '@', '\t', '\r')

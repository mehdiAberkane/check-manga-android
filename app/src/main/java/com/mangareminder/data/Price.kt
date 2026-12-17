package com.mangareminder.data

// --- Prix des tomes, en centimes d'euro, sans dépendance Android (testé en unitaire). ---

/** Plus grand prix accepté pour un tome (1 000 €) : au-delà, c'est une faute de frappe ou un fichier piégé. */
const val MAX_PRICE_CENTS = 100_000

private val MONTH = Regex("\\d{4}-(0[1-9]|1[0-2])")

/** Mois d'achat « 2026-12 » valide. */
fun isValidMonth(value: String): Boolean = MONTH.matches(value)

/** « 7,50 € » ; les centimes sont toujours écrits. */
fun formatPrice(cents: Int): String = "%d,%02d €".format(cents / 100, cents % 100)

/** Lit « 7,5 », « 7.50 » ou « 8 » (euros) en centimes ; null si ce n'est pas un prix de 0 à [MAX_PRICE_CENTS]. */
fun parsePrice(input: String): Int? {
    val match = Regex("(\\d{1,4})(?:[.,](\\d{1,2}))?").matchEntire(input.trim()) ?: return null
    val euros = match.groupValues[1].toInt()
    val cents = match.groupValues[2].padEnd(2, '0').ifEmpty { "00" }.toInt()
    return (euros * 100 + cents).takeIf { it <= MAX_PRICE_CENTS }
}

/** Prix saisi pour un champ : « 7,50 » (sans le symbole), vide s'il n'y en a pas. */
fun priceInput(cents: Int?): String = cents?.let { "%d,%02d".format(it / 100, it % 100) }.orEmpty()

package com.example.util

import java.util.Locale

/**
 * Politique des devises : chaque pays a 3 devises — USD et EUR (internationales) et sa devise
 * nationale, fournie par le serveur selon le pays du profil. Rien n'est supposé pour la RDC.
 */
object Currencies {
    val INTERNATIONAL: List<String> = listOf("USD", "EUR")

    fun normalize(code: String?): String? =
        code?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.length == 3 && it.all(Char::isLetter) }

    fun isInternational(code: String?): Boolean = normalize(code) in INTERNATIONAL

    /** USD, EUR puis la devise nationale de l'utilisateur (si connue et différente). */
    fun forUser(nationalCode: String?): List<String> =
        (INTERNATIONAL + listOfNotNull(normalize(nationalCode))).distinct()

    /** Devises autorisées pour un transfert : international ⇒ USD/EUR seulement. */
    fun forTransfer(nationalCode: String?, sameCountry: Boolean): List<String> =
        if (sameCountry) forUser(nationalCode) else INTERNATIONAL

    fun symbol(code: String?): String = when (normalize(code)) {
        "USD" -> "$"
        "EUR" -> "€"
        else -> normalize(code) ?: ""
    }

    /** Affichage uniquement : devises sans centimes usuels. */
    fun decimals(code: String?): Int = when (normalize(code)) {
        "CDF", "XOF", "XAF", "GNF", "RWF", "UGX", "BIF", "KMF", "MGA", "PYG", "VND", "JPY", "KRW" -> 0
        else -> 2
    }

    fun format(amount: Double, code: String?): String =
        String.format(Locale.US, "%,.${decimals(code)}f", amount)
}

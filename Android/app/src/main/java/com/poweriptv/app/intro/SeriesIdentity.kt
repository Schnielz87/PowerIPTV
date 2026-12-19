package com.poweriptv.app.intro

/**
 * Serie unabhaengig vom Zugang erkennen: Gelerntes (Intro, Abspann) gilt fuer die ganze App, nicht nur fuer die
 * Nummer, die ein Anbieter/Server der Serie gibt. "Dexter: Wiedererwachen # DE" (Zugang 1) und
 * "DE: Dexter: Wiedererwachen (2025)" (Zugang 2) ergeben denselben Schluessel. Gleichnamige verschiedene Serien
 * werden ueber das Jahr getrennt ([sameYear]). Ohne Android-Abhaengigkeiten (auch in der Windows-App genutzt).
 */
object SeriesIdentity {
    private val langPrefix = Regex("""^\s*(\[[A-Za-z]{2,3}\]\*?|[A-Z]{2,3}\s*\*?\s*[:|\-–])\s*""")
    private val hashSuffix = Regex("""\s*#.*$""")
    private val yearParen = Regex("""\((19|20)\d{2}\)""")
    private val qualityTag = Regex("""(?i)\b(hd|fhd|uhd|4k|sd|ger|german|deutsch|multi|dubbed|subbed|omu)\b""")

    /** Name ohne Sprachkennung, Jahr und Qualitaets-Zusatz, klein und nur Buchstaben/Ziffern (leer = unbrauchbar). */
    fun nameKey(name: String): String {
        var n = name
        repeat(2) { n = langPrefix.replace(n, "") }
        n = hashSuffix.replace(n, "")
        n = yearParen.replace(n, " ")
        n = qualityTag.replace(n, " ")
        return n.lowercase().replace(Regex("""[^\p{L}\p{Nd}]+"""), " ").trim()
    }

    /** Schluessel fuer gelerntes Wissen ueber eine Serie ("N:dexter wiedererwachen"), null wenn der Name nichts taugt. */
    fun key(name: String): String? {
        // Ergebnis merken: der Player fragt alle 0,5 s – ohne Merken entstand staendig Speicher-Muell (Absturz auf TV-Sticks)
        val k = cache[name] ?: (nameKey(name).takeIf { it.length >= 2 }?.let { "N:$it" } ?: "").also {
            if (cache.size > 500) cache.clear()
            cache[name] = it
        }
        return k.takeIf { it.isNotEmpty() }
    }

    private val cache = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** Jahr der Serie: aus der Anbieter-Angabe, sonst aus "(2025)" im Namen. */
    fun year(name: String, year: Int?): Int? =
        year?.takeIf { it in 1900..2100 } ?: yearParen.find(name)?.value?.trim('(', ')')?.toIntOrNull()

    /** Unterschiedliche Jahre = andere Serie gleichen Namens (ohne Jahr auf einer Seite: gleich). */
    fun sameYear(a: Int?, b: Int?) = a == null || b == null || a == b
}

package com.poweriptv.app.data

/**
 * Marvel-Liste in der Favoriten-Ansicht gegliedert anzeigen (Wunsch des Nutzers):
 *   "Chronologische Reihenfolge" – Filme und Serien in der Reihenfolge der Handlung
 *   "Übrige Marvel-Filme"       – alles andere aus der Liste, nach Erscheinungsjahr
 *   + Hinweis, was aus der Chronologie noch fehlt, und "Fehlende hinzufügen".
 * Gilt fuer jede eigene Liste, deren Name "Marvel" enthaelt. Die Liste selbst bleibt unveraendert (nur Anzeige).
 *
 * Reihenfolge 1–41: moviepilot-Liste "Alle Marvel Filme (MCU) in chronologischer Reihenfolge" (Turokko).
 * Ab 42 (nach 2023 erschienen, dort nicht enthalten) ergaenzt in Handlungs-Reihenfolge.
 * Geteilt zwischen Android und Windows.
 */
object MarvelChronology {
    data class Entry(val pos: Int, val title: String, val year: Int, val series: Boolean, val aliases: List<String>)

    private fun f(pos: Int, title: String, year: Int, vararg aliases: String) = Entry(pos, title, year, false, listOf(title) + aliases)
    private fun s(pos: Int, title: String, year: Int, vararg aliases: String) = Entry(pos, title, year, true, listOf(title) + aliases)

    val entries: List<Entry> = listOf(
        f(1, "Captain America: The First Avenger", 2011, "The First Avenger", "Captain America - The First Avenger", "Captain America 1"),
        f(2, "Iron Man", 2008),
        f(3, "Der unglaubliche Hulk", 2008, "The Incredible Hulk", "Der Unglaubliche Hulk"),
        f(4, "Iron Man 2", 2010),
        f(5, "Thor", 2011),
        f(6, "Marvel's The Avengers", 2012, "The Avengers", "Avengers", "Marvel’s The Avengers", "Avengers 1"),
        f(7, "Iron Man 3", 2013),
        f(8, "Thor: The Dark Kingdom", 2013, "Thor 2: The Dark Kingdom", "Thor: The Dark World", "Thor 2", "Thor - The Dark Kingdom"),
        f(9, "Captain America: The Return of the First Avenger", 2014, "Captain America 2: The Return of the First Avenger", "The Return of the First Avenger", "Captain America: The Winter Soldier", "Captain America 2"),
        f(10, "Guardians of the Galaxy", 2014, "Guardians of the Galaxy Vol. 1"),
        f(11, "Avengers: Age of Ultron", 2015, "Marvel's The Avengers 2: Age of Ultron", "Avengers 2: Age of Ultron", "Avengers 2"),
        f(12, "Ant-Man", 2015, "Antman"),
        f(13, "The First Avenger: Civil War", 2016, "Captain America: Civil War", "Civil War", "Captain America 3"),
        f(14, "Doctor Strange", 2016),
        f(15, "Guardians of the Galaxy Vol. 2", 2017, "Guardians of the Galaxy 2"),
        f(16, "Spider-Man: Homecoming", 2017, "Spiderman: Homecoming"),
        f(17, "Thor: Tag der Entscheidung", 2017, "Thor 3: Tag der Entscheidung", "Thor: Ragnarok", "Thor 3"),
        f(18, "Black Panther", 2018),
        f(19, "Black Widow", 2021),
        f(20, "Avengers: Infinity War", 2018, "Avengers 3: Infinity War", "Avengers 3"),
        f(21, "Ant-Man and the Wasp", 2018, "Ant-Man and The Wasp", "Ant-Man & the Wasp", "Ant-Man 2"),
        f(22, "Captain Marvel", 2019),
        f(23, "Avengers: Endgame", 2019, "Avengers 4: Endgame", "Avengers 4"),
        f(24, "Spider-Man: Far From Home", 2019, "Spiderman: Far From Home"),
        f(25, "Spider-Man: No Way Home", 2021, "Spiderman: No Way Home"),
        s(26, "Loki", 2021),
        s(27, "WandaVision", 2021, "Wanda Vision"),
        f(28, "Shang-Chi and the Legend of the Ten Rings", 2021, "Shang-Chi und die Legende der zehn Ringe", "Shang-Chi"),
        s(29, "Hawkeye", 2021),
        f(30, "Eternals", 2021),
        f(31, "Morbius", 2022),
        f(32, "Doctor Strange in the Multiverse of Madness", 2022, "Doctor Strange 2"),
        f(33, "Thor: Love and Thunder", 2022, "Thor 4: Love and Thunder", "Thor 4"),
        s(34, "The Falcon and the Winter Soldier", 2021, "Falcon and the Winter Soldier"),
        s(35, "Moon Knight", 2022),
        s(36, "Ms. Marvel", 2022, "Ms Marvel"),
        s(37, "She-Hulk: Die Anwältin", 2022, "She-Hulk: Attorney at Law", "She-Hulk"),
        f(38, "Black Panther: Wakanda Forever", 2022, "Black Panther 2: Wakanda Forever", "Black Panther 2", "Wakanda Forever"),
        f(39, "Ant-Man and the Wasp: Quantumania", 2023, "Ant-Man and The Wasp: Quantumania", "Ant-Man 3", "Quantumania"),
        f(40, "The Marvels", 2023, "Captain Marvel 2"),
        f(41, "Guardians of the Galaxy Vol. 3", 2023, "Guardians of the Galaxy 3"),
        // --- nach 2023 (nicht in der moviepilot-Liste), in Handlungs-Reihenfolge ergaenzt ---
        s(42, "Secret Invasion", 2023),
        s(43, "Echo", 2024),
        f(44, "Deadpool & Wolverine", 2024, "Deadpool and Wolverine", "Deadpool 3"),
        s(45, "Agatha All Along", 2024, "Agatha"),
        s(46, "Daredevil: Born Again", 2025),
        f(47, "Captain America: Brave New World", 2025, "Captain America 4", "Brave New World"),
        f(48, "Thunderbolts*", 2025, "Thunderbolts", "The New Avengers"),
        s(49, "Ironheart", 2025),
        f(50, "The Fantastic Four: First Steps", 2025, "Fantastic Four: First Steps", "Fantastic Four: Erste Schritte", "The Fantastic 4: First Steps"),
        s(51, "Wonder Man", 2026),
        f(52, "Spider-Man: Brand New Day", 2026, "Spiderman: Brand New Day"),
    )

    /** Gilt fuer Listen, deren Name "Marvel" enthaelt. */
    fun appliesTo(listName: String?) = listName?.contains("marvel", ignoreCase = true) == true

    fun norm(s: String): String = com.poweriptv.app.ai.AiRecommender.cleanTitle(s)
        .replace(Regex("""\s*[\[(]?\b(19|20)\d{2}\b[\])]?\s*$"""), "") // Jahr am Ende ("Thor 2011")
        .lowercase().replace("&", "and").replace("’", "'")
        .replace(Regex("[^a-z0-9äöüß]"), "")

    private val index: Map<String, Entry> by lazy { entries.flatMap { e -> e.aliases.map { norm(it) to e } }.toMap() }

    /** Welcher Chronologie-Eintrag ist dieser Titel? (exakt ueber Original- oder deutschen Titel) */
    fun match(item: ContentItem): Entry? = index[norm(item.name)]

    data class Arranged(
        /** Chronologie: Eintrag -> alle passenden Titel der Liste (z.B. DE- und EN-Fassung). */
        val chrono: List<Pair<Entry, List<ContentItem>>>,
        val others: List<ContentItem>,
        val missing: List<Entry>,
    )

    private val yearRe = Regex("""\b(19|20)\d{2}\b""")
    private fun yearOf(i: ContentItem): Int = i.year ?: yearRe.findAll(i.name).lastOrNull()?.value?.toIntOrNull() ?: 9999

    fun arrange(items: List<ContentItem>): Arranged {
        val byEntry = LinkedHashMap<Entry, MutableList<ContentItem>>()
        val others = mutableListOf<ContentItem>()
        items.forEach { i -> match(i)?.let { byEntry.getOrPut(it) { mutableListOf() } += i } ?: run { others += i } }
        val chrono = entries.mapNotNull { e -> byEntry[e]?.let { e to it.toList() } }
        val missing = entries.filter { it !in byEntry }
        return Arranged(chrono, others.sortedWith(compareBy<ContentItem> { yearOf(it) }.thenBy { it.name.lowercase() }), missing)
    }

    private val deRe = Regex("""(?i)(?:#|\||\[)\s*(de|ger)\b|^\W*(de|ger)\s*[|:\-–]""")

    /**
     * Fehlende Eintraege im Angebot suchen (Filme bzw. Serien), deutsche Fassung bevorzugt.
     * Liefert die gefundenen Titel und die Eintraege, die der Anbieter nicht hat.
     */
    fun findMissing(missing: List<Entry>, movies: List<ContentItem>, series: List<ContentItem>): Pair<List<ContentItem>, List<Entry>> {
        fun pick(list: List<ContentItem>, e: Entry): ContentItem? {
            val hits = list.filter { match(it) == e }
            return hits.firstOrNull { deRe.containsMatchIn(it.name) } ?: hits.firstOrNull()
        }
        val found = mutableListOf<ContentItem>()
        val notFound = mutableListOf<Entry>()
        missing.forEach { e -> (pick(if (e.series) series else movies, e) ?: pick(if (e.series) movies else series, e))?.let { found += it } ?: run { notFound += e } }
        return found to notFound
    }
}

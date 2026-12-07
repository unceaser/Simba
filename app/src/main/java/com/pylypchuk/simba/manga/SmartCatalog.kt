package com.pylypchuk.simba.manga

import com.pylypchuk.simba.Graph
import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import com.pylypchuk.simba.ui.manga.langName
import eu.kanade.tachiyomi.source.model.SManga

/**
 * "Розумний каталог": одним дотиком розкладає мангу з бібліотеки по збірках — за жанрами й їх поєднаннями,
 * автором, форматом (манга / манхва / маньхуа), прогресом читання, довжиною, статусом виходу, джерелом
 * й мовою — і сам дає кожній назву та пояснення, чому тайтли разом.
 */
object SmartCatalog {

    /** Готова збірка: назва, чому разом, тайтли. */
    class Group(val name: String, val note: String, val ids: List<String>, val kind: String)

    /** Канонічні жанри: синоніми з різних джерел (рос./укр./англ.) → одна назва мовою інтерфейсу. */
    private class Genre(val key: String, val synonyms: Set<String>, val labels: List<String>)

    // Підписи: en, uk, de, es, it, fr
    private val GENRES = listOf(
        Genre("action", setOf("экшен", "экшн", "action", "бойовик", "екшн", "екшен", "боевик"), listOf("Action", "Екшн", "Action", "Acción", "Azione", "Action")),
        Genre("fantasy", setOf("фэнтези", "фентезі", "fantasy", "фэнтэзи"), listOf("Fantasy", "Фентезі", "Fantasy", "Fantasía", "Fantasy", "Fantasy")),
        Genre("romance", setOf("романтика", "romance", "романс"), listOf("Romance", "Романтика", "Romantik", "Romance", "Romantico", "Romance")),
        Genre("comedy", setOf("комедия", "комедія", "comedy", "юмор", "гумор"), listOf("Comedy", "Комедія", "Komödie", "Comedia", "Commedia", "Comédie")),
        Genre("drama", setOf("драма", "drama"), listOf("Drama", "Драма", "Drama", "Drama", "Dramma", "Drame")),
        Genre("martial", setOf("боевые искусства", "бойові мистецтва", "martial arts"), listOf("Martial arts", "Бойові мистецтва", "Kampfkunst", "Artes marciales", "Arti marziali", "Arts martiaux")),
        Genre("isekai", setOf("исекай", "ісекай", "isekai", "попаданцы", "попаданці", "попаданец"), listOf("Isekai", "Ісекай", "Isekai", "Isekai", "Isekai", "Isekai")),
        Genre("school", setOf("школа", "школьная жизнь", "шкільне життя", "school life", "school", "школьники"), listOf("School life", "Шкільне життя", "Schulleben", "Vida escolar", "Vita scolastica", "Vie scolaire")),
        Genre("adventure", setOf("приключения", "пригоди", "adventure"), listOf("Adventure", "Пригоди", "Abenteuer", "Aventura", "Avventura", "Aventure")),
        Genre("supernatural", setOf("сверхъестественное", "надприродне", "supernatural", "мистика", "містика"), listOf("Supernatural", "Надприродне", "Übernatürlich", "Sobrenatural", "Soprannaturale", "Surnaturel")),
        Genre("mystery", setOf("детектив", "mystery", "загадка", "таємниця"), listOf("Mystery", "Детектив", "Mystery", "Misterio", "Mistero", "Mystère")),
        Genre("horror", setOf("ужасы", "жахи", "horror", "хоррор"), listOf("Horror", "Жахи", "Horror", "Terror", "Horror", "Horreur")),
        Genre("slice", setOf("повседневность", "повсякденність", "slice of life"), listOf("Slice of life", "Повсякденність", "Alltag", "Recuentos de la vida", "Slice of life", "Tranche de vie")),
        Genre("scifi", setOf("научная фантастика", "наукова фантастика", "sci-fi", "science fiction", "фантастика"), listOf("Sci-fi", "Наукова фантастика", "Science-Fiction", "Ciencia ficción", "Fantascienza", "Science-fiction")),
        Genre("historical", setOf("история", "історичне", "historical", "исторический"), listOf("Historical", "Історичне", "Historisch", "Histórico", "Storico", "Historique")),
        Genre("psychological", setOf("психология", "психологическое", "психологія", "psychological"), listOf("Psychological", "Психологічне", "Psychologisch", "Psicológico", "Psicologico", "Psychologique")),
        Genre("reincarnation", setOf("реинкарнация", "реінкарнація", "reincarnation", "перерождение", "переродження"), listOf("Reincarnation", "Переродження", "Wiedergeburt", "Reencarnación", "Reincarnazione", "Réincarnation")),
        Genre("murim", setOf("мурим", "murim"), listOf("Murim", "Мурім", "Murim", "Murim", "Murim", "Murim")),
        Genre("magic", setOf("магия", "магія", "magic", "маги", "волшебники", "чарівники", "mages", "магическая академия"), listOf("Magic", "Магія", "Magie", "Magia", "Magia", "Magie")),
        Genre("game", setOf("система", "system", "игровые элементы", "ігрові елементи", "game elements", "game", "игра", "гра", "навыки", "навички", "skills", "уровни", "levels"), listOf("Game & system", "Гра й система", "Spiel & System", "Juego y sistema", "Gioco e sistema", "Jeu et système")),
        Genre("revenge", setOf("месть", "помста", "revenge"), listOf("Revenge", "Помста", "Rache", "Venganza", "Vendetta", "Vengeance")),
        Genre("dungeons", setOf("подземелья", "підземелля", "dungeons", "dungeon"), listOf("Dungeons", "Підземелля", "Dungeons", "Mazmorras", "Dungeon", "Donjons")),
        Genre("cultivation", setOf("культивация", "культивація", "cultivation"), listOf("Cultivation", "Культивація", "Kultivierung", "Cultivo", "Coltivazione", "Cultivation")),
        Genre("sports", setOf("спорт", "sports", "sport"), listOf("Sports", "Спорт", "Sport", "Deportes", "Sport", "Sport")),
        Genre("tragedy", setOf("трагедия", "трагедія", "tragedy"), listOf("Tragedy", "Трагедія", "Tragödie", "Tragedia", "Tragedia", "Tragédie")),
    )

    /** Формати (тип тайтлу) — окремо від жанрів. */
    private val FORMATS = listOf(
        Genre("manhwa", setOf("манхва", "manhwa", "корея", "korean"), listOf("Manhwa", "Манхва", "Manhwa", "Manhwa", "Manhwa", "Manhwa")),
        Genre("manga", setOf("манга", "manga", "япония", "japanese"), listOf("Manga", "Манга", "Manga", "Manga", "Manga", "Manga")),
        Genre("manhua", setOf("маньхуа", "маньхва", "manhua", "китай", "chinese"), listOf("Manhua", "Маньхуа", "Manhua", "Manhua", "Manhua", "Manhua")),
    )

    /** Службові теги джерел — не жанри. */
    private val IGNORE = setOf(
        "веб", "web", "вебтун", "webtoon", "в цвете", "в кольорі", "full color", "long strip", "цветная", "кольорова",
        "сёнэн", "сенен", "сьонен", "shounen", "shonen", "сэйнэн", "сейнен", "seinen", "сёдзё", "shoujo", "дзёсэй", "josei",
        "комикс", "комікс", "comic", "оригинал", "original", "адаптация", "adaptation", "сингл", "oneshot",
        "гг мужчина", "гг женщина", "гг имба", "гг не человек", "умный гг", "male lead", "female lead", "op mc",
    )

    private val langIndex: Int
        get() = when (L.locale.language) {
            "uk" -> 1; "de" -> 2; "es" -> 3; "it" -> 4; "fr" -> 5; else -> 0
        }

    private fun norm(s: String) = s.trim().lowercase().replace('ё', 'е')

    private fun canonical(tag: String, table: List<Genre>): Genre? {
        val n = norm(tag)
        return table.firstOrNull { g -> g.synonyms.any { norm(it) == n } }
    }

    private fun isNoise(tag: String): Boolean {
        val n = norm(tag)
        return n.isEmpty() || n in IGNORE || n.any { it.isDigit() } || n.length > 28
    }

    /** Будує збірки з манги в бібліотеці. */
    fun build(all: List<MangaEntry>): List<Group> {
        val lib = all.filter { it.favorite }
        if (lib.size < 3) return emptyList()
        val li = langIndex
        val now = System.currentTimeMillis()
        val cands = ArrayList<Pair<Group, Int>>() // збірка + пріоритет (менше — вище)

        // [maxShare] — збірка, що охоплює майже всю бібліотеку, нічого не розповідає ("Екшн" із 40 з 54 тайтлів)
        fun add(kind: String, prio: Int, name: String, note: String, items: List<MangaEntry>, min: Int = 2, maxShare: Float = 0.9f) {
            val ids = items.map { it.id }.distinct()
            if (ids.size < min || ids.size >= lib.size || ids.size > lib.size * maxShare) return
            cands += Group(name, note, ids, kind) to prio
        }

        // ---- Прогрес ----
        add("reading", 0, L.s(R.string.sc_reading_now), L.s(R.string.sc_reading_now_note),
            lib.filter { it.started && it.unread > 0 && now - it.lastRead < 30L * 86_400_000 }.sortedByDescending { it.lastRead })
        add("almost", 1, L.s(R.string.sc_almost_done), L.s(R.string.sc_almost_done_note),
            lib.filter { it.unread > 0 && it.chapters.isNotEmpty() && it.progress >= 0.8f }.sortedByDescending { it.progress })
        // Найбільше часу за читанням (зі статистики манги)
        val time = Graph.mangaSessions.sessions.value.groupBy { it.bookId }.mapValues { (_, s) -> s.sumOf { it.activeMs } }
        add("favorite", 2, L.s(R.string.sc_favorites), L.s(R.string.sc_favorites_note),
            lib.filter { (time[it.id] ?: 0L) > 10 * 60_000L }.sortedByDescending { time[it.id] ?: 0L }.take(8), min = 3)

        // ---- Жанри й формати ----
        val genresOf = lib.associate { m ->
            m.id to m.genres.flatMap { it.split(',', '/', ';') }.mapNotNull { t ->
                if (canonical(t, FORMATS) != null) return@mapNotNull null
                canonical(t, GENRES)?.key ?: if (isNoise(t)) null else "raw:" + norm(t)
            }.toSet()
        }
        fun label(key: String): String =
            GENRES.firstOrNull { it.key == key }?.labels?.get(li)
                ?: key.removePrefix("raw:").replaceFirstChar { it.titlecase(L.locale) }

        val byGenre = genresOf.flatMap { (id, gs) -> gs.map { it to id } }.groupBy({ it.first }, { it.second })
        // Відомі жанри — вище за довільні теги джерел; спершу ті, що виділяють помітну частину полиці
        byGenre.entries.sortedWith(compareBy<Map.Entry<String, List<String>>>({ it.key.startsWith("raw:") }, { -it.value.size }))
            .take(14).forEachIndexed { i, (g, ids) ->
                val items = lib.filter { it.id in ids }.sortedByDescending { maxOf(it.lastRead, it.added) }
                val raw = g.startsWith("raw:")
                add("genre", (if (raw) 25 else 10) + i, label(g), L.s(R.string.sc_genre_note, label(g)), items, min = 3, maxShare = if (raw) 0.4f else 0.5f)
            }
        // Поєднання двох жанрів — "фентезі й бойові мистецтва"
        val pairs = HashMap<Pair<String, String>, MutableList<String>>()
        genresOf.forEach { (id, gs) ->
            val known = gs.filterNot { it.startsWith("raw:") }.sorted()
            for (a in known.indices) for (b in a + 1 until known.size) pairs.getOrPut(known[a] to known[b]) { mutableListOf() } += id
        }
        pairs.entries.filter { it.value.size >= 3 && it.value.size <= lib.size / 2 }.sortedByDescending { it.value.size }.take(4).forEachIndexed { i, (p, ids) ->
            val a = label(p.first)
            val b = label(p.second).lowercase(L.locale)
            add("pair", 20 + i, L.s(R.string.sc_genre_pair, a, b), L.s(R.string.sc_genre_pair_note, label(p.first), label(p.second)),
                lib.filter { it.id in ids }, min = 3, maxShare = 0.5f)
        }
        // Формат: манга / манхва / маньхуа
        FORMATS.forEach { f ->
            val items = lib.filter { m -> m.genres.flatMap { it.split(',', '/') }.any { canonical(it, listOf(f)) != null } }
            add("format", 30, f.labels[li], L.s(R.string.sc_format_note, f.labels[li]), items, min = 3)
        }

        // ---- Автори ----
        val byAuthor = lib.flatMap { m ->
            (m.author.orEmpty().split(',', ';', '&') + m.artist.orEmpty().split(',', ';', '&'))
                .map { it.trim() }.filter { it.length > 1 }.distinct().map { it to m }
        }.groupBy({ it.first.lowercase() }, { it })
        byAuthor.values.filter { it.size >= 2 }.sortedByDescending { it.size }.take(3).forEach { list ->
            val name = list.first().first
            add("author", 40, L.s(R.string.sc_author, name), L.s(R.string.sc_author_note, name), list.map { it.second })
        }

        // ---- Довжина й статус ----
        add("short", 50, L.s(R.string.sc_short), L.s(R.string.sc_short_note),
            lib.filter { it.chapters.size in 1..40 && it.unread > 0 }, min = 3)
        add("long", 51, L.s(R.string.sc_long), L.s(R.string.sc_long_note), lib.filter { it.chapters.size > 200 }, min = 3)
        add("completed", 52, L.s(R.string.sc_completed), L.s(R.string.sc_completed_note),
            lib.filter { (it.status == SManga.COMPLETED || it.status == SManga.PUBLISHING_FINISHED) && it.unread > 0 }, min = 3)

        // ---- Джерела й мови ----
        val bySource = lib.groupBy { it.sourceId }
        if (bySource.size > 1) {
            bySource.entries.filter { it.value.size >= 3 }.sortedByDescending { it.value.size }.take(3).forEach { (id, items) ->
                val name = Extensions.source(id)?.name ?: Extensions.extensionOf(id)?.name ?: return@forEach
                add("source", 60, L.s(R.string.sc_source, name), L.s(R.string.sc_source_note, name), items, min = 3)
            }
        }
        val byLang = lib.groupBy { Extensions.source(it.sourceId)?.lang }.filterKeys { !it.isNullOrBlank() && it != "all" }
        if (byLang.size > 1) {
            byLang.entries.filter { it.value.size >= 2 }.forEach { (lang, items) ->
                add("lang", 61, langName(lang!!), L.s(R.string.sc_lang_note, langName(lang)), items)
            }
        }

        // ---- Решта прогресу ----
        add("notstarted", 70, L.s(R.string.sc_not_started), L.s(R.string.sc_not_started_note),
            lib.filter { !it.started }.sortedByDescending { it.added })
        add("paused", 71, L.s(R.string.sc_paused), L.s(R.string.sc_paused_note),
            lib.filter { it.started && it.unread > 0 && it.lastRead > 0 && now - it.lastRead > 60L * 86_400_000 })
        add("finished", 72, L.s(R.string.sc_finished), L.s(R.string.sc_finished_note),
            lib.filter { it.chapters.isNotEmpty() && it.unread == 0 })

        // Відбір: різноманітно (не самі жанри), без майже однакових збірок, не більше 14
        val caps = mapOf("genre" to 5, "pair" to 2, "author" to 2, "source" to 2, "lang" to 2, "format" to 2)
        val used = HashMap<String, Int>()
        val chosen = ArrayList<Group>()
        for ((g, _) in cands.sortedBy { it.second }) {
            if (chosen.size >= 14) break
            if ((used[g.kind] ?: 0) >= (caps[g.kind] ?: 99)) continue
            val set = g.ids.toSet()
            val dup = chosen.any { c ->
                val inter = c.ids.count { it in set }
                inter.toFloat() / (c.ids.size + set.size - inter) >= 0.75f
            }
            if (!dup) {
                chosen += g
                used[g.kind] = (used[g.kind] ?: 0) + 1
            }
        }
        return chosen
    }

    /** Перебудовує автоматичні збірки. Повертає їхню кількість. */
    fun rebuild(): Int {
        val groups = build(MangaGraph.library.entries.value.values.toList())
        Graph.mangaLists.replaceAuto(groups.map { it.name to (it.note to it.ids) })
        return groups.size
    }
}

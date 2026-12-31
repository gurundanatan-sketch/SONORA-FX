package id.natarastudio.sonorafx.data

/** Pencarian toleran salah ketik + sinonim Indonesia/Inggris, serta filter dan urutan. */
object Search {
    private val synonymGroups = listOf(
        "ledakan boom explosion dentum meledak", "pintu door gerbang", "besi logam metal", "tertutup banting slam tutup",
        "notifikasi notif notification bel bell ting", "lucu comedy komedi kocak funny", "angin wind", "malam night",
        "cepat fast kilat quick", "sinematik cinematic trailer film", "hujan rain gerimis", "laut ombak sea ocean wave pantai",
        "petir guntur thunder", "api fire unggun", "burung bird kicau", "kucing cat meong", "anjing dog gonggong",
        "tepuk applause clap sorak", "langkah footstep jalan", "mobil car kendaraan motor vehicle mesin engine",
        "tembak laser shot senjata", "pedang sword", "klik click tombol button tap", "seram horor horror hantu mencekam scary",
        "transisi transition", "hantam impact pukul hit benturan", "jantung heartbeat degup", "gagal error salah wrong fail",
        "berhasil success menang win", "musik music stinger jingle intro", "air water tetes", "kaget jumpscare",
    ).map { it.split(" ") }

    private val stopWords = setOf("suara", "bunyi", "efek", "sound", "effect", "sfx", "yang", "di", "dan", "the", "a")

    fun tokens(q: String): List<String> =
        q.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() && it !in stopWords }

    fun distance(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1); cur[0] = i
            for (j in 1..b.length) {
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            }
            prev = cur
        }
        return prev[b.length]
    }

    private fun wordScore(q: String, word: String): Int = when {
        word == q -> 10
        word.startsWith(q) && q.length >= 2 -> 7
        q.length >= 4 && word.contains(q) -> 5
        q.length >= 4 && distance(q, word) <= if (q.length >= 7) 2 else 1 -> 4
        else -> 0
    }

    fun score(query: List<String>, s: Sound, categoryName: String): Int {
        if (query.isEmpty()) return 1
        val title = tokens(s.title + " " + s.titleEn)
        val other = s.tags.flatMap { tokens(it) } + tokens(categoryName + " " + s.mood + " " + s.intensity + " " + s.categoryId)
        var total = 0
        var matched = 0
        for (q in query) {
            val variants = listOf(q) + synonymGroups.filter { g -> g.any { wordScore(q, it) >= 4 } }.flatten()
            var best = 0
            for (v in variants) {
                val penalty = if (v == q) 0 else 2
                for (w in title) best = maxOf(best, wordScore(v, w) * 2 - penalty)
                for (w in other) best = maxOf(best, wordScore(v, w) - penalty)
            }
            if (best > 0) matched++
            total += best
        }
        // Minimal setengah kata harus cocok.
        return if (matched * 2 >= query.size) total * matched else 0
    }

    enum class Sort { RELEVAN, POPULER, TERBARU, DURASI, JUDUL }
    enum class Length { SEMUA, PENDEK, SEDANG, PANJANG }

    data class Filter(
        val query: String = "", val category: String? = null, val format: String? = null,
        val mood: String? = null, val intensity: String? = null, val license: String? = null,
        val length: Length = Length.SEMUA, val sort: Sort = Sort.RELEVAN,
    )

    fun run(catalog: Catalog, f: Filter): List<Sound> {
        val q = tokens(f.query)
        val scored = catalog.sounds.filter { s ->
            (f.category == null || s.categoryId == f.category) &&
                (f.format == null || s.format == f.format) &&
                (f.mood == null || s.mood == f.mood) &&
                (f.intensity == null || s.intensity == f.intensity) &&
                (f.license == null || s.licenseId == f.license) &&
                when (f.length) {
                    Length.SEMUA -> true
                    Length.PENDEK -> s.duration < 1.0
                    Length.SEDANG -> s.duration >= 1.0 && s.duration <= 3.0
                    Length.PANJANG -> s.duration > 3.0
                }
        }.map { it to score(q, it, catalog.category(it.categoryId)?.name.orEmpty()) }.filter { it.second > 0 }
        return when (f.sort) {
            Sort.RELEVAN -> scored.sortedWith(compareByDescending<Pair<Sound, Int>> { it.second }.thenByDescending { it.first.popularity })
            Sort.POPULER -> scored.sortedByDescending { it.first.popularity }
            Sort.TERBARU -> scored.sortedByDescending { it.first.createdAt }
            Sort.DURASI -> scored.sortedBy { it.first.duration }
            Sort.JUDUL -> scored.sortedBy { it.first.title }
        }.map { it.first }
    }

    fun similar(catalog: Catalog, s: Sound, limit: Int = 5): List<Sound> =
        catalog.sounds.filter { it.id != s.id }
            .map { o -> o to ((if (o.categoryId == s.categoryId) 4 else 0) + o.tags.count { it in s.tags } * 2 + if (o.mood == s.mood) 1 else 0) }
            .filter { it.second > 0 }.sortedByDescending { it.second }.take(limit).map { it.first }
}

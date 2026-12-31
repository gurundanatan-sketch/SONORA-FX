package id.natarastudio.sonorafx.data

import org.junit.Assert.*
import org.junit.Test

class SearchTest {
    private fun sound(id: String, title: String, tags: List<String>) = Sound(
        id, title, "", "", "other", tags, "netral", "sedang", 1.0, "OGG", 1, 32000, "a", "",
        "x", "cc0", "2026-01-01", 1, false, true, emptyList(),
    )
    private val catalog = Catalog(sounds = listOf(
        sound("1", "Pintu Besi Tertutup", listOf("door", "metal")),
        sound("2", "Ledakan Sinematik", listOf("boom")),
        sound("3", "Angin Malam", listOf("wind")),
    ))
    private fun find(q: String) = Search.run(catalog, Search.Filter(q)).map { it.id }

    @Test fun exact() = assertEquals("1", find("suara pintu besi tertutup").first())
    @Test fun typo() = assertEquals("2", find("ledkan").first())
    @Test fun synonymEnglish() = assertEquals("3", find("night wind").first())
    @Test fun noMatch() = assertTrue(find("zzzzqqq").isEmpty())
    @Test fun versionFromTag() = assertEquals(12, Updates.codeFromTag("v1.0.12"))
}

package id.natarastudio.sonorafx.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import id.natarastudio.sonorafx.AppViewModel
import id.natarastudio.sonorafx.data.Search
import id.natarastudio.sonorafx.design.*

@Composable
fun ExploreScreen(vm: AppViewModel, nav: NavHostController, initialCategory: String?) {
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val english = LocalEnglish.current

    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf(initialCategory) }
    var format by rememberSaveable { mutableStateOf<String?>(null) }
    var mood by rememberSaveable { mutableStateOf<String?>(null) }
    var intensity by rememberSaveable { mutableStateOf<String?>(null) }
    var license by rememberSaveable { mutableStateOf<String?>(null) }
    var length by rememberSaveable { mutableStateOf(Search.Length.SEMUA) }
    var sort by rememberSaveable { mutableStateOf(Search.Sort.RELEVAN) }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    var selecting by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf(listOf<String>()) }

    val results = remember(catalog, query, category, format, mood, intensity, license, length, sort) {
        Search.run(catalog, Search.Filter(query, category, format, mood, intensity, license, length, sort))
    }
    val all = tr("Semua", "All")
    val lCategory = tr("Kategori", "Category")
    val lMood = tr("Suasana", "Mood")
    val lIntensity = tr("Intensitas", "Intensity")
    val lLicense = tr("Lisensi", "License")
    val lLength = tr("Durasi", "Duration")
    val lSort = tr("Urutkan", "Sort by")

    Page(tr("Jelajahi", "Explore")) {
        item {
            OutlinedTextField(
                query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(tr("Cari suara untuk kontenmu…", "Search sounds…")) },
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(showFilters, { showFilters = !showFilters }, { Text(tr("Filter", "Filters")) })
                FilterChip(settings.grid, { vm.save(settings.copy(grid = !settings.grid)) }, { Text(tr("Grid", "Grid")) })
                FilterChip(selecting, { selecting = !selecting; selected = emptyList() }, { Text(tr("Pilih banyak", "Multi-select")) })
            }
        }
        if (showFilters) item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Picker(lCategory, category, listOf<String?>(null) + catalog.categories.map { it.id },
                    { id -> catalog.categories.firstOrNull { it.id == id }?.let { if (english) it.nameEn else it.name } ?: all }, { category = it })
                Picker("Format", format, listOf(null, "WAV", "MP3", "OGG"), { it ?: all }, { format = it })
                Picker(lMood, mood, listOf<String?>(null) + catalog.sounds.map { it.mood }.distinct().sorted(), { it ?: all }, { mood = it })
                Picker(lIntensity, intensity, listOf(null, "ringan", "sedang", "kuat"), { it ?: all }, { intensity = it })
                Picker(lLicense, license, listOf<String?>(null) + catalog.licenses.map { it.id },
                    { id -> catalog.license(id.orEmpty())?.name ?: all }, { license = it })
                Picker(lLength, length, Search.Length.entries.toList(), {
                    when (it) {
                        Search.Length.SEMUA -> all
                        Search.Length.PENDEK -> if (english) "Under 1 second" else "Di bawah 1 detik"
                        Search.Length.SEDANG -> if (english) "1 to 3 seconds" else "1 sampai 3 detik"
                        Search.Length.PANJANG -> if (english) "Over 3 seconds" else "Di atas 3 detik"
                    }
                }, { length = it })
                Picker(lSort, sort, Search.Sort.entries.toList(), { it.name.lowercase().replaceFirstChar(Char::uppercase) }, { sort = it })
                LineButton(tr("Hapus semua filter", "Clear filters"), {
                    category = null; format = null; mood = null; intensity = null; license = null
                    length = Search.Length.SEMUA; sort = Search.Sort.RELEVAN; query = ""
                })
            }
        }
        item { Note(tr("${results.size} hasil", "${results.size} results")) }
        if (selecting) item {
            val chosen = results.filter { it.id in selected }
            BigButton(
                tr("Unduh ${chosen.size} file (${size(chosen.sumOf { it.fileSize })})", "Download ${chosen.size} files (${size(chosen.sumOf { it.fileSize })})"),
                { vm.download(chosen); selecting = false; selected = emptyList() }, enabled = chosen.isNotEmpty(),
            )
        }
        if (results.isEmpty()) item { Note(tr("Tidak ada yang cocok. Coba kata lain atau hapus filter.", "No match. Try other words or clear filters.")) }
        if (selecting) {
            items(results, key = { it.id }) { s ->
                val on = s.id in selected
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp)
                        .toggleable(on, role = Role.Checkbox) { selected = if (it) selected + s.id else selected - s.id },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(on, null)
                    Spacer(Modifier.width(12.dp))
                    Text("${s.title} (${size(s.fileSize)})")
                }
            }
        } else if (settings.grid) {
            items(results.chunked(2), key = { it.first().id }) { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { Box(Modifier.weight(1f)) { SoundCard(vm, nav, it) } }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        } else {
            items(results, key = { it.id }) { SoundCard(vm, nav, it) }
        }
    }
}

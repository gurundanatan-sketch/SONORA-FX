package id.natarastudio.sonorafx.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import id.natarastudio.sonorafx.AppViewModel
import id.natarastudio.sonorafx.design.*

@Composable
fun HomeScreen(vm: AppViewModel, nav: NavHostController) {
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val offline by vm.offline.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val english = LocalEnglish.current

    val trending = catalog.sounds.sortedByDescending { it.popularity }.take(5)
    val picks = catalog.sounds.filter { it.editorPick }.take(4)
    val newest = catalog.sounds.sortedByDescending { it.createdAt }.take(5)
    val liked = catalog.sounds.filter { it.id in favorites }
    val recommended = catalog.sounds
        .filter { s -> s.id !in favorites && liked.any { it.categoryId == s.categoryId } }
        .sortedByDescending { it.popularity }.take(4)

    val lTrending = tr("Trending", "Trending Sounds")
    val lPicks = tr("Pilihan Editor", "Editor's Picks")
    val lNew = tr("Terbaru", "Newest")
    val lFor = tr("Rekomendasi untukmu", "Recommended for you")

    Page(
        "SONORA FX",
        actions = {
            ActionIcon(Icons.Default.Notifications, tr("Notifikasi", "Notifications"), { nav.navigate("notifications") })
            ActionIcon(Icons.Default.AccountCircle, tr("Profil", "Profile"), { nav.navigate("profile") })
        },
    ) {
        item {
            OutlinedButton(onClick = { nav.navigate("explore") }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Icon(Icons.Default.Search, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(tr("Cari suara untuk kontenmu…", "Search sounds for your content…"), Modifier.weight(1f))
            }
        }
        item {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Text(
                    catalog.banner.ifBlank { tr("Ribuan suara. Satu tempat. Tanpa batas kreativitas.", "Countless sounds. One place. Endless creativity.") },
                    Modifier.padding(20.dp), style = MaterialTheme.typography.titleMedium,
                )
            }
        }
        if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (offline) item {
            Note(tr("Sedang offline. Suara bawaan tetap bisa dipakai.", "Offline. Built-in sounds still work."))
            LineButton(tr("Coba lagi", "Retry"), { vm.refresh() })
        }
        if (!loading && catalog.sounds.isEmpty()) item { Note(tr("Katalog kosong.", "Catalog is empty.")) }
        item { Heading(lTrending) }
        items(trending, key = { "t" + it.id }) { SoundCard(vm, nav, it) }
        item { LineButton(tr("Lihat semua suara", "See all sounds"), { nav.navigate("explore") }) }
        item {
            Heading(tr("Jelajahi Kategori", "Browse Categories"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                catalog.categories.take(8).forEach { c ->
                    AssistChip(onClick = { nav.navigate("explore/${c.id}") }, label = { Text(if (english) c.nameEn else c.name) })
                }
            }
            LineButton(tr("Semua kategori", "All categories"), { nav.navigate("categories") })
        }
        if (recommended.isNotEmpty()) {
            item { Heading(lFor) }
            items(recommended, key = { "r" + it.id }) { SoundCard(vm, nav, it) }
        }
        item { Heading(lPicks) }
        items(picks, key = { "p" + it.id }) { SoundCard(vm, nav, it) }
        item { Heading(lNew) }
        items(newest, key = { "n" + it.id }) { SoundCard(vm, nav, it) }
    }
}

@Composable
fun CategoriesScreen(vm: AppViewModel, nav: NavHostController) {
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    val english = LocalEnglish.current
    val unit = tr("suara", "sounds")
    Page(tr("Kategori", "Categories"), nav) {
        items(catalog.categories, key = { it.id }) { c ->
            val count = catalog.sounds.count { it.categoryId == c.id }
            LineButton("${if (english) c.nameEn else c.name} ($count $unit)", { nav.navigate("explore/${c.id}") })
        }
    }
}

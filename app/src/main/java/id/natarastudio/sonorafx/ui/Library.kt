package id.natarastudio.sonorafx.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import id.natarastudio.sonorafx.AppViewModel
import id.natarastudio.sonorafx.data.SoundCollection
import id.natarastudio.sonorafx.design.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun date(at: Long): String = SimpleDateFormat("d MMM yyyy HH:mm", Locale("id")).format(Date(at))

@Composable
fun LibraryScreen(vm: AppViewModel, nav: NavHostController, startTab: Int) {
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val collections by vm.collections.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val downloads by vm.downloads.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(startTab) }
    var open by rememberSaveable { mutableStateOf<Long?>(null) }
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<SoundCollection?>(null) }
    var deleting by remember { mutableStateOf<SoundCollection?>(null) }
    val tabs = listOf(tr("Favorit", "Favorites"), tr("Koleksi", "Collections"), tr("Riwayat", "History"), tr("Unduhan", "Downloads"))
    val current = collections.firstOrNull { it.id == open }
    val lListen = tr("Didengar", "Listened")
    val lDownload = tr("Diunduh", "Downloaded")
    val lNoFav = tr("Belum ada favorit.", "No favorites yet.")
    val lNoCol = tr("Belum ada koleksi. Contoh: Intro YouTube, Horror, Transisi, Podcast, Gaming.", "No collections yet.")
    val lNoHist = tr("Riwayat kosong.", "History is empty.")
    val lNoDown = tr("Belum ada unduhan.", "No downloads yet.")

    Page(tr("Koleksi Saya", "My Library")) {
        item {
            ScrollableTabRow(selectedTabIndex = tab, edgePadding = 0.dp) {
                tabs.forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tab = i; open = null }, text = { Text(t) }) }
            }
        }
        when (tab) {
            0 -> {
                val list = favorites.mapNotNull { catalog.sound(it) }
                if (list.isEmpty()) item { Note(lNoFav) }
                items(list, key = { it.id }) { SoundCard(vm, nav, it) }
            }
            1 -> if (current == null) {
                item { BigButton(tr("Koleksi baru", "New collection"), { creating = true }) }
                if (collections.isEmpty()) item { Note(lNoCol) }
                items(collections, key = { it.id }) { c ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(8.dp)) {
                            LineButton("${c.name} (${c.ids.size})", { open = c.id })
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ActionIcon(Icons.Default.Edit, tr("Ganti nama ${c.name}", "Rename ${c.name}"), { renaming = c })
                                ActionIcon(Icons.Default.ArrowUpward, tr("Naikkan ${c.name}", "Move ${c.name} up"), { vm.moveCollection(c, -1) })
                                ActionIcon(Icons.Default.ArrowDownward, tr("Turunkan ${c.name}", "Move ${c.name} down"), { vm.moveCollection(c, 1) })
                                ActionIcon(Icons.Default.Delete, tr("Hapus ${c.name}", "Delete ${c.name}"), { deleting = c })
                            }
                        }
                    }
                }
            } else {
                val list = current.ids.mapNotNull { catalog.sound(it) }
                item {
                    Heading(current.name)
                    LineButton(tr("Kembali ke daftar koleksi", "Back to collections"), { open = null })
                    if (list.isNotEmpty()) BigButton(tr("Unduh semua (${size(list.sumOf { it.fileSize })})", "Download all (${size(list.sumOf { it.fileSize })})"), { vm.download(list) })
                }
                items(list, key = { it.id }) { s ->
                    SoundCard(vm, nav, s) {
                        ActionIcon(Icons.Default.RemoveCircle, tr("Keluarkan ${s.title} dari koleksi", "Remove ${s.title} from collection"), {
                            vm.saveCollection(current.copy(soundIds = (current.ids - s.id).joinToString(",")))
                        })
                    }
                }
            }
            2 -> {
                if (history.isEmpty()) item { Note(lNoHist) }
                else item { LineButton(tr("Hapus riwayat", "Clear history"), { vm.clearHistory() }) }
                items(history, key = { it.id }) { h ->
                    catalog.sound(h.soundId)?.let { s ->
                        SoundCard(vm, nav, s)
                        Note("${if (h.type == "download") lDownload else lListen}: ${date(h.at)}")
                    }
                }
            }
            else -> {
                item {
                    val done = downloads.filter { it.status == "DONE" }
                    Note(tr("${done.size} file offline, total ${size(done.sumOf { it.bytes })}", "${done.size} offline files, ${size(done.sumOf { it.bytes })} total"))
                }
                if (downloads.isEmpty()) item { Note(lNoDown) }
                items(downloads, key = { it.soundId }) { d ->
                    val s = catalog.sound(d.soundId)
                    val name = s?.title ?: d.soundId
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(name, style = MaterialTheme.typography.titleMedium)
                            val status = when (d.status) {
                                "DONE" -> tr("Selesai", "Done")
                                "QUEUED" -> tr("Menunggu", "Queued")
                                "DOWNLOADING" -> tr("Mengunduh ${d.progress}%", "Downloading ${d.progress}%")
                                else -> tr("Gagal: ${d.error}", "Failed: ${d.error}")
                            }
                            Text("$status · ${size(d.bytes)}")
                            Row {
                                if (s != null) {
                                    ActionIcon(Icons.Default.PlayArrow, tr("Putar $name", "Play $name"), { vm.play(s) })
                                    if (d.status == "DONE") ActionIcon(Icons.Default.Share, tr("Bagikan $name", "Share $name"), { vm.shareFile(s) })
                                    ActionIcon(Icons.Default.Refresh, tr("Unduh ulang $name", "Download $name again"), { vm.download(listOf(s)) })
                                }
                                ActionIcon(Icons.Default.Delete, tr("Hapus unduhan $name", "Delete download $name"), { vm.removeDownload(d.soundId) })
                            }
                        }
                    }
                }
            }
        }
    }

    if (creating) NameDialog(tr("Koleksi baru", "New collection"), "", { creating = false }) { vm.newCollection(it) }
    renaming?.let { c -> NameDialog(tr("Ganti nama", "Rename"), c.name, { renaming = null }) { vm.saveCollection(c.copy(name = it)) } }
    deleting?.let { c -> Confirm(tr("Hapus koleksi ${c.name}?", "Delete ${c.name}?"), { deleting = null }) { vm.deleteCollection(c) } }
}

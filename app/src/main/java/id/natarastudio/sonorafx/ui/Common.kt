package id.natarastudio.sonorafx.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import id.natarastudio.sonorafx.AppViewModel
import id.natarastudio.sonorafx.data.Sound
import id.natarastudio.sonorafx.design.*

/** Kerangka layar: judul (heading), tombol kembali opsional, lalu daftar yang bisa digulir. */
@Composable
fun Page(title: String, nav: NavHostController? = null, actions: @Composable RowScope.() -> Unit = {}, content: LazyListScope.() -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (nav != null) ActionIcon(Icons.AutoMirrored.Filled.ArrowBack, tr("Kembali", "Back"), { nav.popBackStack() })
            Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f).padding(8.dp).semantics { heading() })
            actions()
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

fun size(bytes: Long): String = if (bytes < 1024 * 1024) "${(bytes + 1023) / 1024} KB" else "%.1f MB".format(bytes / 1048576.0)

fun seconds(d: Double): String = if (d < 60) "%.1f".format(d) else time((d * 1000).toLong())

@Composable
fun SoundCard(vm: AppViewModel, nav: NavHostController, s: Sound, extra: @Composable () -> Unit = {}) {
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val downloads by vm.downloads.collectAsStateWithLifecycle()
    val state by vm.player.state.collectAsStateWithLifecycle()
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    val english = LocalEnglish.current
    val playing = state.id == s.id && state.playing
    val favorite = s.id in favorites
    val download = downloads.firstOrNull { it.soundId == s.id }
    val category = catalog.category(s.categoryId)?.let { if (english) it.nameEn else it.name }.orEmpty()
    val license = catalog.license(s.licenseId)?.name.orEmpty()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(8.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable(onClickLabel = tr("buka detail", "open details")) { nav.navigate("detail/${s.id}") }.padding(8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(s.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "$category · ${seconds(s.duration)} ${tr("detik", "sec")} · ${s.format} · $license",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                ActionIcon(
                    if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                    if (playing) tr("Jeda ${s.title}", "Pause ${s.title}") else tr("Putar ${s.title}", "Play ${s.title}"),
                    { vm.play(s) },
                )
                ActionIcon(
                    if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    if (favorite) tr("Hapus ${s.title} dari favorit", "Remove ${s.title} from favorites")
                    else tr("Tambah ${s.title} ke favorit", "Add ${s.title} to favorites"),
                    { vm.toggleFavorite(s) },
                )
                when (download?.status) {
                    "DONE" -> ActionIcon(Icons.Default.DownloadDone, tr("${s.title} sudah diunduh. Bagikan file", "${s.title} downloaded. Share file"), { vm.shareFile(s) })
                    "QUEUED", "DOWNLOADING" -> Text(tr("Mengunduh ${download.progress}%", "Downloading ${download.progress}%"), Modifier.padding(8.dp))
                    else -> ActionIcon(Icons.Default.Download, tr("Unduh ${s.title}, ${size(s.fileSize)}", "Download ${s.title}, ${size(s.fileSize)}"), { vm.download(listOf(s)) })
                }
                Spacer(Modifier.weight(1f))
                extra()
            }
        }
    }
}

@Composable
fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(name, { name = it.take(60) }, label = { Text(tr("Nama", "Name")) }, singleLine = true) },
        confirmButton = { TextButton(onClick = { onSave(name.trim()); onDismiss() }, enabled = name.isNotBlank()) { Text(tr("Simpan", "Save")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Batal", "Cancel")) } },
    )
}

@Composable
fun Confirm(text: String, onDismiss: () -> Unit, onYes: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onYes(); onDismiss() }) { Text(tr("Ya", "Yes")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Tidak", "No")) } },
    )
}

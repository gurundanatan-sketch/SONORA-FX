package id.natarastudio.sonorafx.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import id.natarastudio.sonorafx.AppViewModel
import id.natarastudio.sonorafx.data.Search
import id.natarastudio.sonorafx.design.*

@Composable
fun DetailScreen(vm: AppViewModel, nav: NavHostController, id: String) {
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    val state by vm.player.state.collectAsStateWithLifecycle()
    val downloads by vm.downloads.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val collections by vm.collections.collectAsStateWithLifecycle()
    val english = LocalEnglish.current
    val s = catalog.sound(id)
    var askLicense by remember { mutableStateOf(false) }
    var choose by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }

    if (s == null) {
        Page(tr("Detail", "Details"), nav) { item { Note(tr("Suara tidak ditemukan.", "Sound not found.")) } }
        return
    }
    val license = catalog.license(s.licenseId)
    val download = downloads.firstOrNull { it.soundId == s.id }
    val playing = state.id == s.id && state.playing
    val progress = if (state.id == s.id && state.durationMs > 0) state.positionMs.toFloat() / state.durationMs else 0f
    val similar = Search.similar(catalog, s)
    val lSimilar = tr("Suara serupa", "Similar sounds")

    Page(s.title, nav) {
        item { Note(tr("Kreator: ${s.creator}", "Creator: ${s.creator}")) }
        item { Waveform(s.peaks, progress) }
        item {
            BigButton(
                if (playing) tr("Jeda pratinjau", "Pause preview") else tr("Putar pratinjau", "Play preview"),
                { vm.play(s) },
            )
        }
        if (state.id == s.id && state.error.isNotEmpty()) item { Note(tr("Gagal memutar. Periksa internet.", "Playback failed. Check your connection.")) }
        item {
            Heading(tr("Informasi", "Information"))
            val category = catalog.category(s.categoryId)?.let { if (english) it.nameEn else it.name }.orEmpty()
            listOf(
                tr("Kategori", "Category") to category,
                tr("Durasi", "Duration") to "${seconds(s.duration)} ${tr("detik", "seconds")}",
                "Format" to s.format,
                tr("Ukuran", "Size") to size(s.fileSize),
                "Sample rate" to if (s.sampleRate > 0) "${s.sampleRate} Hz" else "-",
                tr("Suasana", "Mood") to s.mood,
                "Tag" to s.tags.joinToString(", "),
                tr("Tanggal unggah", "Uploaded") to s.createdAt.take(10),
            ).forEach { (k, v) -> Text("$k: $v", Modifier.padding(vertical = 2.dp)) }
            Note(s.description)
        }
        if (license != null) item {
            Heading(tr("Lisensi: ${license.name}", "License: ${license.name}"))
            Text(license.permissions)
            Text(license.restrictions)
            Text(
                tr("Komersial: ${if (license.commercialUse) "boleh" else "tidak boleh"}. ", "Commercial use: ${if (license.commercialUse) "allowed" else "not allowed"}. ") +
                    tr("Atribusi: ${if (license.attributionRequired) "wajib" else "tidak wajib"}. Versi ${license.version}.", "Attribution: ${if (license.attributionRequired) "required" else "not required"}. Version ${license.version}."),
            )
        }
        item {
            when (download?.status) {
                "DONE" -> {
                    Note(tr("Sudah diunduh. Bisa dipakai offline.", "Downloaded. Available offline."))
                    BigButton(tr("Bagikan atau kirim file", "Share file"), { vm.shareFile(s) })
                }
                "QUEUED", "DOWNLOADING" -> {
                    LinearProgressIndicator(progress = { download.progress / 100f }, modifier = Modifier.fillMaxWidth())
                    LineButton(tr("Batalkan unduhan", "Cancel download"), { vm.removeDownload(s.id) })
                }
                else -> {
                    if (download?.status == "FAILED") Note(tr("Unduhan gagal: ${download.error}", "Download failed: ${download.error}"))
                    BigButton(tr("Unduh (${size(s.fileSize)})", "Download (${size(s.fileSize)})"), { askLicense = true })
                }
            }
        }
        item {
            LineButton(
                if (s.id in favorites) tr("Hapus dari favorit", "Remove from favorites") else tr("Tambah ke favorit", "Add to favorites"),
                { vm.toggleFavorite(s) },
            )
            LineButton(tr("Simpan ke koleksi", "Save to collection"), { choose = true })
            LineButton(tr("Tambah ke papan suara", "Add to soundboard"), { vm.addPad("Papan 1", s) })
            LineButton(tr("Bagikan tautan", "Share link"), {
                vm.shareText("${s.title} di SONORA FX" + if (s.url.isNotEmpty()) "\n${s.url}" else "\nhttps://github.com/gurundanatan-sketch/SONORA-FX/releases/latest")
            })
            LineButton(tr("Laporkan pelanggaran hak cipta", "Report copyright issue"), { reporting = true })
        }
        if (similar.isNotEmpty()) {
            item { Heading(lSimilar) }
            items(similar, key = { it.id }) { SoundCard(vm, nav, it) }
        }
    }

    if (askLicense) Confirm(
        tr(
            "Lisensi ${license?.name.orEmpty()}. ${license?.permissions.orEmpty()} ${license?.restrictions.orEmpty()} Unduh sekarang?",
            "License ${license?.name.orEmpty()}. ${license?.permissions.orEmpty()} ${license?.restrictions.orEmpty()} Download now?",
        ),
        { askLicense = false },
    ) { vm.download(listOf(s)) }

    if (choose) AlertDialog(
        onDismissRequest = { choose = false },
        title = { Text(tr("Pilih koleksi", "Choose collection")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                collections.forEach { c -> LineButton(c.name, { vm.addToCollection(c, s); choose = false }) }
                BigButton(tr("Koleksi baru", "New collection"), { choose = false; naming = true })
            }
        },
        confirmButton = { TextButton(onClick = { choose = false }) { Text(tr("Tutup", "Close")) } },
    )
    if (naming) NameDialog(tr("Koleksi baru", "New collection"), "", { naming = false }) { vm.newCollection(it, s.id) }

    if (reporting) {
        var reason by remember { mutableStateOf("Hak cipta") }
        var details by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reporting = false },
            title = { Text(tr("Laporkan", "Report")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Picker(tr("Alasan", "Reason"), reason, listOf("Hak cipta", "Konten berbahaya", "Kualitas buruk", "Lainnya"), { it }, { reason = it })
                    OutlinedTextField(details, { details = it.take(1000) }, label = { Text(tr("Penjelasan", "Details")) })
                }
            },
            confirmButton = { TextButton(onClick = { vm.report(s, reason, details); reporting = false }) { Text(tr("Kirim", "Send")) } },
            dismissButton = { TextButton(onClick = { reporting = false }) { Text(tr("Batal", "Cancel")) } },
        )
    }
}

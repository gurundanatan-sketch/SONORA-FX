package id.natarastudio.sonorafx.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import id.natarastudio.sonorafx.AppViewModel
import id.natarastudio.sonorafx.data.Search
import id.natarastudio.sonorafx.design.*

@Composable
fun StudioScreen(vm: AppViewModel, nav: NavHostController) {
    val pads by vm.pads.collectAsStateWithLifecycle()
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    var board by rememberSaveable { mutableStateOf("Papan 1") }
    var extra by rememberSaveable { mutableStateOf(listOf<String>()) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    val boards = (listOf("Papan 1") + pads.map { it.board } + extra).distinct()
    val list = pads.filter { it.board == board }
    val lBoard = tr("Papan", "Board")

    Page(tr("Studio Papan Suara", "Soundboard Studio")) {
        item { Picker(lBoard, board, boards, { it }, { board = it }) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { adding = true }, Modifier.weight(1f)) { Text(tr("Tambah suara", "Add sound")) }
                OutlinedButton(onClick = { naming = true }, Modifier.weight(1f)) { Text(tr("Papan baru", "New board")) }
            }
            if (list.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.playSequence(list) }, Modifier.weight(1f)) { Text(tr("Putar berurutan", "Play in order")) }
                    OutlinedButton(onClick = { vm.stopBoard() }, Modifier.weight(1f)) { Text(tr("Hentikan semua", "Stop all")) }
                }
                SwitchRow(tr("Mode atur (volume, urutan, jeda)", "Edit mode (volume, order, delay)"), editing) { editing = it }
            }
        }
        if (list.isEmpty()) item { Note(tr("Papan masih kosong. Tekan Tambah suara.", "Board is empty. Tap Add sound.")) }
        items(list, key = { it.id }) { p ->
            val s = catalog.sound(p.soundId) ?: return@items
            val playLabel = tr("Bunyikan ${s.title}", "Trigger ${s.title}")
            Button(
                onClick = { vm.trigger(p) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).semantics { contentDescription = playLabel },
            ) { Text(s.title, style = MaterialTheme.typography.titleMedium) }
            if (editing) Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(8.dp)) {
                    var volume by remember(p.id, p.volume) { mutableFloatStateOf(p.volume) }
                    val volumeLabel = tr("Volume ${s.title}", "Volume of ${s.title}")
                    Text("Volume ${(volume * 100).toInt()}%")
                    Slider(volume, { volume = it }, onValueChangeFinished = { vm.savePad(p.copy(volume = volume)) },
                        steps = 9, modifier = Modifier.semantics { contentDescription = volumeLabel })
                    val none = tr("Tanpa jeda", "No delay")
                    Picker(tr("Jeda setelahnya", "Delay after"), p.delayMs, listOf(0, 500, 1000, 2000, 3000, 5000, 10000),
                        { if (it == 0) none else "${it / 1000.0} s" }, { vm.savePad(p.copy(delayMs = it)) })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ActionIcon(Icons.Default.ArrowUpward, tr("Naikkan ${s.title}", "Move ${s.title} up"), { vm.movePad(board, p, -1) })
                        ActionIcon(Icons.Default.ArrowDownward, tr("Turunkan ${s.title}", "Move ${s.title} down"), { vm.movePad(board, p, 1) })
                        ActionIcon(Icons.Default.Delete, tr("Hapus ${s.title} dari papan", "Remove ${s.title}"), { vm.deletePad(p) })
                    }
                }
            }
        }
        if (list.isNotEmpty()) item {
            LineButton(tr("Ekspor daftar aset", "Export asset list"), {
                val lines = list.mapIndexedNotNull { i, p ->
                    catalog.sound(p.soundId)?.let { "${i + 1}. ${it.title} - ${seconds(it.duration)}s - ${catalog.license(it.licenseId)?.name.orEmpty()} - ${it.creator}" }
                }
                vm.shareText("SONORA FX - $board\n" + lines.joinToString("\n"))
            })
        }
    }

    if (naming) NameDialog(tr("Papan baru", "New board"), "", { naming = false }) { extra = extra + it; board = it }
    if (adding) {
        var query by remember { mutableStateOf("") }
        val found = Search.run(catalog, Search.Filter(query))
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text(tr("Tambah suara", "Add sound")) },
            text = {
                Column {
                    OutlinedTextField(query, { query = it }, label = { Text(tr("Cari", "Search")) }, singleLine = true)
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(found, key = { it.id }) { s -> TextButton(onClick = { vm.addPad(board, s); adding = false }, Modifier.fillMaxWidth()) { Text(s.title) } }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { adding = false }) { Text(tr("Tutup", "Close")) } },
        )
    }
}

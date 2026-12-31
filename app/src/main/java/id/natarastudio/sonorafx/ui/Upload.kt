package id.natarastudio.sonorafx.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import id.natarastudio.sonorafx.AppViewModel
import id.natarastudio.sonorafx.design.*
import org.json.JSONObject

@Composable
fun UploadScreen(vm: AppViewModel, nav: NavHostController) {
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    val mine by vm.mySubmissions.collectAsStateWithLifecycle()
    val english = LocalEnglish.current
    var file by remember { mutableStateOf<Uri?>(null) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("other") }
    var license by remember { mutableStateOf("cc0") }
    var proof by remember { mutableStateOf("") }
    var rights by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { file = it }
    val lCategory = tr("Kategori", "Category")
    val lLicense = tr("Lisensi", "License")
    val lMine = tr("Status kirimanku", "My submissions")

    LaunchedEffect(Unit) { vm.loadMySubmissions() }

    Page(tr("Upload Kontributor", "Contributor upload"), nav) {
        item {
            Note(tr("Kirim suara buatanmu sendiri atau yang kamu punya hak membagikannya. Admin memeriksanya sebelum terbit. Maksimal 5 MB (WAV, MP3, OGG).",
                "Send sounds you made or have the right to share. An admin reviews them. Max 5 MB."))
            BigButton(if (file == null) tr("Pilih file audio", "Choose audio file") else tr("File sudah dipilih. Ganti", "File selected. Change"), { picker.launch("audio/*") })
            OutlinedTextField(title, { title = it.take(80) }, Modifier.fillMaxWidth(), label = { Text(tr("Judul", "Title")) })
            OutlinedTextField(description, { description = it.take(500) }, Modifier.fillMaxWidth(), label = { Text(tr("Deskripsi", "Description")) })
            OutlinedTextField(tags, { tags = it.take(200) }, Modifier.fillMaxWidth(), label = { Text(tr("Tag, pisahkan dengan koma", "Tags, comma separated")) })
            Picker(lCategory, category, catalog.categories.map { it.id },
                { id -> catalog.category(id)?.let { if (english) it.nameEn else it.name } ?: id }, { category = it })
            Picker(lLicense, license, catalog.licenses.map { it.id }, { id -> catalog.license(id)?.name ?: id }, { license = it })
            OutlinedTextField(proof, { proof = it.take(500) }, Modifier.fillMaxWidth(), label = { Text(tr("Bukti hak (cara dibuat / sumber izin)", "Proof of rights")) })
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(rights, role = Role.Checkbox) { rights = it }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(rights, null)
                Spacer(Modifier.width(12.dp))
                Text(tr("Saya menyatakan memiliki hak untuk membagikan audio ini.", "I declare that I have the right to share this audio."))
            }
            BigButton(tr("Kirim untuk moderasi", "Submit for review"), {
                val meta = JSONObject().put("title", title).put("description", description).put("tags", tags).put("categoryId", category)
                    .put("licenseId", license).put("proof", proof).put("rightsDeclaration", true)
                vm.submit(file!!, meta, null) { file = null; title = ""; description = ""; tags = ""; proof = ""; rights = false }
            }, enabled = file != null && title.isNotBlank() && proof.isNotBlank() && rights)
        }
        item { Heading(lMine) }
        if (mine.isEmpty()) item { Text("-") }
        items(mine) { m ->
            Text("${m.optString("title")}: ${statusText(m.optString("status"))} ${m.optString("note")}", Modifier.padding(vertical = 4.dp))
        }
    }
}

@Composable
fun statusText(status: String) = when (status) {
    "approved" -> tr("disetujui", "approved")
    "rejected" -> tr("ditolak", "rejected")
    else -> tr("menunggu moderasi", "waiting for review")
}

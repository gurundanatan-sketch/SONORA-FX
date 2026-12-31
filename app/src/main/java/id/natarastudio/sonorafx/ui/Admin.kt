package id.natarastudio.sonorafx.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import id.natarastudio.sonorafx.AppViewModel
import id.natarastudio.sonorafx.data.objects
import id.natarastudio.sonorafx.design.*
import org.json.JSONObject

@Composable
fun AdminScreen(vm: AppViewModel, nav: NavHostController) {
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    var key by remember { mutableStateOf("") }
    var input by remember { mutableStateOf("") }
    var stats by remember { mutableStateOf<JSONObject?>(null) }
    var pending by remember { mutableStateOf(listOf<JSONObject>()) }
    var reports by remember { mutableStateOf(listOf<JSONObject>()) }
    var audit by remember { mutableStateOf(listOf<JSONObject>()) }
    var newsTitle by remember { mutableStateOf("") }
    var newsBody by remember { mutableStateOf("") }
    var banner by remember { mutableStateOf("") }
    var categoryName by remember { mutableStateOf("") }
    var soundId by remember { mutableStateOf("") }
    var soundTitle by remember { mutableStateOf("") }
    var soundLicense by remember { mutableStateOf("cc0") }
    var uploadTitle by remember { mutableStateOf("") }
    var uploadCategory by remember { mutableStateOf("other") }
    var uploadFile by remember { mutableStateOf<Uri?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uploadFile = it }

    val lPending = tr("Antrean moderasi", "Review queue")
    val lReports = tr("Laporan", "Reports")
    val lNews = tr("Pengumuman dan banner", "Announcements and banner")
    val lCatalog = tr("Kategori dan katalog", "Categories and catalog")
    val lUpload = tr("Unggah audio sebagai admin", "Admin upload")
    val lAudit = tr("Catatan tindakan admin", "Admin audit log")

    fun load(k: String = key) = vm.admin {
        stats = vm.backend.get("/v1/admin/stats", k)
        key = k
        vm.prefs.put("adminKey", k)
        pending = vm.backend.get("/v1/admin/submissions", k).optJSONArray("items").objects()
        reports = vm.backend.get("/v1/admin/reports", k).optJSONArray("items").objects()
        audit = vm.backend.get("/v1/admin/audit", k).optJSONArray("items").objects()
    }
    fun send(path: String, body: JSONObject) = vm.admin {
        vm.backend.post(path, body, key)
        vm.say(vm.t("Berhasil", "Done"))
        vm.refresh()
        load()
    }

    LaunchedEffect(Unit) {
        val saved = vm.prefs.get("adminKey")
        if (saved.isNotEmpty()) load(saved)
    }

    Page(tr("Panel Admin", "Admin panel"), nav) {
        val st = stats
        if (st == null) {
            item {
                Note(tr("Khusus pengelola. Masukkan kunci admin.", "Managers only. Enter the admin key."))
                OutlinedTextField(input, { input = it }, Modifier.fillMaxWidth(), label = { Text(tr("Kunci admin", "Admin key")) },
                    singleLine = true, visualTransformation = PasswordVisualTransformation())
                BigButton(tr("Masuk admin", "Enter"), { load(input.trim()) }, enabled = input.isNotBlank())
            }
            return@Page
        }
        item {
            Text(tr(
                "Suara bawaan ${catalog.sounds.count { it.asset.isNotEmpty() }}, suara server ${st.optInt("sounds")}, unduhan ${st.optInt("downloads")}, perangkat ${st.optInt("devices")}, menunggu ${st.optInt("pending")}, laporan ${st.optInt("reports")}, crash ${st.optInt("crashes")}",
                "Built-in ${catalog.sounds.count { it.asset.isNotEmpty() }}, server ${st.optInt("sounds")}, downloads ${st.optInt("downloads")}, devices ${st.optInt("devices")}, pending ${st.optInt("pending")}, reports ${st.optInt("reports")}, crashes ${st.optInt("crashes")}",
            ))
            LineButton(tr("Muat ulang", "Reload"), { load() })
            LineButton(tr("Keluar dari admin", "Leave admin"), { vm.admin { vm.prefs.put("adminKey", ""); stats = null; key = ""; input = "" } })
        }
        item { Heading(lPending) }
        if (pending.isEmpty()) item { Text("-") }
        items(pending, key = { it.optString("id") }) { p ->
            val id = p.optString("id")
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    val name = p.optString("title")
                    Text(name, style = MaterialTheme.typography.titleMedium)
                    Text("${p.optString("description")}\n${p.optString("categoryId")} · ${p.optString("licenseId")} · ${size(p.optLong("fileSize"))}\n${tr("Bukti hak", "Proof")}: ${p.optString("proof")}")
                    LineButton(tr("Dengarkan $name", "Play $name"), { vm.preview(id, name, p.optString("previewUrl")) })
                    BigButton(tr("Setujui $name", "Approve $name"), { send("/v1/admin/submissions/$id", JSONObject().put("action", "approve")) })
                    LineButton(tr("Tolak $name", "Reject $name"), { send("/v1/admin/submissions/$id", JSONObject().put("action", "reject")) })
                    LineButton(tr("Blokir pengirim", "Suspend sender"), { send("/v1/admin/suspend", JSONObject().put("device", p.optString("device"))) })
                }
            }
        }
        item { Heading(lReports) }
        if (reports.isEmpty()) item { Text("-") }
        items(reports, key = { it.optInt("id") }) { r ->
            val sid = r.optString("soundId")
            Text("${catalog.sound(sid)?.title ?: sid}: ${r.optString("reason")}. ${r.optString("details")}")
            LineButton(tr("Turunkan suara ini", "Take down"), { send("/v1/admin/sounds/$sid", JSONObject().put("hidden", true)) })
            LineButton(tr("Tandai selesai", "Mark resolved"), { send("/v1/admin/reports/${r.optInt("id")}", JSONObject()) })
        }
        item {
            Heading(lNews)
            OutlinedTextField(newsTitle, { newsTitle = it }, Modifier.fillMaxWidth(), label = { Text(tr("Judul pengumuman", "Title")) })
            OutlinedTextField(newsBody, { newsBody = it }, Modifier.fillMaxWidth(), label = { Text(tr("Isi pengumuman", "Body")) })
            BigButton(tr("Kirim pengumuman", "Publish"), {
                send("/v1/admin/announcements", JSONObject().put("title", newsTitle).put("body", newsBody)); newsTitle = ""; newsBody = ""
            }, enabled = newsTitle.isNotBlank())
            OutlinedTextField(banner, { banner = it }, Modifier.fillMaxWidth(), label = { Text(tr("Teks banner beranda", "Home banner")) })
            LineButton(tr("Pasang banner", "Set banner"), { send("/v1/admin/banner", JSONObject().put("text", banner)) })
        }
        item {
            Heading(lCatalog)
            OutlinedTextField(categoryName, { categoryName = it }, Modifier.fillMaxWidth(), label = { Text(tr("Nama kategori baru", "New category")) })
            LineButton(tr("Tambah kategori", "Add category"), { send("/v1/admin/categories", JSONObject().put("name", categoryName)); categoryName = "" }, enabled = categoryName.isNotBlank())
            val pickLabel = tr("Pilih suara", "Choose a sound")
            Picker(tr("Suara", "Sound"), soundId, catalog.sounds.map { it.id }, { catalog.sound(it)?.title ?: pickLabel }, {
                soundId = it; soundTitle = catalog.sound(it)?.title.orEmpty(); soundLicense = catalog.sound(it)?.licenseId ?: "cc0"
            })
            val selected = catalog.sound(soundId)
            if (selected != null) {
                if (selected.url.isNotEmpty()) {
                    OutlinedTextField(soundTitle, { soundTitle = it }, Modifier.fillMaxWidth(), label = { Text(tr("Judul", "Title")) })
                    Picker(tr("Lisensi", "License"), soundLicense, catalog.licenses.map { it.id }, { id -> catalog.license(id)?.name ?: id }, { soundLicense = it })
                    LineButton(tr("Simpan perubahan", "Save changes"), { send("/v1/admin/sounds/$soundId", JSONObject().put("title", soundTitle).put("licenseId", soundLicense)) })
                }
                LineButton(tr("Hapus dari katalog", "Remove from catalog"), { send("/v1/admin/sounds/$soundId", JSONObject().put("hidden", true)); soundId = "" })
            }
        }
        item {
            Heading(lUpload)
            LineButton(if (uploadFile == null) tr("Pilih file audio", "Choose file") else tr("File dipilih. Ganti", "Change file"), { picker.launch("audio/*") })
            OutlinedTextField(uploadTitle, { uploadTitle = it }, Modifier.fillMaxWidth(), label = { Text(tr("Judul", "Title")) })
            Picker(tr("Kategori", "Category"), uploadCategory, catalog.categories.map { it.id }, { id -> catalog.category(id)?.name ?: id }, { uploadCategory = it })
            BigButton(tr("Unggah dan terbitkan", "Upload and publish"), {
                val meta = JSONObject().put("title", uploadTitle).put("categoryId", uploadCategory).put("licenseId", "cc0")
                    .put("proof", "Unggahan admin").put("rightsDeclaration", true)
                vm.submit(uploadFile!!, meta, key) { uploadFile = null; uploadTitle = ""; vm.refresh(); load() }
            }, enabled = uploadFile != null && uploadTitle.isNotBlank())
        }
        item { Heading(lAudit) }
        items(audit) { a -> Text("${a.optString("date").take(16)}  ${a.optString("action")}") }
    }
}

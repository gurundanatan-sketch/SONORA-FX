package id.natarastudio.sonorafx.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import id.natarastudio.sonorafx.AppViewModel
import id.natarastudio.sonorafx.design.*

@Composable
fun PlansScreen(vm: AppViewModel, nav: NavHostController) {
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val lLicenses = tr("Lisensi aset", "Asset licenses")
    val lMine = tr("Riwayat lisensiku", "My license history")
    val downloaded = history.filter { it.type == "download" }
    val plans = listOf(
        "Free" to tr("Aktif. Semua katalog saat ini gratis: pratinjau, favorit, koleksi, unduhan.", "Active. The whole current catalog is free."),
        "Creator" to tr("Segera hadir: unduhan lebih banyak dan kualitas audio tinggi.", "Coming soon."),
        "Pro" to tr("Segera hadir: fitur produksi lanjutan dan koleksi kolaboratif.", "Coming soon."),
        tr("Kontributor", "Contributor") to tr("Unggah aset dan lihat status moderasi.", "Upload assets and track review status."),
    )
    Page(tr("Paket & Lisensi", "Plans & licenses"), nav) {
        items(plans) { (name, text) ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(name, style = MaterialTheme.typography.titleMedium)
                    Text(text)
                }
            }
        }
        item { Heading(lLicenses) }
        items(catalog.licenses, key = { it.id }) { l ->
            Text("${l.name}. ${l.permissions} ${l.restrictions}", Modifier.padding(vertical = 4.dp))
        }
        item { Heading(lMine) }
        if (downloaded.isEmpty()) item { Text("-") }
        items(downloaded, key = { it.id }) { h ->
            val s = catalog.sound(h.soundId)
            val license = catalog.license(s?.licenseId.orEmpty())?.name.orEmpty()
            Text("${s?.title ?: h.soundId} - $license v${h.licenseVersion} - ${date(h.at)}", Modifier.padding(vertical = 4.dp))
        }
    }
}

@Composable
fun NotificationsScreen(vm: AppViewModel, nav: NavHostController) {
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    val update by vm.update.collectAsStateWithLifecycle()
    val mine by vm.mySubmissions.collectAsStateWithLifecycle()
    val account by vm.account.collectAsStateWithLifecycle()
    val lUpload = tr("Status unggahan", "Upload status")
    val lNews = tr("Pengumuman", "Announcements")
    LaunchedEffect(Unit) { vm.refresh(); vm.loadMySubmissions() }

    Page(tr("Notifikasi", "Notifications"), nav) {
        update?.let { u ->
            item {
                BigButton(tr("Versi ${u.versionName} tersedia. Unduh sekarang", "Version ${u.versionName} available. Download"), { vm.updatePrompt.value = true })
            }
        }
        account?.let { a -> item { Note(tr("Masuk sebagai ${a.email}", "Signed in as ${a.email}")) } }
        item { Heading(lNews) }
        if (catalog.announcements.isEmpty()) item { Note(tr("Belum ada pengumuman.", "No announcements.")) }
        items(catalog.announcements) { a ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(a.title, style = MaterialTheme.typography.titleMedium)
                    Text(a.body)
                    Note(a.date.take(10))
                }
            }
        }
        if (mine.isNotEmpty()) item { Heading(lUpload) }
        items(mine) { m -> Text("${m.optString("title")}: ${statusText(m.optString("status"))} ${m.optString("note")}") }
    }
}

@Composable
fun HelpScreen(nav: NavHostController) {
    val english = LocalEnglish.current
    val topics = if (english) listOf(
        "How to use" to "Search on Explore, tap play to preview, heart to save, arrow to download. Build trigger boards in Studio.",
        "Licenses" to "Read each sound's license before using it. Using a sound in a video does not allow reselling the raw file.",
        "Privacy" to "Favorites, collections and history stay on your phone. If you sign in, favorites and collections sync to your account. A random device ID is sent with uploads and reports. Crash reports can be turned off. You can delete your data and account.",
        "About" to "SONORA FX, The Ultimate Sound Effects Library. By Natara studio.",
    ) else listOf(
        "Cara pakai" to "Cari di menu Jelajahi. Tombol putar untuk mendengar, hati untuk menyimpan, panah untuk mengunduh. Susun papan pemicu di menu Studio.",
        "File hasil unduhan" to "Di Android 10 ke atas, file ada di folder Download, lalu SONORA FX. Bisa dipakai di editor video.",
        "Lisensi" to "Baca lisensi tiap suara sebelum dipakai. Boleh memakai suara dalam video tidak berarti boleh menjual ulang file mentahnya.",
        "Kebijakan privasi" to "Favorit, koleksi, dan riwayat tersimpan di HP. Bila masuk akun, favorit dan koleksi disinkronkan ke akunmu. ID perangkat acak dikirim saat mengunggah dan melapor. Laporan crash bisa dimatikan. Data dan akun bisa dihapus.",
        "Hak cipta" to "Gunakan tombol Laporkan di halaman detail. Suara yang melanggar akan diturunkan.",
        "Tentang" to "SONORA FX, The Ultimate Sound Effects Library. Ribuan suara, satu tempat, tanpa batas kreativitas. Buatan Natara studio.",
    )
    var open by remember { mutableStateOf<String?>(null) }
    Page(tr("Bantuan", "Help"), nav) {
        items(topics) { (title, text) ->
            LineButton(title, { open = if (open == title) null else title })
            if (open == title) Text(text, Modifier.padding(8.dp))
        }
    }
}

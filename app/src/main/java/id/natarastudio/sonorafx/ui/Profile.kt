package id.natarastudio.sonorafx.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import id.natarastudio.sonorafx.AppViewModel
import id.natarastudio.sonorafx.BuildConfig
import id.natarastudio.sonorafx.design.*

@Composable
fun ProfileScreen(vm: AppViewModel, nav: NavHostController) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val account by vm.account.collectAsStateWithLifecycle()
    var wipe by remember { mutableStateOf(false) }
    val lTheme = tr("Tema", "Theme")
    val dark = tr("Gelap", "Dark")
    val light = tr("Terang", "Light")
    val system = tr("Ikuti HP", "System")
    val lScale = tr("Ukuran teks", "Text size")

    Page(tr("Profil & Pengaturan", "Profile & Settings")) {
        item {
            Note(account?.let { "${it.name} (${it.email})" } ?: tr("Belum masuk. Favorit dan koleksi disimpan di HP ini.", "Not signed in. Data is stored on this phone."))
            BigButton(if (account == null) tr("Masuk atau daftar", "Sign in or register") else tr("Akun saya", "My account"), { nav.navigate("account") })
        }
        item {
            Heading("Menu")
            LineButton(tr("Unduhan", "Downloads"), { nav.navigate("downloads") })
            LineButton(tr("Kategori", "Categories"), { nav.navigate("categories") })
            LineButton(tr("Upload Kontributor", "Contributor upload"), { nav.navigate("upload") })
            LineButton(tr("Paket & Lisensi", "Plans & licenses"), { nav.navigate("plans") })
            LineButton(tr("Notifikasi", "Notifications"), { nav.navigate("notifications") })
            LineButton(tr("Panel Admin", "Admin panel"), { nav.navigate("admin") })
        }
        item {
            Heading(tr("Preferensi", "Preferences"))
            Picker(lTheme, s.theme, listOf("dark", "light", "system"), { when (it) { "light" -> light; "system" -> system; else -> dark } }, { vm.save(s.copy(theme = it)) })
            Picker(tr("Bahasa", "Language"), s.language, listOf("id", "en"), { if (it == "en") "English" else "Bahasa Indonesia" }, { vm.save(s.copy(language = it)) })
            SwitchRow(tr("Unduh suara server hanya lewat Wi-Fi", "Download only on Wi-Fi"), s.wifiOnly) { vm.save(s.copy(wifiOnly = it)) }
            SwitchRow(tr("Simpan juga ke folder Download/SONORA FX (Android 10+)", "Also save to Download/SONORA FX"), s.saveToPhone) { vm.save(s.copy(saveToPhone = it)) }
        }
        item {
            Heading(tr("Aksesibilitas", "Accessibility"))
            Picker(lScale, s.textScale, listOf(0.9f, 1f, 1.15f, 1.3f, 1.5f), { "${(it * 100).toInt()}%" }, { vm.save(s.copy(textScale = it)) })
            SwitchRow(tr("Tombol besar", "Large buttons"), s.largeButtons) { vm.save(s.copy(largeButtons = it)) }
        }
        item {
            Heading(tr("Privasi & keamanan", "Privacy & security"))
            SwitchRow(tr("Kirim laporan crash", "Send crash reports"), s.crashReports) { vm.save(s.copy(crashReports = it)) }
            LineButton(tr("Hapus riwayat dengar dan unduh", "Clear history"), { vm.clearHistory() })
            LineButton(tr("Hapus semua data di HP ini", "Delete all data on this phone"), { wipe = true })
        }
        item {
            Heading(tr("Pembaruan", "Updates"))
            SwitchRow(tr("Beri tahu bila ada versi baru", "Notify me about new versions"), s.autoUpdateCheck) { vm.save(s.copy(autoUpdateCheck = it)) }
            BigButton(tr("Periksa versi terbaru", "Check for updates"), { vm.checkUpdate(manual = true) })
            Note(tr("Versi terpasang ${BuildConfig.VERSION_NAME}", "Installed version ${BuildConfig.VERSION_NAME}"))
            LineButton(tr("Bantuan, privasi, dan tentang", "Help, privacy and about"), { nav.navigate("help") })
            if (account != null) LineButton(tr("Keluar", "Sign out"), { vm.signOut() })
        }
    }
    if (wipe) Confirm(tr("Hapus favorit, koleksi, papan suara, riwayat, dan unduhan di HP ini?", "Delete all local data?"), { wipe = false }) { vm.deleteLocalData() }
}

@Composable
fun AccountScreen(vm: AppViewModel, nav: NavHostController) {
    val account by vm.account.collectAsStateWithLifecycle()
    val ready by vm.accountReady.collectAsStateWithLifecycle()
    var register by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var delete by remember { mutableStateOf(false) }

    Page(tr("Akun", "Account"), nav) {
        val a = account
        if (a != null) item {
            Text(tr("Nama: ${a.name}", "Name: ${a.name}"))
            Text("Email: ${a.email}")
            Text(tr("Paket: Free", "Plan: Free"))
            BigButton(tr("Sinkronkan sekarang", "Sync now"), { vm.syncNow() })
            LineButton(tr("Keluar", "Sign out"), { vm.signOut() })
            LineButton(tr("Hapus akun", "Delete account"), { delete = true })
        } else if (!ready) item {
            Note(tr("Login belum aktif: server akun belum disambungkan. Semua fitur lain tetap bisa dipakai tanpa akun.", "Sign-in is not enabled yet. Everything else works without an account."))
            LineButton(tr("Coba lagi", "Retry"), { vm.refresh() })
        } else item {
            if (register) OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text(tr("Nama", "Name")) }, singleLine = true)
            OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(), label = { Text("Email") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
            OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), label = { Text(tr("Kata sandi", "Password")) }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            BigButton(
                if (register) tr("Daftar", "Register") else tr("Masuk", "Sign in"),
                { if (register) vm.register(name, email, password) else vm.signIn(email, password) },
                enabled = email.isNotBlank() && password.isNotBlank() && (!register || name.isNotBlank()),
            )
            LineButton(if (register) tr("Sudah punya akun? Masuk", "Have an account? Sign in") else tr("Belum punya akun? Daftar", "New here? Register"), { register = !register })
            LineButton(tr("Lupa kata sandi", "Forgot password"), { vm.resetPassword(email) }, enabled = email.isNotBlank())
        }
    }
    if (delete) Confirm(tr("Hapus akun dan data di server secara permanen?", "Permanently delete your account?"), { delete = false }) { vm.deleteAccount() }
}

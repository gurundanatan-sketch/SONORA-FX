package id.natarastudio.sonorafx.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.*
import id.natarastudio.sonorafx.AppViewModel
import id.natarastudio.sonorafx.design.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.receiveAsFlow

@Composable
fun SonoraRoot(vm: AppViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    SonoraTheme(settings.theme, settings.textScale, settings.language == "en", settings.largeButtons) {
        val nav = rememberNavController()
        val snackbar = remember { SnackbarHostState() }
        LaunchedEffect(Unit) { vm.messages.receiveAsFlow().collect { snackbar.showSnackbar(it) } }
        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                Column {
                    MiniPlayer(vm)
                    BottomBar(nav)
                }
            },
        ) { padding ->
            NavHost(nav, startDestination = "home", modifier = Modifier.padding(padding).fillMaxSize()) {
                composable("home") { HomeScreen(vm, nav) }
                composable("explore") { ExploreScreen(vm, nav, null) }
                composable("explore/{category}") { ExploreScreen(vm, nav, it.arguments?.getString("category")) }
                composable("categories") { CategoriesScreen(vm, nav) }
                composable("studio") { StudioScreen(vm, nav) }
                composable("library") { LibraryScreen(vm, nav, 0) }
                composable("downloads") { LibraryScreen(vm, nav, 3) }
                composable("profile") { ProfileScreen(vm, nav) }
                composable("detail/{id}") { DetailScreen(vm, nav, it.arguments?.getString("id").orEmpty()) }
                composable("account") { AccountScreen(vm, nav) }
                composable("upload") { UploadScreen(vm, nav) }
                composable("plans") { PlansScreen(vm, nav) }
                composable("notifications") { NotificationsScreen(vm, nav) }
                composable("admin") { AdminScreen(vm, nav) }
                composable("help") { HelpScreen(nav) }
            }
        }
        UpdateDialog(vm)
    }
}

@Composable
private fun BottomBar(nav: NavHostController) {
    val current = nav.currentBackStackEntryAsState().value?.destination?.route.orEmpty()
    val items = listOf(
        Triple("home", tr("Beranda", "Home"), Icons.Default.Home),
        Triple("explore", tr("Jelajahi", "Explore"), Icons.Default.Search),
        Triple("studio", "Studio", Icons.Default.GridView),
        Triple("library", tr("Koleksi", "Library"), Icons.Default.LibraryMusic),
        Triple("profile", tr("Profil", "Profile"), Icons.Default.Person),
    )
    NavigationBar {
        items.forEach { (route, label, icon) ->
            NavigationBarItem(
                selected = current.startsWith(route),
                onClick = {
                    nav.navigate(route) {
                        popUpTo("home")
                        launchSingleTop = true
                    }
                },
                icon = { Icon(icon, contentDescription = null) },
                label = { Text(label, maxLines = 1) },
            )
        }
    }
}

@Composable
private fun MiniPlayer(vm: AppViewModel) {
    val state by vm.player.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.playing) {
        while (state.playing) { vm.player.refresh(); delay(250) }
    }
    if (state.id.isEmpty()) return
    var drag by remember { mutableStateOf<Float?>(null) }
    val fraction = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
    val seekLabel = tr("Posisi putar", "Playback position")
    Surface(tonalElevation = 3.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ActionIcon(
                    if (state.playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                    if (state.playing) tr("Jeda ${state.title}", "Pause ${state.title}") else tr("Putar ${state.title}", "Play ${state.title}"),
                    { vm.catalog.value.sound(state.id)?.let { vm.play(it) } ?: vm.preview(state.id, state.title, "") },
                )
                Column(Modifier.weight(1f)) {
                    Text(state.title, maxLines = 1)
                    Text("${time(state.positionMs)} / ${time(state.durationMs)}", style = MaterialTheme.typography.bodySmall)
                }
                ActionIcon(Icons.Default.Close, tr("Tutup pemutar", "Close player"), { vm.player.stop() })
            }
            Slider(
                value = drag ?: fraction,
                onValueChange = { drag = it },
                onValueChangeFinished = { drag?.let { vm.player.seekTo((it * state.durationMs).toLong()) }; drag = null },
                modifier = Modifier.height(28.dp).semantics { contentDescription = seekLabel },
            )
        }
    }
}

fun time(ms: Long): String = "%d:%02d".format(ms / 60000, (ms / 1000) % 60)

@Composable
private fun UpdateDialog(vm: AppViewModel) {
    val update by vm.update.collectAsStateWithLifecycle()
    val show by vm.updatePrompt.collectAsStateWithLifecycle()
    val progress by vm.updateProgress.collectAsStateWithLifecycle()
    val u = update ?: return
    if (!show) return
    AlertDialog(
        onDismissRequest = { vm.updatePrompt.value = false },
        title = { Text(tr("Versi baru tersedia", "New version available")) },
        text = {
            Column {
                Text(
                    tr(
                        "SONORA FX ${u.versionName} sudah tersedia. Disarankan mengunduh versi terbaru. Data dan unduhanmu tetap aman.",
                        "SONORA FX ${u.versionName} is available. We recommend downloading the latest version. Your data stays safe.",
                    ),
                )
                if (u.notes.isNotBlank()) Note(u.notes.take(500))
                progress?.let {
                    LinearProgressIndicator(progress = { it / 100f }, modifier = Modifier.fillMaxWidth())
                    Note(tr("Mengunduh $it persen", "Downloading $it percent"))
                }
            }
        },
        confirmButton = { Button(onClick = { vm.installUpdate() }, enabled = progress == null) { Text(tr("Unduh versi terbaru", "Download latest version")) } },
        dismissButton = { TextButton(onClick = { vm.updatePrompt.value = false }) { Text(tr("Nanti", "Later")) } },
    )
}

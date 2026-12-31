package id.natarastudio.sonorafx.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
fun Heading(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleLarge, modifier = modifier.padding(top = 16.dp, bottom = 8.dp).semantics { heading() })
}

@Composable
fun Note(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier.padding(vertical = 4.dp))
}

@Composable
fun ActionIcon(icon: ImageVector, label: String, onClick: () -> Unit, enabled: Boolean = true) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(if (LocalLargeButtons.current) 64.dp else 48.dp)) {
        Icon(icon, contentDescription = label)
    }
}

@Composable
fun BigButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(text) }
}

@Composable
fun LineButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(text) }
}

/** Pilihan satu baris: ditekan, lalu muncul daftar pilihan. */
@Composable
fun <T> Picker(label: String, value: T, options: List<T>, text: (T) -> String, onPick: (T) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Text("$label: ${text(value)}", modifier = Modifier.weight(1f))
        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
    }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(label) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                options.forEach { o ->
                    Row(
                        Modifier.fillMaxWidth().selectableRow(o == value) { open = false; onPick(o) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = o == value, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(text(o))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text(tr("Tutup", "Close")) } },
    )
}

private fun Modifier.selectableRow(selected: Boolean, onClick: () -> Unit): Modifier =
    heightIn(min = 48.dp).selectable(selected = selected, role = Role.RadioButton, onClick = onClick)

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** Visualisasi gelombang; dekoratif sehingga disembunyikan dari pembaca layar. */
@Composable
fun Waveform(peaks: List<Int>, progress: Float, modifier: Modifier = Modifier) {
    val on = MaterialTheme.colorScheme.secondary
    val off = MaterialTheme.colorScheme.surfaceVariant
    Canvas(modifier.fillMaxWidth().height(72.dp).clearAndSetSemantics { }) {
        val values = peaks.ifEmpty { List(48) { 40 } }
        val slot = size.width / values.size
        values.forEachIndexed { i, p ->
            val h = (size.height * (p / 100f)).coerceAtLeast(4f)
            drawRoundRect(
                color = if (i.toFloat() / values.size < progress) on else off,
                topLeft = Offset(i * slot, (size.height - h) / 2), size = Size(slot * 0.7f, h),
                cornerRadius = CornerRadius(slot / 3),
            )
        }
    }
}

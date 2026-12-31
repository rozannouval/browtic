package id.browtic.mobile.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.browtic.mobile.agent.QuizOptions

@Composable
fun QuizBar(options: QuizOptions, provider: String, write: Boolean, busy: Boolean,
            onStart: () -> Unit, onOptions: () -> Unit) {
    val scope = if (options.allPages) "Dari sini" else "Halaman ini"
    val count = options.limit?.let { "maks. $it" } ?: "semua"
    val effectiveWrite = options.write && write
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalButton(onClick = onStart, enabled = !busy,
                modifier = Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(horizontal = 14.dp)) {
                Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (effectiveWrite) "Isi soal" else "Saran")
            }
            TextButton(onClick = onOptions, enabled = !busy, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Column(Modifier.weight(1f).padding(start = 6.dp)) {
                    Text("$scope · $count", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(provider, style = MaterialTheme.typography.labelSmall,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Rounded.ExpandMore, "Atur cakupan dan jumlah soal")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuizOptionsSheet(options: QuizOptions, provider: String, write: Boolean,
                     onDismiss: () -> Unit, onApply: (QuizOptions, Boolean) -> Unit) {
    var all by remember { mutableStateOf(options.allPages) }
    var autoFill by remember { mutableStateOf(options.write && write) }
    var value by remember { mutableStateOf(options.limit?.toString().orEmpty()) }
    val valid = value.isEmpty() || (value.all { it in '0'..'9' } && (value.toIntOrNull() ?: 0) > 0)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Cakupan soal", style = MaterialTheme.typography.headlineSmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(if (all) "Semua halaman dari sini" else "Halaman ini saja", style = MaterialTheme.typography.titleMedium)
                    Text(if (all) "Ikuti tombol Berikutnya selama aman." else "Tetap di halaman yang sedang dibuka.",
                        style = MaterialTheme.typography.bodyMedium)
                }
                Switch(checked = all, onCheckedChange = { all = it })
            }
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = autoFill,
                    onClick = { autoFill = true },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    label = { Text("Isi otomatis") }
                )
                SegmentedButton(
                    selected = !autoFill,
                    onClick = { autoFill = false },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    label = { Text("Hanya saran") }
                )
            }
            OutlinedTextField(value, { value = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                label = { Text("Maksimal soal kosong") }, placeholder = { Text("Semua") }, isError = !valid,
                supportingText = { Text(if (valid) "Kosongkan untuk semua. Batas berlaku lintas halaman." else "Masukkan bilangan bulat positif.") })
            Text(provider, style = MaterialTheme.typography.titleSmall)
            Text(if ((provider.startsWith("Cloud") || provider.startsWith("Laptop"))) "Teks, opsi dan gambar soal yang terbaca akan dikirim ke model ini."
                else "Soal bergambar memerlukan model yang dapat membaca gambar.")
            Text("Jawaban yang sudah ada dilewati. Verifikasi memastikan isi kolom, bukan kebenaran jawaban. Periksa dan kirim sendiri.",
                style = MaterialTheme.typography.bodyMedium)
            Button(enabled = valid, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                onClick = { onApply(QuizOptions(all, value.toIntOrNull(), autoFill), true) }) {
                Text(if (autoFill) "Mulai mengisi" else "Buat saran")
            }
            TextButton(enabled = valid, modifier = Modifier.fillMaxWidth(),
                onClick = { onApply(QuizOptions(all, value.toIntOrNull(), autoFill), false) }) { Text("Simpan untuk halaman ini") }
        }
    }
}

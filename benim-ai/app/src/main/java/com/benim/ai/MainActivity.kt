package com.benim.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { MaterialTheme(colorScheme = darkColorScheme()) { App() } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(vm: ChatViewModel = viewModel()) {
    var showSettings by remember { mutableStateOf(false) }
    var showGuide by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importModel(uri)
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(vm.aiName) },
                actions = {
                    IconButton(onClick = { vm.resetChat() }) { Icon(Icons.Default.Delete, "Sohbeti temizle") }
                    IconButton(onClick = { showSettings = true }) { Icon(Icons.Default.Settings, "Ayarlar") }
                }
            )
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().imePadding()) {
            if (vm.status.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (vm.busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp)); Text(vm.status)
                }
            }
            if (!vm.modelReady && !vm.busy) {
                Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Henüz model yok", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(8.dp))
                    Text("Telefona indirdiğin .task model dosyasını seç (ör. Gemma 3 1B). " +
                        "Model tamamen telefonunda, internetsiz çalışır.")
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = { picker.launch(arrayOf("*/*")) }) { Text("Model dosyası seç") }
                    OutlinedButton(onClick = { showGuide = true }) { Text("Model nasıl indirilir?") }
                }
            } else {
                Chat(vm, Modifier.weight(1f))
                Input(vm)
            }
        }
    }
    if (showSettings) SettingsDialog(vm, onPickModel = { picker.launch(arrayOf("*/*")) },
        onGuide = { showSettings = false; showGuide = true }) { showSettings = false }
    if (showGuide) ModelGuideDialog(onPickModel = { picker.launch(arrayOf("*/*")) }) { showGuide = false }
}

@Composable
fun Chat(vm: ChatViewModel, modifier: Modifier) {
    val state = rememberLazyListState()
    LaunchedEffect(vm.messages.size, vm.messages.lastOrNull()?.text) {
        if (vm.messages.isNotEmpty()) state.animateScrollToItem(vm.messages.lastIndex)
    }
    LazyColumn(modifier.fillMaxWidth().padding(horizontal = 12.dp), state = state) {
        itemsIndexed(vm.messages) { _, m ->
            Box(Modifier.fillMaxWidth().padding(vertical = 4.dp),
                contentAlignment = if (m.fromUser) Alignment.CenterEnd else Alignment.CenterStart) {
                Text(
                    m.text.ifEmpty { "…" },
                    Modifier.widthIn(max = 320.dp)
                        .background(
                            if (m.fromUser) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant,
                            RoundedCornerShape(16.dp)
                        ).padding(12.dp)
                )
            }
        }
    }
}

@Composable
fun Input(vm: ChatViewModel) {
    var text by remember { mutableStateOf("") }
    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(text, { text = it }, Modifier.weight(1f), placeholder = { Text("Mesaj yaz…") }, maxLines = 5)
        if (vm.busy && vm.modelReady && vm.messages.isNotEmpty()) {
            IconButton(onClick = { vm.stop() }) { Icon(Icons.Default.Stop, "Durdur") }
        } else {
            IconButton(enabled = !vm.busy && text.isNotBlank(), onClick = { vm.send(text.trim()); text = "" }) {
                Icon(Icons.AutoMirrored.Filled.Send, "Gönder")
            }
        }
    }
}

@Composable
fun SettingsDialog(vm: ChatViewModel, onPickModel: () -> Unit, onGuide: () -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(vm.aiName) }
    var persona by remember { mutableStateOf(vm.persona) }
    var temp by remember { mutableFloatStateOf(vm.temperature) }
    var gpu by remember { mutableStateOf(vm.useGpu) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Modelini kişiselleştir") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it }, label = { Text("Asistan adı") })
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(persona, { persona = it }, label = { Text("Kişilik / talimat") }, minLines = 3)
                Spacer(Modifier.height(8.dp))
                Text("Yaratıcılık: ${"%.1f".format(temp)}")
                Slider(temp, { temp = it }, valueRange = 0f..1.5f)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("GPU hızlandırma")
                        Text("Bazı telefonlarda takılabilir. Cevap gelmezse kapalı tut.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(gpu, { gpu = it })
                }
                Text("Yüklü model: ${vm.modelName.ifEmpty { "yok" }}", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { onDismiss(); onPickModel() }) { Text("Modeli değiştir") }
                TextButton(onClick = onGuide) { Text("Model indirme rehberi (örnekler)") }
            }
        },
        confirmButton = { TextButton(onClick = { vm.saveSettings(name, persona, temp, gpu); onDismiss() }) { Text("Kaydet") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("İptal") } }
    )
}

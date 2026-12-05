package com.benim.ai

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

data class ModelOrnek(val ad: String, val dosya: String, val boyut: String, val not: String, val sayfa: String)

val MODEL_ORNEKLERI = listOf(
    ModelOrnek(
        "Gemma 3 1B (önerilen)",
        "Gemma3-1B-IT_multi-prefill-seq_q4_ekv2048.task", "555 MB",
        "Hız ve kalite dengesi en iyi model. 4 GB+ RAM'li telefonlar için.",
        "https://huggingface.co/litert-community/Gemma3-1B-IT/blob/main/Gemma3-1B-IT_multi-prefill-seq_q4_ekv2048.task"
    ),
    ModelOrnek(
        "Gemma 3 270M (hafif)",
        "gemma3-270m-it-q8.task", "304 MB",
        "Çok hızlı ama daha basit cevaplar. Eski/zayıf telefonlar için.",
        "https://huggingface.co/litert-community/gemma-3-270m-it/blob/main/gemma3-270m-it-q8.task"
    ),
    ModelOrnek(
        "Qwen 2.5 1.5B (güçlü)",
        "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.task", "1,6 GB",
        "Daha akıllı, Türkçesi iyi. 6 GB+ RAM önerilir. Lisans onayı gerekmez.",
        "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/blob/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.task"
    ),
)

@Composable
fun ModelGuideDialog(onPickModel: () -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    fun ac(url: String) = ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Model nasıl indirilir?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("1. Aşağıdan bir model seç, \"Sayfayı aç\"a bas.\n" +
                    "2. Hugging Face'e giriş yap (ücretsiz hesap). Gemma modellerinde " +
                    "\"Acknowledge license\" / lisansı kabul et düğmesine bas.\n" +
                    "3. Açılan dosya sayfasında \"download\" (⬇) düğmesine bas; dosya İndirilenler klasörüne iner.\n" +
                    "4. Uygulamaya dön, \"Model dosyası seç\" ile indirdiğin .task dosyasını göster.")
                Spacer(Modifier.height(8.dp))
                Text("Uyarı: Adında \"-web\" geçen veya .litertlm uzantılı dosyalar bu uygulamada çalışmaz.",
                    color = MaterialTheme.colorScheme.error)
                MODEL_ORNEKLERI.forEach { m ->
                    Spacer(Modifier.height(12.dp))
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text("${m.ad} · ${m.boyut}", fontWeight = FontWeight.Bold)
                            Text(m.dosya, style = MaterialTheme.typography.bodySmall)
                            Text(m.not, style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { ac(m.sayfa) }) { Text("Sayfayı aç") }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDismiss(); onPickModel() }) { Text("Model dosyası seç") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Kapat") } }
    )
}

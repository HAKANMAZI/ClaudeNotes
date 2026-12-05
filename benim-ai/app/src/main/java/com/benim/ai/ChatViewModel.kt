package com.benim.ai

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class Msg(val fromUser: Boolean, val text: String)

class ChatViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("ayarlar", Context.MODE_PRIVATE)
    private val engine = AiEngine(app)

    val messages = mutableStateListOf<Msg>()
    var status by mutableStateOf("")
    var busy by mutableStateOf(false)
    var modelReady by mutableStateOf(false)

    var aiName by mutableStateOf(prefs.getString("name", "Benim AI")!!)
    var persona by mutableStateOf(
        prefs.getString("persona", "Sen yardımsever, kısa ve net cevaplar veren Türkçe konuşan bir asistansın.")!!
    )
    var temperature by mutableStateOf(prefs.getFloat("temp", 0.8f))
    var modelName by mutableStateOf(prefs.getString("modelName", "")!!)
    private val isQwen get() = modelName.contains("qwen", ignoreCase = true)

    private var firstTurn = true

    init { if (engine.modelFile.exists()) loadModel() }

    fun saveSettings(name: String, p: String, t: Float) {
        aiName = name; persona = p; temperature = t
        prefs.edit().putString("name", name).putString("persona", p).putFloat("temp", t).apply()
        if (engine.isLoaded) resetChat()
    }

    private fun fileName(uri: Uri): String =
        getApplication<Application>().contentResolver.query(uri, null, null, null, null)?.use { c ->
            val i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (c.moveToFirst() && i >= 0) c.getString(i) else null
        } ?: uri.lastPathSegment ?: "model"

    fun importModel(uri: Uri) = viewModelScope.launch {
        val name = fileName(uri)
        if (!name.endsWith(".task") || name.contains("-web")) {
            status = "Bu dosya uygun değil: $name. Adında -web geçmeyen bir .task dosyası seç (Ayarlar > Model indirme rehberi)."
            return@launch
        }
        busy = true; status = "Model kopyalanıyor… (birkaç dakika sürebilir)"
        try {
            withContext(Dispatchers.IO) {
                val cr = getApplication<Application>().contentResolver
                val tmp = java.io.File(engine.modelFile.path + ".tmp")
                cr.openInputStream(uri)!!.use { i -> tmp.outputStream().use { o -> i.copyTo(o, 1 shl 20) } }
                engine.close()
                tmp.renameTo(engine.modelFile)
            }
            modelName = name
            prefs.edit().putString("modelName", name).apply()
            loadModel()
        } catch (e: Exception) {
            status = "Hata: ${e.message}"; busy = false
        }
    }

    private fun loadModel() = viewModelScope.launch {
        busy = true; status = "Model yükleniyor…"
        try {
            withContext(Dispatchers.Default) { engine.load(temperature) }
            modelReady = true; status = ""; firstTurn = true
        } catch (e: Exception) {
            modelReady = false; status = "Model yüklenemedi: ${e.message}"
        }
        busy = false
    }

    fun resetChat() {
        if (busy) return
        messages.clear(); firstTurn = true
        viewModelScope.launch(Dispatchers.Default) { engine.newSession(temperature) }
    }

    fun send(text: String) {
        if (text.isBlank() || busy || !modelReady) return
        messages.add(Msg(true, text))
        messages.add(Msg(false, ""))
        busy = true
        val sys = "$persona\nAdın: $aiName."
        val prompt = if (isQwen) {
            // Qwen (ChatML) sohbet şablonu
            (if (firstTurn) "<|im_start|>system\n$sys<|im_end|>\n" else "<|im_end|>\n") +
                "<|im_start|>user\n$text<|im_end|>\n<|im_start|>assistant\n"
        } else {
            // Gemma sohbet şablonu; kişilik ilk mesajla birlikte verilir.
            val user = if (firstTurn) "$sys\n\n$text" else text
            (if (firstTurn) "" else "<end_of_turn>\n") +
                "<start_of_turn>user\n$user<end_of_turn>\n<start_of_turn>model\n"
        }
        firstTurn = false
        val sb = StringBuilder()
        try {
            engine.generate(prompt) { part, done ->
                sb.append(part)
                viewModelScope.launch(Dispatchers.Main) {
                    messages[messages.lastIndex] = Msg(false, sb.toString().trim())
                    if (done) busy = false
                }
            }
        } catch (e: Exception) {
            messages[messages.lastIndex] = Msg(false, "Hata: ${e.message}")
            busy = false
        }
    }

    override fun onCleared() { engine.close() }
}

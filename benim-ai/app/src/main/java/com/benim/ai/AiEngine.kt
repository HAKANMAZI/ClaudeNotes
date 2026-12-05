package com.benim.ai

import android.content.Context
import com.google.common.util.concurrent.FutureCallback
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.MoreExecutors
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import com.google.mediapipe.tasks.genai.llminference.PromptTemplates
import java.io.File

/** Cihaz üzerinde (offline) çalışan LLM motoru. */
class AiEngine(private val context: Context) {
    private var llm: LlmInference? = null
    private var session: LlmInferenceSession? = null

    val modelFile: File get() = File(context.filesDir, "model.task")
    val isLoaded get() = llm != null

    /** GPU bazı telefonlarda takılıyor; varsayılan CPU. */
    fun load(temperature: Float, useGpu: Boolean) {
        close()
        val opts = LlmInference.LlmInferenceOptions.builder()
            .setModelPath(modelFile.absolutePath)
            .setMaxTokens(1024)
            .setMaxTopK(64)
            .setPreferredBackend(if (useGpu) LlmInference.Backend.GPU else LlmInference.Backend.CPU)
            .build()
        llm = LlmInference.createFromOptions(context, opts)
        newSession(temperature)
    }

    fun newSession(temperature: Float) {
        session?.close()
        // Sohbet şablonunu kendimiz yazıyoruz; motorun eklemesini kapat.
        val empty = PromptTemplates.builder()
            .setUserPrefix("").setUserSuffix("")
            .setModelPrefix("").setModelSuffix("")
            .setSystemPrefix("").setSystemSuffix("")
            .build()
        val so = LlmInferenceSession.LlmInferenceSessionOptions.builder()
            .setTemperature(temperature)
            .setTopK(40)
            .setTopP(0.95f)
            .setPromptTemplates(empty)
            .build()
        session = LlmInferenceSession.createFromOptions(llm!!, so)
    }

    /** Yanıtı parça parça üretir; hata olursa onError çağrılır. */
    fun generate(prompt: String, onPartial: (String, Boolean) -> Unit, onError: (Throwable) -> Unit) {
        val s = session ?: error("Model yüklü değil")
        s.addQueryChunk(prompt)
        val f = s.generateResponseAsync { partial, done -> onPartial(partial, done) }
        Futures.addCallback(f, object : FutureCallback<String> {
            override fun onSuccess(result: String?) {}
            override fun onFailure(t: Throwable) = onError(t)
        }, MoreExecutors.directExecutor())
    }

    fun cancel() = runCatching { session?.cancelGenerateResponseAsync() }

    fun close() {
        session?.close(); session = null
        llm?.close(); llm = null
    }
}

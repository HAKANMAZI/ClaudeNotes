package com.benim.ai

import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import java.io.File

/** Cihaz üzerinde (offline) çalışan LLM motoru. */
class AiEngine(private val context: Context) {
    private var llm: LlmInference? = null
    private var session: LlmInferenceSession? = null

    val modelFile: File get() = File(context.filesDir, "model.task")
    val isLoaded get() = llm != null

    fun load(temperature: Float) {
        close()
        val opts = LlmInference.LlmInferenceOptions.builder()
            .setModelPath(modelFile.absolutePath)
            .setMaxTokens(2048)
            .setMaxTopK(64)
            .build()
        llm = LlmInference.createFromOptions(context, opts)
        newSession(temperature)
    }

    fun newSession(temperature: Float) {
        session?.close()
        val so = LlmInferenceSession.LlmInferenceSessionOptions.builder()
            .setTemperature(temperature)
            .setTopK(40)
            .setTopP(0.95f)
            .build()
        session = LlmInferenceSession.createFromOptions(llm!!, so)
    }

    /** Yanıtı parça parça (stream) üretir. */
    fun generate(prompt: String, onPartial: (String, Boolean) -> Unit) {
        val s = session ?: error("Model yüklü değil")
        s.addQueryChunk(prompt)
        s.generateResponseAsync { partial, done -> onPartial(partial, done) }
    }

    fun close() {
        session?.close(); session = null
        llm?.close(); llm = null
    }
}

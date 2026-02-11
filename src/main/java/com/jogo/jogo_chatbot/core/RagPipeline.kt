package com.jogo.jogo_chatbot.core


import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.util.Log
import com.google.ai.edge.localagents.rag.chains.ChainConfig
import com.google.ai.edge.localagents.rag.chains.RetrievalAndInferenceChain
import com.google.ai.edge.localagents.rag.memory.DefaultSemanticTextMemory
import com.google.ai.edge.localagents.rag.memory.SqliteVectorStore
import com.google.ai.edge.localagents.rag.models.Embedder
import com.google.ai.edge.localagents.rag.models.GemmaEmbeddingModel
import com.google.ai.edge.localagents.rag.models.MediaPipeLlmBackend
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import com.google.ai.edge.localagents.rag.prompt.PromptBuilder
import com.google.ai.edge.localagents.rag.retrieval.RetrievalConfig
import com.google.ai.edge.localagents.rag.retrieval.RetrievalRequest
import com.google.common.collect.ImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import kotlin.jvm.optionals.getOrNull


class RagPipeline(private val application: Application) {

    companion object {
        private const val CHUNK_SEPARATOR = "<chunk_splitter>"

        // Download URLs from S3 (replace with your actual S3 URLs)
        private const val GEMMA_MODEL_URL = "https://github.com/Akeel-Senzmate/emg-chat-bot/releases/download/v1.0-models/gemma3-1b-it-int4.task"
        private const val EMBEDDING_MODEL_URL = "https://github.com/Akeel-Senzmate/emg-chat-bot/releases/download/v1.0-models/embeddinggemma-300M_seq256_mixed-precision.tflite"
        private const val TOKENIZER_MODEL_URL = "https://github.com/Akeel-Senzmate/emg-chat-bot/releases/download/v1.0-models/sentencepiece.model"

        private const val GEMMA_MODEL_FILE = "gemma3-1b-it-int4.task"
        private const val EMBEDDING_MODEL_FILE = "embeddinggemma-300M_seq256_mixed-precision.tflite"
        private const val TOKENIZER_MODEL_FILE = "sentencepiece.model"

        private const val COMPUTE_EMBEDDINGS_LOCALLY = true
        private const val USE_GPU_FOR_EMBEDDINGS = false

        private const val PROMPT_TEMPLATE: String =
            "You are an assistant for question-answering tasks. Here are the things I want to remember: {0} " +
                    "Use the things I want to remember, answer the following question the user has: {1}"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient()

    private val _downloadProgress = MutableStateFlow(0f)
    val downloadProgress: StateFlow<Float> = _downloadProgress

    private val _isDownloaded = MutableStateFlow(false)
    val isDownloaded: StateFlow<Boolean> = _isDownloaded

    private val _isInitialized = MutableStateFlow(false)
    val isInitialized: StateFlow<Boolean> = _isInitialized

    // ---------------- LLM ----------------
    private lateinit var mediaPipeLanguageModel: MediaPipeLlmBackend

    @Volatile
    private var embedder: Embedder<String>? = null

    private fun getEmbedder(): Embedder<String> {
        return embedder ?: synchronized(this) {
            embedder ?: GemmaEmbeddingModel(
                File(application.filesDir, EMBEDDING_MODEL_FILE).absolutePath,
                File(application.filesDir, TOKENIZER_MODEL_FILE).absolutePath,
                USE_GPU_FOR_EMBEDDINGS // GPU embeddings OFF for safety
            ).also { embedder = it }
        }
    }

    private lateinit var config: ChainConfig<String>
    private lateinit var retrievalAndInferenceChain: RetrievalAndInferenceChain

    init {
        scope.launch {
            downloadModel()
            initModelOnly()
            memorizeChunks(application.applicationContext,"jogo_context.txt")
            _isInitialized.value = true
        }
    }

    private suspend fun downloadModel() {
        val modelDownloads = listOf(
            Triple(GEMMA_MODEL_URL, GEMMA_MODEL_FILE, 529L * 1024 * 1024),      // 529 MB
            Triple(EMBEDDING_MODEL_URL, EMBEDDING_MODEL_FILE, 171L * 1024 * 1024),  // 171 MB
            Triple(TOKENIZER_MODEL_URL, TOKENIZER_MODEL_FILE, 4470000L)            // 4.47 MB
        )

        var totalDownloaded = 0L
        val totalSize = modelDownloads.sumOf { it.third }

        modelDownloads.forEach { (url, filename, fileSize) ->
            val file = File(application.applicationContext.filesDir, filename)
            if (!file.exists() || file.length() < fileSize * 0.95) {
                downloadFile(url, file) { bytesRead ->
                    totalDownloaded += bytesRead
                    _downloadProgress.value = totalDownloaded.toFloat() / totalSize
                }
            } else {
                totalDownloaded += file.length()
                _downloadProgress.value = totalDownloaded.toFloat() / totalSize
            }
        }

        _isDownloaded.value = true
    }

    private suspend fun downloadFile(url: String, targetFile: File, onProgress: (Long) -> Unit) {
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
                    .build()

                val response = client.newCall(request).execute()

                // Manual handling - no .use{}
                if (!response.isSuccessful) {
                    Log.e("TAG", "HTTP ERROR ${response.code}")
                    response.close()
                    return@withContext
                }

                val body = response.body ?: run {
                    Log.e("TAG", "No body")
                    response.close()
                    return@withContext
                }

                val input = body.byteStream()

                targetFile.outputStream().buffered().use { output ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val bytesRead = input.read(buffer)
                        if (bytesRead == -1) break

                        output.write(buffer, 0, bytesRead)
                        onProgress(bytesRead.toLong())
                    }
                }

                input.close()
                body.close()
                response.close()

            } catch (e: Exception) {
                Log.e("TAG", "Download exception:", e)
                throw e
            }
        }
    }

    private fun initModelOnly() {
        if (!_isDownloaded.value) return

        val llmFile = File(application.filesDir, GEMMA_MODEL_FILE)
        require(llmFile.exists())

        val options = LlmInference.LlmInferenceOptions.builder()
            .setModelPath(llmFile.absolutePath)
            .setPreferredBackend(selectBackend())
            .setMaxTokens(1024)
            .build()

        val sessionOptions =
            LlmInferenceSession.LlmInferenceSessionOptions.builder()
                .setTemperature(1.0f)
                .setTopP(0.95f)
                .setTopK(64)
                .build()

        mediaPipeLanguageModel = MediaPipeLlmBackend(
            application.applicationContext,
            options,
            sessionOptions
        )

        config = ChainConfig.create(
            mediaPipeLanguageModel,
            PromptBuilder(PROMPT_TEMPLATE),
            DefaultSemanticTextMemory(
                SqliteVectorStore(768),
                getEmbedder()
            )
        )

        retrievalAndInferenceChain = RetrievalAndInferenceChain(config)

        mediaPipeLanguageModel.initialize().get()
    }


    private fun selectBackend(): LlmInference.Backend {
        val am =
            application.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)

        return if (info.totalMem >= 6L * 1024 * 1024 * 1024) {
            LlmInference.Backend.GPU
        } else {
            LlmInference.Backend.CPU
        }
    }

    private fun memorizeChunks(context: Context, filename: String) {
        // BufferedReader is needed to read the *.txt file
        // Create and Initialize BufferedReader
        val reader = BufferedReader(InputStreamReader(context.assets.open(filename)))

        val sb = StringBuilder()
        val texts = mutableListOf<String>()
        generateSequence { reader.readLine() }
            .forEach { line ->
                if (line.startsWith(CHUNK_SEPARATOR)) {
                    if (sb.isNotEmpty()) {
                        val chunk = sb.toString()
                        texts.add(chunk)
                    }
                    sb.clear()
                    sb.append(line.removePrefix(CHUNK_SEPARATOR).trim())
                } else {
                    sb.append(" ")
                    sb.append(line)
                }
            }
        if (sb.isNotEmpty()) {
            texts.add(sb.toString())
        }
        reader.close()
        if (texts.isNotEmpty()) {
            return memorize(texts)
        }
    }

    private fun memorize(facts: List<String>) {
        val future = config.semanticMemory.getOrNull()?.recordBatchedMemoryItems(ImmutableList.copyOf(facts))
        future?.get() ?: false
    }

    suspend fun generateResponse(prompt: String): String = coroutineScope {
        require(_isInitialized.value)

        val request = RetrievalRequest.create(
            prompt,
            RetrievalConfig.create(
                3,
                0.0f,
                RetrievalConfig.TaskType.QUESTION_ANSWERING
            )
        )

        retrievalAndInferenceChain.invoke(request, null).await().text
    }

    private fun isVectorStorePopulated(): Boolean =
        File(application.filesDir, "vector.flag").exists()

    private fun markVectorStorePopulated() {
        File(application.filesDir, "vector.flag").createNewFile()
    }
}
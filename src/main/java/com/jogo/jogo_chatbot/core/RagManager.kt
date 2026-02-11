package com.jogo.jogo_chatbot.core


import android.app.Application
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

class RagManager(val application: Application) {
    private val ragPipeline = RagPipeline(application) // initialized immediately
    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady

    /**
     * Query the chatbot
     */
    suspend fun getAnswer(userQuery: String): String {
        return withContext(Dispatchers.IO) {
            ragPipeline.generateResponse(userQuery)
        }
    }

    fun getDownloadProgress(): StateFlow<Float> = ragPipeline.downloadProgress

    fun getDownloadStatus(): StateFlow<Boolean> = ragPipeline.isDownloaded

    fun getInitializedStatus(): StateFlow<Boolean> = ragPipeline.isInitialized
}

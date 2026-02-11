package com.jogo.jogo_chatbot

import androidx.activity.ComponentActivity
import com.jogo.jogo_chatbot.core.RagManager
import com.jogo.jogo_chatbot.ui.chat.ChatOverlayHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object ChatBot {
    private lateinit var ragManager: RagManager

    fun attachChatBot(activity: ComponentActivity){
        ChatOverlayHost(activity).attach()

        // Initialize RAG manager with application context
        require(!::ragManager.isInitialized) { "ChatBot already attached" }
        ragManager = RagManager(activity.application)
    }
}
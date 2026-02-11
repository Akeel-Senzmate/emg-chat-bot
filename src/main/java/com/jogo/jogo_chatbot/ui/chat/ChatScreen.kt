package com.jogo.jogo_chatbot.ui.chat

import android.app.Application
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.jogo.jogo_chatbot.R
import com.jogo.jogo_chatbot.core.RagManager
import com.jogo.jogo_chatbot.ui.components.VoiceChatManager

@Composable
fun ChatScreen(application: Application) {
    var isChatOpen by remember { mutableStateOf(false) }
    val noRippleInteraction = remember { MutableInteractionSource() }
    val coroutineScope = rememberCoroutineScope()

    // Create the voice manager once
    val voiceManager = remember {
        VoiceChatManager(application, coroutineScope)
    }

    // Create the rag manager once
    val ragManager = remember { RagManager(application) }

    Box (modifier = Modifier.fillMaxSize()){

        if (isChatOpen) {
            ChatWindow(
                onClose = { isChatOpen = false },
                modifier = Modifier
                    .align(Alignment.BottomCenter),
                manager = voiceManager,
                ragManager = ragManager
            )
        }

        FloatingActionButton(
            onClick = { isChatOpen = true },
            containerColor = Color.Transparent,
            elevation = FloatingActionButtonDefaults.elevation(
                defaultElevation = 0.dp,
                pressedElevation = 0.dp,
                hoveredElevation = 0.dp,
                focusedElevation = 0.dp
            ),
            interactionSource = noRippleInteraction,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) {
            Image(
                painter = painterResource(id = if (isChatOpen) R.drawable.chat_icon_opened else R.drawable.chat_icon_closed),
                contentDescription = "Chat button",
            )
        }
    }
}

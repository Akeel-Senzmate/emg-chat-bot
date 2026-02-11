package com.jogo.jogo_chatbot.ui.chat

import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.children
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

class ChatOverlayHost(
    private val activity: ComponentActivity
) {
    private var isAttached = false

    fun attach() {
        if (isAttached) return
        isAttached = true

        val rootView = activity.findViewById<ViewGroup>(android.R.id.content)

        val composeView = ComposeView(activity).apply {
            setViewTreeLifecycleOwner(activity)
            setViewTreeViewModelStoreOwner(activity)
            setViewTreeSavedStateRegistryOwner(activity)

            setContent {
                ChatScreen(activity.application) // floating button + chat window
            }
        }

        rootView.addView(
            composeView,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
    }

    fun detach() {
        val rootView = activity.findViewById<ViewGroup>(android.R.id.content)
        rootView.children
            .filterIsInstance<ComposeView>()
            .firstOrNull { it.parent == rootView }
            ?.let { rootView.removeView(it) }

        isAttached = false
    }
}

package com.lwwzh.edgemind.di

import android.content.Context
import com.lwwzh.edgemind.core.data.AttachmentRepository
import com.lwwzh.edgemind.core.data.ChatRepository
import com.lwwzh.edgemind.core.data.SettingsRepository
import com.lwwzh.edgemind.core.inference.JniLlamaEngine
import com.lwwzh.edgemind.core.inference.LlmEngine
import com.lwwzh.edgemind.core.models.ModelRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Manual dependency container, created once at application scope.
 * The [LlmEngine] lives here so the loaded model survives navigation and rotation.
 */
class AppContainer(context: Context) {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settingsRepository: SettingsRepository = SettingsRepository(context)
    val chatRepository: ChatRepository = ChatRepository(context)
    val attachmentRepository: AttachmentRepository = AttachmentRepository(context)
    val modelRepository: ModelRepository = ModelRepository(context)
    val llmEngine: LlmEngine = JniLlamaEngine(context)

    init {
        appScope.launch {
            chatRepository.load()
            modelRepository.refreshLocalModels()
        }
    }
}

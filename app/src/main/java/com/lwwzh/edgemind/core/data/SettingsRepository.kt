package com.lwwzh.edgemind.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lwwzh.edgemind.core.inference.GenerationParams
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AppSettings(
    val systemPrompt: String = "You are EdgeMind, a helpful assistant running entirely on-device. " +
        "Answer clearly and concisely.",
    val temperature: Float = 0.7f,
    val topP: Float = 0.95f,
    val topK: Int = 40,
    val repeatPenalty: Float = 1.1f,
    val maxTokens: Int = 1024,
    /** Applied when a model is (re)loaded. */
    val contextSize: Int = 4096,
    /** 0 = automatic (cores - 1). Applied when a model is (re)loaded. */
    val threadCount: Int = 0,
    val activeModelPath: String? = null,
    /** Primary file of the last loaded ASR package; null when none was loaded. */
    val activeAsrModelPath: String? = null,
    /** Primary file of the last loaded TTS package; null when none was loaded. */
    val activeTtsModelPath: String? = null,
    /** Built-in voice id for the loaded TTS family; null = model default. */
    val ttsVoice: String? = null,
    val ttsSpeed: Float = 1.0f,
    /** Primary weights file of the last loaded image model; null when none was loaded. */
    val activeSdModelPath: String? = null,
    /** Last-used image generation defaults (Visual Studio → Image). */
    val sdWidth: Int = 512,
    val sdHeight: Int = 512,
    val sdSteps: Int = 20,
    val sdCfg: Float = 7.0f,
    /** -1 = random seed per generation; >= 0 = fixed seed. */
    val sdSeed: Long = -1L,
    /** SdSampler wire name of the last-used sampler. */
    val sdSampler: String = "euler_a",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
) {
    fun generationParams(): GenerationParams = GenerationParams(
        temperature = temperature,
        topP = topP,
        topK = topK,
        repeatPenalty = repeatPenalty,
        maxTokens = maxTokens,
    )
}

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "edgemind_settings")

class SettingsRepository(context: Context) {

    private val dataStore = context.applicationContext.dataStore

    val settings: Flow<AppSettings> = dataStore.data.map { prefs -> prefs.toAppSettings() }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        dataStore.edit { prefs ->
            val current = prefs.toAppSettings()
            val next = transform(current)
            prefs[KEY_SYSTEM_PROMPT] = next.systemPrompt
            prefs[KEY_TEMPERATURE] = next.temperature
            prefs[KEY_TOP_P] = next.topP
            prefs[KEY_TOP_K] = next.topK
            prefs[KEY_REPEAT_PENALTY] = next.repeatPenalty
            prefs[KEY_MAX_TOKENS] = next.maxTokens
            prefs[KEY_CONTEXT_SIZE] = next.contextSize
            prefs[KEY_THREAD_COUNT] = next.threadCount
            if (next.activeModelPath == null) {
                prefs.remove(KEY_ACTIVE_MODEL)
            } else {
                prefs[KEY_ACTIVE_MODEL] = next.activeModelPath
            }
            if (next.activeAsrModelPath == null) {
                prefs.remove(KEY_ACTIVE_ASR_MODEL)
            } else {
                prefs[KEY_ACTIVE_ASR_MODEL] = next.activeAsrModelPath
            }
            if (next.activeTtsModelPath == null) {
                prefs.remove(KEY_ACTIVE_TTS_MODEL)
            } else {
                prefs[KEY_ACTIVE_TTS_MODEL] = next.activeTtsModelPath
            }
            if (next.ttsVoice == null) {
                prefs.remove(KEY_TTS_VOICE)
            } else {
                prefs[KEY_TTS_VOICE] = next.ttsVoice
            }
            prefs[KEY_TTS_SPEED] = next.ttsSpeed
            if (next.activeSdModelPath == null) {
                prefs.remove(KEY_ACTIVE_SD_MODEL)
            } else {
                prefs[KEY_ACTIVE_SD_MODEL] = next.activeSdModelPath
            }
            prefs[KEY_SD_WIDTH] = next.sdWidth
            prefs[KEY_SD_HEIGHT] = next.sdHeight
            prefs[KEY_SD_STEPS] = next.sdSteps
            prefs[KEY_SD_CFG] = next.sdCfg
            prefs[KEY_SD_SEED] = next.sdSeed
            prefs[KEY_SD_SAMPLER] = next.sdSampler
            prefs[KEY_THEME_MODE] = next.themeMode.name
            prefs[KEY_DYNAMIC_COLOR] = next.dynamicColor
        }
    }

    private fun Preferences.toAppSettings(): AppSettings = AppSettings(
        systemPrompt = this[KEY_SYSTEM_PROMPT] ?: AppSettings().systemPrompt,
        temperature = this[KEY_TEMPERATURE] ?: 0.7f,
        topP = this[KEY_TOP_P] ?: 0.95f,
        topK = this[KEY_TOP_K] ?: 40,
        repeatPenalty = this[KEY_REPEAT_PENALTY] ?: 1.1f,
        maxTokens = this[KEY_MAX_TOKENS] ?: 1024,
        contextSize = this[KEY_CONTEXT_SIZE] ?: 4096,
        threadCount = this[KEY_THREAD_COUNT] ?: 0,
        activeModelPath = this[KEY_ACTIVE_MODEL],
        activeAsrModelPath = this[KEY_ACTIVE_ASR_MODEL],
        activeTtsModelPath = this[KEY_ACTIVE_TTS_MODEL],
        ttsVoice = this[KEY_TTS_VOICE],
        ttsSpeed = this[KEY_TTS_SPEED] ?: 1.0f,
        activeSdModelPath = this[KEY_ACTIVE_SD_MODEL],
        sdWidth = this[KEY_SD_WIDTH] ?: 512,
        sdHeight = this[KEY_SD_HEIGHT] ?: 512,
        sdSteps = this[KEY_SD_STEPS] ?: 20,
        sdCfg = this[KEY_SD_CFG] ?: 7.0f,
        sdSeed = this[KEY_SD_SEED] ?: -1L,
        sdSampler = this[KEY_SD_SAMPLER] ?: "euler_a",
        themeMode = runCatching {
            ThemeMode.valueOf(this[KEY_THEME_MODE] ?: ThemeMode.SYSTEM.name)
        }.getOrDefault(ThemeMode.SYSTEM),
        dynamicColor = this[KEY_DYNAMIC_COLOR] ?: true,
    )

    private companion object {
        val KEY_SYSTEM_PROMPT = stringPreferencesKey("system_prompt")
        val KEY_TEMPERATURE = floatPreferencesKey("temperature")
        val KEY_TOP_P = floatPreferencesKey("top_p")
        val KEY_TOP_K = intPreferencesKey("top_k")
        val KEY_REPEAT_PENALTY = floatPreferencesKey("repeat_penalty")
        val KEY_MAX_TOKENS = intPreferencesKey("max_tokens")
        val KEY_CONTEXT_SIZE = intPreferencesKey("context_size")
        val KEY_THREAD_COUNT = intPreferencesKey("thread_count")
        val KEY_ACTIVE_MODEL = stringPreferencesKey("active_model_path")
        val KEY_ACTIVE_ASR_MODEL = stringPreferencesKey("active_asr_model_path")
        val KEY_ACTIVE_TTS_MODEL = stringPreferencesKey("active_tts_model_path")
        val KEY_TTS_VOICE = stringPreferencesKey("tts_voice")
        val KEY_TTS_SPEED = floatPreferencesKey("tts_speed")
        val KEY_ACTIVE_SD_MODEL = stringPreferencesKey("active_sd_model_path")
        val KEY_SD_WIDTH = intPreferencesKey("sd_width")
        val KEY_SD_HEIGHT = intPreferencesKey("sd_height")
        val KEY_SD_STEPS = intPreferencesKey("sd_steps")
        val KEY_SD_CFG = floatPreferencesKey("sd_cfg")
        val KEY_SD_SEED = longPreferencesKey("sd_seed")
        val KEY_SD_SAMPLER = stringPreferencesKey("sd_sampler")
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
    }
}

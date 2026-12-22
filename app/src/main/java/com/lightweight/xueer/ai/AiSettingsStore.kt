package com.lightweight.xueer.ai

import android.content.Context

class AiSettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("xueer_ai_prefs", Context.MODE_PRIVATE)

    fun getApiKey(): String = prefs.getString(KEY_API_KEY, "")?.trim().orEmpty()

    fun getModel(): String = prefs.getString(KEY_MODEL, DEFAULT_MODEL)?.trim()
        .takeIf { !it.isNullOrBlank() } ?: DEFAULT_MODEL

    fun save(apiKey: String, model: String) {
        val cleanModel = model.trim().ifBlank { DEFAULT_MODEL }
        prefs.edit()
            .putString(KEY_API_KEY, apiKey.trim())
            .putString(KEY_MODEL, cleanModel)
            .apply()
    }

    companion object {
        private const val KEY_API_KEY = "gemini_api_key"
        private const val KEY_MODEL = "gemini_model"
        const val DEFAULT_MODEL = "gemini-2.5-flash"
    }
}

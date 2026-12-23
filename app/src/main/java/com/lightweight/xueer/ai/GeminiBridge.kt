package com.lightweight.xueer.ai

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri

enum class BridgeJsonKind {
    TIMETABLE,
    BLACKBOARD,
    UNKNOWN
}

object GeminiBridge {

    private const val GEMINI_PACKAGE = "com.google.android.apps.bard"

    /**
     * 複製完整 Prompt 到剪貼簿，並以 Android 原生分享將照片直接送往 Gemini App（若未安裝則開啟系統分享列）。
     */
    fun sharePhotoAndCopyPrompt(
        context: Context,
        imageUri: Uri,
        prompt: String
    ): Boolean {
        copyTextToClipboard(context, prompt)

        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_STREAM, imageUri)
            putExtra(Intent.EXTRA_TEXT, prompt)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        // 優先直開手機上的 Gemini App
        val geminiIntent = Intent(baseIntent).apply { `package` = GEMINI_PACKAGE }
        val pm = context.packageManager
        return runCatching {
            if (geminiIntent.resolveActivity(pm) != null) {
                context.startActivity(geminiIntent)
            } else {
                val chooser = Intent.createChooser(baseIntent, "選擇 Gemini App 傳送照片").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
            }
            true
        }.getOrDefault(false)
    }

    /**
     * 純文字版跳轉（用於將已同步的明倫高中段考範圍公告直接送給 Gemini 解析成日曆排程）。
     */
    fun shareTextAndCopyPrompt(context: Context, prompt: String): Boolean {
        copyTextToClipboard(context, prompt)
        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, prompt)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val geminiIntent = Intent(baseIntent).apply { `package` = GEMINI_PACKAGE }
        val pm = context.packageManager
        return runCatching {
            if (geminiIntent.resolveActivity(pm) != null) {
                context.startActivity(geminiIntent)
            } else {
                val chooser = Intent.createChooser(baseIntent, "選擇 Gemini App 解析範圍").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
            }
            true
        }.getOrDefault(false)
    }

    fun copyTextToClipboard(context: Context, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText("Xueer AI Prompt", text))
    }

    fun readClipboardText(context: Context): String? {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
        val clip = cm.primaryClip ?: return null
        if (clip.itemCount <= 0) return null
        return clip.getItemAt(0)?.coerceToText(context)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun detectJsonKind(rawText: String?): BridgeJsonKind {
        if (rawText.isNullOrBlank()) return BridgeJsonKind.UNKNOWN
        val extracted = GeminiVisionClient.extractJsonObject(rawText) ?: return BridgeJsonKind.UNKNOWN
        return when {
            extracted.contains("\"detected_items\"") -> BridgeJsonKind.BLACKBOARD
            extracted.contains("\"slots\"") -> BridgeJsonKind.TIMETABLE
            extracted.contains("\"events\"") -> BridgeJsonKind.BLACKBOARD
            else -> BridgeJsonKind.UNKNOWN
        }
    }
}

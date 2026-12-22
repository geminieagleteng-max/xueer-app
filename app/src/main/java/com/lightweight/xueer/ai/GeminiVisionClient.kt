package com.lightweight.xueer.ai

import android.graphics.Bitmap
import android.util.Base64
import com.lightweight.xueer.model.StudyEvent
import com.lightweight.xueer.model.StudyEventType
import com.lightweight.xueer.model.TimetableSlot
import com.lightweight.xueer.model.XueerDateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.max
import kotlin.math.roundToInt

object GeminiVisionClient {

    suspend fun parseTimetableFromPhoto(
        apiKey: String,
        model: String,
        bitmap: Bitmap
    ): Result<List<TimetableSlot>> = withContext(Dispatchers.IO) {
        runCatching {
            val prompt = """
                你是台灣高中課表辨識助手。請仔細閱讀這張課表照片，辨識週一到週五（dayOfWeek: 1=週一, 2=週二, 3=週三, 4=週四, 5=週五）第 1 節到第 8 節（period: 1..8）的課程。
                請忽略早自習、朝會、午休、打掃時間，空白節次不要輸出。
                請以繁體中文回傳嚴格的 JSON 物件，格式如下：
                {
                  "slots": [
                    {
                      "dayOfWeek": 1,
                      "period": 1,
                      "subject": "科目簡稱（例如 國文、數學、英文、物理、體育）",
                      "room": "教室或老師（若課表沒寫則填 \"\"）",
                      "note": ""
                    }
                  ]
                }
            """.trimIndent()

            val jsonText = callGeminiVisionJson(apiKey, model, prompt, bitmap)
            val root = JSONObject(jsonText)
            val arr = root.optJSONArray("slots") ?: JSONArray()
            val result = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val day = obj.optInt("dayOfWeek", 0)
                    val period = obj.optInt("period", 0)
                    val subject = obj.optString("subject", "").trim()
                    if (day in 1..5 && period in 1..8 && subject.isNotEmpty()) {
                        add(
                            TimetableSlot(
                                dayOfWeek = day,
                                period = period,
                                subject = subject,
                                room = obj.optString("room", "").trim(),
                                note = obj.optString("note", "").trim()
                            )
                        )
                    }
                }
            }
            if (result.isEmpty()) {
                error("未能從照片中辨識出課表內容，請確認照片清晰且包含星期與節次")
            }
            result
        }
    }

    suspend fun parseStudyEventsFromPhoto(
        apiKey: String,
        model: String,
        bitmap: Bitmap,
        referenceDateKey: String
    ): Result<List<StudyEvent>> = withContext(Dispatchers.IO) {
        runCatching {
            val displayRef = XueerDateUtils.formatDisplayDate(referenceDateKey)
            val prompt = """
                你是台灣高中生的學習排程助手。
                今天（基準日）是 $referenceDateKey（$displayRef）。
                請仔細閱讀這張照片（可能是黑板上的小考／作業公告、段考考程表、聯絡簿或考卷通知），擷取其中所有「小考、段考、作業或報告」項目。
                如果照片中寫的是相對日期（例如「明天」「週四」「下週一」「12/25」），請依照基準日 $referenceDateKey 推算成精確的 YYYY-MM-DD 格式；若完全沒寫日期則預設填入 $referenceDateKey。
                請以繁體中文回傳嚴格的 JSON 物件，格式如下：
                {
                  "events": [
                    {
                      "title": "簡短明確的考試或作業內容（例如 英文 Unit 5 單字小考、數學習作 3-2）",
                      "subject": "科目名稱（例如 英文、數學、國文、物理，若無則填 \"\"）",
                      "type": "只能是 HOMEWORK, QUIZ, EXAM, REPORT 之一（小考=QUIZ, 段考/期中考/模擬考=EXAM, 作業/習作=HOMEWORK, 報告=REPORT）",
                      "dateKey": "YYYY-MM-DD",
                      "note": "範圍或補充備註（若無則填 \"\"）"
                    }
                  ]
                }
            """.trimIndent()

            val jsonText = callGeminiVisionJson(apiKey, model, prompt, bitmap)
            val root = JSONObject(jsonText)
            val arr = root.optJSONArray("events") ?: JSONArray()
            val result = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title", "").trim()
                    val subject = obj.optString("subject", "").trim()
                    if (title.isEmpty() && subject.isEmpty()) continue
                    val type = StudyEventType.fromNameOrDefault(obj.optString("type", "QUIZ").trim().uppercase())
                    val rawDate = obj.optString("dateKey", referenceDateKey).trim()
                    val validDate = if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(rawDate)) rawDate else referenceDateKey
                    add(
                        StudyEvent(
                            title = title.ifBlank { "$subject ${type.label}" },
                            subject = subject,
                            type = type,
                            dateKey = validDate,
                            note = obj.optString("note", "").trim()
                        )
                    )
                }
            }
            if (result.isEmpty()) {
                error("未能從照片中辨識出小考或作業項目，請確認文字清晰後再試")
            }
            result
        }
    }

    private fun callGeminiVisionJson(
        apiKey: String,
        model: String,
        prompt: String,
        bitmap: Bitmap
    ): String {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            error("請先點右上角 AI 圖示設定 Gemini API Key")
        }
        val cleanModel = model.trim().ifBlank { AiSettingsStore.DEFAULT_MODEL }

        val parts = JSONArray().apply {
            put(JSONObject().put("text", prompt))
            put(imagePart(bitmap))
        }

        val requestBody = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", parts)
                )
            )
            put(
                "generationConfig",
                JSONObject()
                    .put("temperature", 0.15)
                    .put("responseMimeType", "application/json")
            )
        }

        val encodedKey = URLEncoder.encode(cleanKey, "UTF-8")
        val endpoint =
            "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent?key=$encodedKey"

        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }

        return try {
            conn.outputStream.use { os ->
                os.write(requestBody.toString().toByteArray(Charsets.UTF_8))
            }

            val code = conn.responseCode
            val responseText = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                .orEmpty()

            if (code !in 200..299) {
                val serverMsg = runCatching {
                    JSONObject(responseText).optJSONObject("error")?.optString("message").orEmpty()
                }.getOrDefault("")
                val friendly = when (code) {
                    400, 401, 403 -> "API Key 無效或權限不足（HTTP $code）"
                    404 -> "找不到模型「$cleanModel」，請在 AI 設定確認模型名稱"
                    429 -> "Gemini 免費額度暫時達上限，請稍等一下再試"
                    else -> "AI 連線失敗（HTTP $code）"
                }
                error(if (serverMsg.isNotBlank()) "$friendly：$serverMsg" else friendly)
            }

            extractTextContent(responseText)
        } finally {
            conn.disconnect()
        }
    }

    private fun imagePart(bitmap: Bitmap): JSONObject {
        val scaled = downscaleForApi(bitmap, maxDim = 1600)
        val baos = ByteArrayOutputStream()
        try {
            scaled.compress(Bitmap.CompressFormat.JPEG, 86, baos)
        } finally {
            if (scaled != bitmap) scaled.recycle()
        }
        val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        return JSONObject().put(
            "inline_data",
            JSONObject()
                .put("mime_type", "image/jpeg")
                .put("data", b64)
        )
    }

    private fun downscaleForApi(src: Bitmap, maxDim: Int): Bitmap {
        val maxSide = max(src.width, src.height)
        if (maxSide <= maxDim) return src
        val scale = maxDim.toFloat() / maxSide.toFloat()
        val w = (src.width * scale).roundToInt().coerceAtLeast(1)
        val h = (src.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, w, h, true)
    }

    private fun extractTextContent(rawJson: String): String {
        val root = JSONObject(rawJson)
        val candidates = root.optJSONArray("candidates")
            ?: error("AI 未回傳結果，請重試")
        val first = candidates.optJSONObject(0)
            ?: error("AI 回傳內容為空，請重試")
        val parts = first.optJSONObject("content")?.optJSONArray("parts")
            ?: error("AI 回傳格式異常")

        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val t = parts.optJSONObject(i)?.optString("text", "").orEmpty()
            if (t.isNotBlank()) sb.append(t)
        }
        return sb.toString()
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
    }
}

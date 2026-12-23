package com.lightweight.xueer.ai

import android.graphics.Bitmap
import android.util.Base64
import com.lightweight.xueer.model.DetectedExamCandidate
import com.lightweight.xueer.model.DetectionConfidence
import com.lightweight.xueer.model.StudyEventType
import com.lightweight.xueer.model.SubjectProfile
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

    fun buildTimetablePrompt(): String = """
        你是台灣高中課表辨識助手。請仔細閱讀這張課表照片，辨識週一到週五（dayOfWeek: 1=週一, 2=週二, 3=週三, 4=週四, 5=週五）第 1 節到第 8 節（period: 1..8）的課程。
        請忽略早自習、朝會、午休、打掃時間，空白節次不要輸出。
        請只輸出一個合法的 JSON 物件（不要加上多餘解釋文字，方便直接複製貼回《學而》App），格式如下：
        ```json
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
        ```
    """.trimIndent()

    fun buildBlackboardPrompt(
        referenceDateKey: String,
        subjectProfiles: List<SubjectProfile>,
        schoolScopeSummary: String = ""
    ): String {
        val weekday = XueerDateUtils.weekdayLabelOf(referenceDateKey)
        val profilesJson = JSONArray().apply {
            subjectProfiles.forEach { p ->
                put(
                    JSONObject().apply {
                        put("canonical_subject", p.canonicalSubject)
                        put("subject_aliases", JSONArray(p.aliases))
                        put("material_name", p.materialName)
                        put("rubric_type", p.rubricType.name.lowercase())
                    }
                )
            }
        }.toString()

        val schoolBlock = if (schoolScopeSummary.isNotBlank()) {
            "\n- 學校最新段考／各科範圍參考：\n$schoolScopeSummary\n"
        } else {
            ""
        }

        return """
            你是一個專為台灣高中生設計的「黑板考試與作業範圍辨識引擎」。
            請從照片中萃取出所有「考試／小考／段考／作業／報告」項目，並對照「學生書包字典」補全簡稱與教材名稱。
            請嚴格遵守規則：
            1. 過濾雜訊：忽略值日生、打掃工作、班費、社團雜項公告。
            2. 相對日期換算：以今天日期與星期為唯一基準，將「明天」、「週五」、「12/25」換算為 YYYY-MM-DD；無法判斷時填 null，嚴禁瞎猜。
            3. 簡稱對照：優先比對 subject_aliases 並補全 canonical_subject 與 material_name；找不到時保留原始簡稱並標記 confidence 為 "low"。
            4. 請只輸出一個合法的 JSON 物件（不要加上多餘解釋文字，方便直接複製貼回《學而》App）。

            【系統上下文】
            - 今天日期：$referenceDateKey（$weekday）
            - 學生書包字典（JSON）：
            $profilesJson$schoolBlock

            【輸出格式】
            ```json
            {
              "detected_items": [
                {
                  "raw_ocr_text": "黑板上的原始字句（例如：週五 英雜 U3）",
                  "canonical_subject": "對照後的標準科目",
                  "resolved_material": "補全後的教材名稱（無對應則填 \"\"）",
                  "scope_detail": "單元或頁數範圍（例如：Unit 3）",
                  "type": "只能是 HOMEWORK, QUIZ, EXAM, REPORT 之一",
                  "exam_date": "YYYY-MM-DD 或 null",
                  "confidence": "high | medium | low",
                  "needs_review_reason": "若非 high，簡述不確定的原因（否則填 \"\"）"
                }
              ]
            }
            ```
        """.trimIndent()
    }

    fun buildSchoolScopeNoticePrompt(
        schoolName: String,
        noticeTitle: String,
        scopeText: String,
        referenceDateKey: String,
        subjectProfiles: List<SubjectProfile>
    ): String {
        val weekday = XueerDateUtils.weekdayLabelOf(referenceDateKey)
        val profilesJson = JSONArray().apply {
            subjectProfiles.forEach { p ->
                put(
                    JSONObject().apply {
                        put("canonical_subject", p.canonicalSubject)
                        put("material_name", p.materialName)
                    }
                )
            }
        }.toString()

        return """
            請將以下「$schoolName」教務處公告的段考考程與範圍文字，整理成《學而》App 可直接匯入的 JSON 物件（每個科目一筆，type 填 EXAM）。
            今天日期：$referenceDateKey（$weekday）。請將民國年或月/日換算成 YYYY-MM-DD，無法確定則填 null。
            請只輸出一個合法的 JSON 程式碼區塊，不要多餘文字。

            【學生書包參考】
            $profilesJson

            【公告標題】$noticeTitle
            【公告與 PDF 萃取內容】
            $scopeText

            【輸出格式】
            ```json
            {
              "detected_items": [
                {
                  "raw_ocr_text": "原始考程與範圍片段",
                  "canonical_subject": "科目名稱（如 國文、英文、數學）",
                  "resolved_material": "對應教材（若無填 \"\"）",
                  "scope_detail": "考試範圍（例：L1-L4、雜誌 12月號）",
                  "type": "EXAM",
                  "exam_date": "YYYY-MM-DD 或 null",
                  "confidence": "high",
                  "needs_review_reason": ""
                }
              ]
            }
            ```
        """.trimIndent()
    }

    /**
     * 從可能包含中文開場白與 Markdown code fence 的 Gemini 回覆中，安全萃取出 JSON 物件字串。
     */
    fun extractJsonObject(rawText: String): String? {
        val trimmed = rawText.trim()
        val fenceRegex = Regex("```(?:json)?\\s*(\\{[\\s\\S]*?\\})\\s*```", RegexOption.IGNORE_CASE)
        val fenced = fenceRegex.find(trimmed)?.groupValues?.getOrNull(1)?.trim()
        if (!fenced.isNullOrBlank()) return fenced

        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        if (start >= 0 && end > start) {
            return trimmed.substring(start, end + 1).trim()
        }
        return null
    }

    fun parseTimetableJson(rawText: String): Result<List<TimetableSlot>> = runCatching {
        val jsonText = extractJsonObject(rawText)
            ?: error("找不到合法的課表 JSON 格式，請確認已完整複製 Gemini 的回覆")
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
            error("未能從 JSON 解析出課表內容，請確認回覆包含 slots 欄位")
        }
        result
    }

    fun parseBlackboardJson(rawText: String): Result<List<DetectedExamCandidate>> = runCatching {
        val jsonText = extractJsonObject(rawText)
            ?: error("找不到合法的小考／作業 JSON 格式，請確認已完整複製 Gemini 的回覆")
        val root = JSONObject(jsonText)
        val arr = root.optJSONArray("detected_items")
            ?: root.optJSONArray("events")
            ?: JSONArray()

        val result = buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val rawOcr = obj.optString("raw_ocr_text", "").trim()
                val canonical = obj.optString("canonical_subject", obj.optString("subject", "")).trim()
                val scope = obj.optString("scope_detail", obj.optString("title", "")).trim()
                if (rawOcr.isEmpty() && canonical.isEmpty() && scope.isEmpty()) continue

                val rawMaterial = if (obj.isNull("resolved_material")) "" else obj.optString("resolved_material", "").trim()
                val rawDate = when {
                    obj.has("exam_date") && !obj.isNull("exam_date") -> obj.optString("exam_date", "").trim()
                    obj.has("dateKey") && !obj.isNull("dateKey") -> obj.optString("dateKey", "").trim()
                    else -> ""
                }
                val validDate = if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(rawDate)) rawDate else null
                val rawReason = if (obj.isNull("needs_review_reason")) "" else obj.optString("needs_review_reason", "").trim()
                var confidence = DetectionConfidence.fromNameOrDefault(obj.optString("confidence", "medium"))
                if (validDate == null && confidence == DetectionConfidence.HIGH) {
                    confidence = DetectionConfidence.MEDIUM
                }
                val reason = rawReason.ifBlank {
                    if (validDate == null) "未辨識出明確日期，請點選日期" else ""
                }

                add(
                    DetectedExamCandidate(
                        rawOcrText = rawOcr.ifBlank { "$canonical $scope".trim() },
                        originalSubjectToken = canonical,
                        canonicalSubject = canonical,
                        resolvedMaterial = rawMaterial,
                        scopeDetail = scope,
                        type = StudyEventType.fromNameOrDefault(obj.optString("type", "QUIZ").trim().uppercase()),
                        examDateKey = validDate,
                        confidence = confidence,
                        needsReviewReason = reason,
                        isSelected = true
                    )
                )
            }
        }
        if (result.isEmpty()) {
            error("未能從 JSON 解析出小考或作業項目，請確認回覆內容")
        }
        result
    }

    suspend fun parseTimetableFromPhoto(
        apiKey: String,
        model: String,
        bitmap: Bitmap
    ): Result<List<TimetableSlot>> = withContext(Dispatchers.IO) {
        runCatching {
            val jsonText = callGeminiVisionJson(apiKey, model, buildTimetablePrompt(), bitmap)
            parseTimetableJson(jsonText).getOrThrow()
        }
    }

    suspend fun detectBlackboardExams(
        apiKey: String,
        model: String,
        bitmap: Bitmap,
        referenceDateKey: String,
        subjectProfiles: List<SubjectProfile>
    ): Result<List<DetectedExamCandidate>> = withContext(Dispatchers.IO) {
        runCatching {
            val prompt = buildBlackboardPrompt(referenceDateKey, subjectProfiles)
            val jsonText = callGeminiVisionJson(apiKey, model, prompt, bitmap)
            parseBlackboardJson(jsonText).getOrThrow()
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
            error("未設定 Gemini API Key，請使用「跳轉 Gemini App 橋接模式」")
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
                    429 -> "Gemini 免費額度暫時達上限，可改用免 Key 跳轉 Gemini 模式"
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
        return sb.toString().trim()
    }
}

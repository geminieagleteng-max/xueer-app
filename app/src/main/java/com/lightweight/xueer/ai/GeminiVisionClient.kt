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

    suspend fun detectBlackboardExams(
        apiKey: String,
        model: String,
        bitmap: Bitmap,
        referenceDateKey: String,
        subjectProfiles: List<SubjectProfile>
    ): Result<List<DetectedExamCandidate>> = withContext(Dispatchers.IO) {
        runCatching {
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

            val systemRules = """
                你是一個專為台灣高中生設計的「黑板考試與作業範圍辨識引擎」。
                你的任務是從黑板、聯絡簿或考程表照片中，精準萃取出所有「考試／小考／段考／作業／報告」項目，並對照系統提供的「學生書包字典」補全簡稱與教材名稱。
                請嚴格遵守以下規則：
                1. 過濾雜訊：忽略值日生、打掃工作、班費、社團雜項公告。
                2. 相對日期換算：必須以系統提供的「今天日期與星期」為唯一基準，將「明天」、「後天」、「週五」、「下週二」、「12/25」等文字換算成 YYYY-MM-DD。若照片完全沒寫日期，或字跡模糊無法判斷，請將 exam_date 設為 null，嚴禁自行瞎猜。
                3. 簡稱對照：優先比對「學生書包字典」中的 subject_aliases。若對應到，請填入對應的 canonical_subject 與 material_name；若找不到對應，保留原始科目簡稱並將 confidence 設為 "low"。
                4. 標示信心度：
                   - "high"：科目、範圍、日期都清楚可辨且對照到字典。
                   - "medium"：對照到字典，但缺少日期或有部分粉筆字反光／略模糊。
                   - "low"：字跡潦草難以辨認、出現字典沒有的簡稱，或範圍過於簡略無法確定。
                5. 只輸出符合指定格式的合法 JSON，不要加上任何解釋文字。
            """.trimIndent()

            val userPrompt = """
                【系統上下文】
                - 今天日期：$referenceDateKey（$weekday）
                - 學生書包字典（JSON）：
                $profilesJson

                【任務】
                請辨識附圖中的考試與作業資訊，並依下列 JSON 結構回傳結果：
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
            """.trimIndent()

            val jsonText = callGeminiVisionJson(
                apiKey = apiKey,
                model = model,
                prompt = "$systemRules\n\n$userPrompt",
                bitmap = bitmap
            )
            val root = JSONObject(jsonText)
            val arr = root.optJSONArray("detected_items")
                ?: root.optJSONArray("events")
                ?: JSONArray()

            val result = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val rawOcr = obj.optString("raw_ocr_text", "").trim()
                    val canonical = obj.optString("canonical_subject", "").trim()
                    val scope = obj.optString("scope_detail", "").trim()
                    if (rawOcr.isEmpty() && canonical.isEmpty() && scope.isEmpty()) continue

                    val rawMaterial = if (obj.isNull("resolved_material")) "" else obj.optString("resolved_material", "").trim()
                    val rawDate = if (obj.isNull("exam_date")) "" else obj.optString("exam_date", "").trim()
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

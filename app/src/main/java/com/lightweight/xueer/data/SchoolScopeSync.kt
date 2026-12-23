package com.lightweight.xueer.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class SchoolNoticeItem(
    val id: String,
    val category: String,
    val grade: String,
    val title: String,
    val unit: String,
    val updatedAt: String,
    val pageUrl: String,
    val pdfUrl: String,
    val scopeText: String
)

data class SchoolScopeBundle(
    val schoolId: String,
    val schoolName: String,
    val syncedAt: String,
    val exams: List<SchoolNoticeItem>,
    val textbooks: List<SchoolNoticeItem>
) {
    fun buildPromptSummary(maxChars: Int = 1200): String {
        if (exams.isEmpty() && textbooks.isEmpty()) return ""
        val sb = StringBuilder()
        sb.append("學校：$schoolName（同步時間：$syncedAt）\n")
        exams.take(4).forEach { ex ->
            sb.append("- [${ex.grade}] ${ex.title}（${ex.updatedAt}）\n")
            if (ex.scopeText.isNotBlank()) {
                sb.append("  摘要：${ex.scopeText.replace("\n", " ").take(240)}\n")
            }
        }
        textbooks.take(2).forEach { tb ->
            sb.append("- [教科書] ${tb.title}\n")
        }
        return sb.toString().trim().take(maxChars)
    }
}

object SchoolScopeSync {
    const val MLSH_RAW_URL =
        "https://raw.githubusercontent.com/geminieagleteng-max/xueer-app/main/school_data/mlsh_latest.json"

    private fun cacheFile(context: Context): File =
        File(context.applicationContext.filesDir, "xueer_mlsh_scope.json")

    fun loadCached(context: Context): SchoolScopeBundle? {
        val file = cacheFile(context)
        if (!file.exists()) return null
        return runCatching { parseBundle(file.readText(Charsets.UTF_8)) }.getOrNull()
    }

    suspend fun syncLatest(context: Context): Result<SchoolScopeBundle> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(MLSH_RAW_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "Xueer-Android/1.0")
            }
            val raw = try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    error("尚未取得明倫高中範圍資料（HTTP $code）")
                }
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                conn.disconnect()
            }
            val bundle = parseBundle(raw)
            cacheFile(context).writeText(raw, Charsets.UTF_8)
            bundle
        }
    }

    private fun parseBundle(rawJson: String): SchoolScopeBundle {
        val root = JSONObject(rawJson)
        return SchoolScopeBundle(
            schoolId = root.optString("schoolId", "mlsh"),
            schoolName = root.optString("schoolName", "臺北市立明倫高級中學"),
            syncedAt = root.optString("syncedAt", ""),
            exams = parseNoticeList(root.optJSONArray("exams")),
            textbooks = parseNoticeList(root.optJSONArray("textbooks"))
        )
    }

    private fun parseNoticeList(arr: JSONArray?): List<SchoolNoticeItem> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val attachArr = obj.optJSONArray("attachments")
                var firstPdf = ""
                if (attachArr != null) {
                    for (j in 0 until attachArr.length()) {
                        val u = attachArr.optJSONObject(j)?.optString("url", "").orEmpty()
                        if (u.isNotBlank()) {
                            firstPdf = u
                            break
                        }
                    }
                }
                add(
                    SchoolNoticeItem(
                        id = obj.optString("id"),
                        category = obj.optString("category", "exam"),
                        grade = obj.optString("grade", "全校"),
                        title = obj.optString("title"),
                        unit = obj.optString("unit", "教務處"),
                        updatedAt = obj.optString("updatedAt"),
                        pageUrl = obj.optString("pageUrl"),
                        pdfUrl = firstPdf,
                        scopeText = obj.optString("scopeText")
                    )
                )
            }
        }
    }
}

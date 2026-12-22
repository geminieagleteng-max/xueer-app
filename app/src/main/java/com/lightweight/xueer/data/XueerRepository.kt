package com.lightweight.xueer.data

import android.content.Context
import com.lightweight.xueer.model.AppUsageCategory
import com.lightweight.xueer.model.StudyEvent
import com.lightweight.xueer.model.StudyEventType
import com.lightweight.xueer.model.TimetableSlot
import com.lightweight.xueer.model.XueerDateUtils
import com.lightweight.xueer.ui.theme.BrandConfig
import com.lightweight.xueer.ui.theme.SeriesAccent
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class XueerSnapshot(
    val timetable: Map<String, TimetableSlot>,
    val events: List<StudyEvent>,
    val customAppCategories: Map<String, AppUsageCategory>,
    val dailyEntertainmentLimitMin: Int = 60
)

class XueerRepository(context: Context) {
    private val appContext = context.applicationContext
    private val dataFile = File(appContext.filesDir, "xueer_data.json")
    private val prefs = appContext.getSharedPreferences("xueer_prefs", Context.MODE_PRIVATE)

    fun loadAccent(): SeriesAccent {
        val saved = prefs.getString("series_accent", BrandConfig.ACCENT.name)
        return SeriesAccent.entries.firstOrNull { it.name == saved } ?: BrandConfig.ACCENT
    }

    fun saveAccent(accent: SeriesAccent) {
        prefs.edit().putString("series_accent", accent.name).apply()
    }

    fun loadSnapshot(): XueerSnapshot {
        if (!dataFile.exists()) {
            return defaultStarterSnapshot()
        }
        return runCatching {
            val root = JSONObject(dataFile.readText(Charsets.UTF_8))

            val slotsArr = root.optJSONArray("timetable") ?: JSONArray()
            val timetable = buildMap<String, TimetableSlot> {
                for (i in 0 until slotsArr.length()) {
                    val obj = slotsArr.getJSONObject(i)
                    val slot = TimetableSlot(
                        dayOfWeek = obj.optInt("dayOfWeek", 1).coerceIn(1, 5),
                        period = obj.optInt("period", 1).coerceIn(1, 8),
                        subject = obj.optString("subject"),
                        room = obj.optString("room"),
                        note = obj.optString("note")
                    )
                    if (slot.subject.isNotBlank()) {
                        put(slot.key, slot)
                    }
                }
            }

            val eventsArr = root.optJSONArray("events") ?: JSONArray()
            val events = buildList {
                for (i in 0 until eventsArr.length()) {
                    val obj = eventsArr.getJSONObject(i)
                    add(
                        StudyEvent(
                            id = obj.optString("id"),
                            title = obj.optString("title"),
                            subject = obj.optString("subject"),
                            type = StudyEventType.fromNameOrDefault(obj.optString("type")),
                            dateKey = obj.optString("dateKey", XueerDateUtils.todayDateKey()),
                            note = obj.optString("note"),
                            isDone = obj.optBoolean("isDone", false),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }

            val catObj = root.optJSONObject("customAppCategories") ?: JSONObject()
            val customCats = buildMap<String, AppUsageCategory> {
                val keys = catObj.keys()
                while (keys.hasNext()) {
                    val pkg = keys.next()
                    put(pkg, AppUsageCategory.fromNameOrDefault(catObj.optString(pkg)))
                }
            }

            val limitMin = root.optInt("dailyEntertainmentLimitMin", 60).coerceIn(15, 360)

            XueerSnapshot(
                timetable = timetable,
                events = events,
                customAppCategories = customCats,
                dailyEntertainmentLimitMin = limitMin
            )
        }.getOrElse { defaultStarterSnapshot() }
    }

    fun saveSnapshot(snapshot: XueerSnapshot) {
        val slotsArr = JSONArray()
        snapshot.timetable.values.forEach { slot ->
            if (slot.subject.isNotBlank()) {
                slotsArr.put(
                    JSONObject().apply {
                        put("dayOfWeek", slot.dayOfWeek)
                        put("period", slot.period)
                        put("subject", slot.subject)
                        put("room", slot.room)
                        put("note", slot.note)
                    }
                )
            }
        }

        val eventsArr = JSONArray()
        snapshot.events.forEach { ev ->
            eventsArr.put(
                JSONObject().apply {
                    put("id", ev.id)
                    put("title", ev.title)
                    put("subject", ev.subject)
                    put("type", ev.type.name)
                    put("dateKey", ev.dateKey)
                    put("note", ev.note)
                    put("isDone", ev.isDone)
                    put("createdAt", ev.createdAt)
                }
            )
        }

        val catObj = JSONObject()
        snapshot.customAppCategories.forEach { (pkg, cat) ->
            catObj.put(pkg, cat.name)
        }

        val root = JSONObject().apply {
            put("version", 1)
            put("timetable", slotsArr)
            put("events", eventsArr)
            put("customAppCategories", catObj)
            put("dailyEntertainmentLimitMin", snapshot.dailyEntertainmentLimitMin)
        }
        dataFile.writeText(root.toString(2), Charsets.UTF_8)
    }

    /**
     * 預設提供乾淨的高中週一～週五範例課表（第 8 節常態留空），方便一打開就能體驗並點擊修改。
     */
    private fun defaultStarterSnapshot(): XueerSnapshot {
        val starterSlots = listOf(
            // 週一 (1..7, 第 8 節留空)
            TimetableSlot(1, 1, "國文"), TimetableSlot(1, 2, "數學"), TimetableSlot(1, 3, "英文"),
            TimetableSlot(1, 4, "物理"), TimetableSlot(1, 5, "歷史"), TimetableSlot(1, 6, "資訊"),
            TimetableSlot(1, 7, "體育"),
            // 週二
            TimetableSlot(2, 1, "數學"), TimetableSlot(2, 2, "英文"), TimetableSlot(2, 3, "化學"),
            TimetableSlot(2, 4, "國文"), TimetableSlot(2, 5, "地理"), TimetableSlot(2, 6, "數學"),
            TimetableSlot(2, 7, "美術"),
            // 週三
            TimetableSlot(3, 1, "英文"), TimetableSlot(3, 2, "物理"), TimetableSlot(3, 3, "國文"),
            TimetableSlot(3, 4, "公民"), TimetableSlot(3, 5, "數學"), TimetableSlot(3, 6, "生物"),
            TimetableSlot(3, 7, "班會"),
            // 週四
            TimetableSlot(4, 1, "化學"), TimetableSlot(4, 2, "國文"), TimetableSlot(4, 3, "數學"),
            TimetableSlot(4, 4, "英文"), TimetableSlot(4, 5, "物理"), TimetableSlot(4, 6, "音樂"),
            TimetableSlot(4, 7, "體育"),
            // 週五
            TimetableSlot(5, 1, "國文"), TimetableSlot(5, 2, "英文"), TimetableSlot(5, 3, "數學"),
            TimetableSlot(5, 4, "地科"), TimetableSlot(5, 5, "英文"), TimetableSlot(5, 6, "社團"),
            TimetableSlot(5, 7, "社團")
        ).associateBy { it.key }

        val today = XueerDateUtils.todayDateKey()
        val starterEvents = listOf(
            StudyEvent(
                title = "數學習作 3-2 練習題",
                subject = "數學",
                type = StudyEventType.HOMEWORK,
                dateKey = today,
                note = "點課表格子可直接修改成自己的課表"
            ),
            StudyEvent(
                title = "英文單字 Unit 5 聽寫",
                subject = "英文",
                type = StudyEventType.QUIZ,
                dateKey = today
            )
        )

        return XueerSnapshot(
            timetable = starterSlots,
            events = starterEvents,
            customAppCategories = emptyMap(),
            dailyEntertainmentLimitMin = 60
        )
    }
}

package com.lightweight.xueer.model

import java.util.Calendar
import java.util.Locale
import java.util.UUID

data class PeriodInfo(
    val number: Int,
    val startText: String,
    val endText: String,
    val startMinuteOfDay: Int,
    val endMinuteOfDay: Int
)

object HighSchoolPeriods {
    val list = listOf(
        PeriodInfo(1, "08:10", "09:00", 8 * 60 + 10, 9 * 60),
        PeriodInfo(2, "09:10", "10:00", 9 * 60 + 10, 10 * 60),
        PeriodInfo(3, "10:10", "11:00", 10 * 60 + 10, 11 * 60),
        PeriodInfo(4, "11:10", "12:00", 11 * 60 + 10, 12 * 60),
        PeriodInfo(5, "13:10", "14:00", 13 * 60 + 10, 14 * 60),
        PeriodInfo(6, "14:10", "15:00", 14 * 60 + 10, 15 * 60),
        PeriodInfo(7, "15:10", "16:00", 15 * 60 + 10, 16 * 60),
        PeriodInfo(8, "16:10", "17:00", 16 * 60 + 10, 17 * 60)
    )

    val dayLabels = listOf("一", "二", "三", "四", "五")
}

/**
 * 整週課表格子（dayOfWeek: 1=週一..5=週五, period: 1..8）
 */
data class TimetableSlot(
    val dayOfWeek: Int,
    val period: Int,
    val subject: String,
    val room: String = "",
    val note: String = ""
) {
    val key: String get() = slotKey(dayOfWeek, period)

    companion object {
        fun slotKey(dayOfWeek: Int, period: Int): String = "$dayOfWeek-$period"
    }
}

enum class StudyEventType(val label: String, val isExam: Boolean) {
    HOMEWORK("作業", false),
    QUIZ("小考", true),
    EXAM("段考", true),
    REPORT("報告", false);

    companion object {
        fun fromNameOrDefault(name: String): StudyEventType =
            entries.firstOrNull { it.name == name } ?: HOMEWORK
    }
}

enum class RubricType(val label: String) {
    MAGAZINE("雜誌"),
    TEXTBOOK("課本"),
    WORKBOOK("習作／講義"),
    GENERAL("一般");

    companion object {
        fun fromNameOrDefault(name: String): RubricType =
            entries.firstOrNull { it.name == name } ?: GENERAL
    }
}

/**
 * 個人書包字典（user_subject_profile）：補全黑板簡稱與教材名稱
 */
data class SubjectProfile(
    val id: String = UUID.randomUUID().toString(),
    val canonicalSubject: String,
    val aliases: List<String> = emptyList(),
    val materialName: String = "",
    val rubricType: RubricType = RubricType.GENERAL
)

enum class DetectionConfidence(val label: String) {
    HIGH("高信心"),
    MEDIUM("待確認"),
    LOW("需核對");

    companion object {
        fun fromNameOrDefault(name: String): DetectionConfidence =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: MEDIUM
    }
}

/**
 * 拆解出的讀書細項（排程於特定日期）
 */
data class StudySubtask(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val estimatedMinutes: Int = 15,
    val scheduledDateKey: String = XueerDateUtils.todayDateKey(),
    val isDone: Boolean = false,
    val isReviewNode: Boolean = false
)

/**
 * 日曆上的每日作業／考試項目（對應 daily_exam_tasks）
 */
data class StudyEvent(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val subject: String = "",
    val type: StudyEventType = StudyEventType.HOMEWORK,
    val dateKey: String = XueerDateUtils.todayDateKey(),
    val note: String = "",
    val isDone: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val rawOcrText: String = "",
    val resolvedMaterial: String = "",
    val scopeDetail: String = "",
    val confidence: DetectionConfidence = DetectionConfidence.HIGH,
    val subtasks: List<StudySubtask> = emptyList()
) {
    val hasSubtasks: Boolean get() = subtasks.isNotEmpty()
    val doneSubtaskCount: Int get() = subtasks.count { it.isDone }
    val totalEstimatedMinutes: Int get() = subtasks.sumOf { it.estimatedMinutes }
}

/**
 * 拍黑板後的暫存候選項目（用於「2 秒確認卡片」）
 */
data class DetectedExamCandidate(
    val id: String = UUID.randomUUID().toString(),
    val rawOcrText: String,
    val originalSubjectToken: String,
    val canonicalSubject: String,
    val resolvedMaterial: String = "",
    val scopeDetail: String = "",
    val type: StudyEventType = StudyEventType.QUIZ,
    val examDateKey: String? = null,
    val confidence: DetectionConfidence = DetectionConfidence.MEDIUM,
    val needsReviewReason: String = "",
    val isSelected: Boolean = true
)

/**
 * 當日排程讀書細項的扁平檢視項目
 */
data class ScheduledSubtaskItem(
    val eventId: String,
    val eventTitle: String,
    val subject: String,
    val examDateKey: String,
    val subtask: StudySubtask
)

enum class AppUsageCategory(val label: String, val isEntertainment: Boolean) {
    SOCIAL("社群", true),
    MEDIA_GAME("影音遊戲", true),
    STUDY("學習工具", false),
    OTHER("其他", false);

    companion object {
        fun fromNameOrDefault(name: String): AppUsageCategory =
            entries.firstOrNull { it.name == name } ?: OTHER
    }
}

enum class UsageRange(val label: String) {
    TODAY("今日"),
    WEEK("近 7 日")
}

data class AppUsageEntry(
    val packageName: String,
    val appName: String,
    val totalTimeMs: Long,
    val category: AppUsageCategory
)

data class CalendarMonth(
    val year: Int,
    val month: Int // 1..12
) {
    fun prevMonth(): CalendarMonth =
        if (month == 1) CalendarMonth(year - 1, 12) else CalendarMonth(year, month - 1)

    fun nextMonth(): CalendarMonth =
        if (month == 12) CalendarMonth(year + 1, 1) else CalendarMonth(year, month + 1)

    fun label(): String = "$year 年 $month 月"

    fun daysInMonth(): Int {
        val cal = Calendar.getInstance().apply {
            clear()
            set(year, month - 1, 1)
        }
        return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    fun firstDayOfWeekOffset(): Int {
        val cal = Calendar.getInstance().apply {
            clear()
            set(year, month - 1, 1)
        }
        return cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY
    }

    companion object {
        fun current(): CalendarMonth {
            val cal = Calendar.getInstance()
            return CalendarMonth(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
        }

        fun fromDateKey(dateKey: String): CalendarMonth {
            val (y, m, _) = XueerDateUtils.parseDateKey(dateKey)
            return CalendarMonth(y, m)
        }
    }
}

object XueerDateUtils {
    private val weekdayLabels = listOf("日", "一", "二", "三", "四", "五", "六")

    fun todayDateKey(): String {
        val cal = Calendar.getInstance()
        return dateKeyOf(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun dateKeyOf(year: Int, month: Int, day: Int): String =
        String.format(Locale.US, "%04d-%02d-%02d", year, month, day)

    fun parseDateKey(dateKey: String): Triple<Int, Int, Int> {
        val parts = dateKey.split("-")
        if (parts.size == 3) {
            val y = parts[0].toIntOrNull()
            val m = parts[1].toIntOrNull()
            val d = parts[2].toIntOrNull()
            if (y != null && m != null && d != null && m in 1..12 && d in 1..31) {
                return Triple(y, m, d)
            }
        }
        val cal = Calendar.getInstance()
        return Triple(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun formatDisplayDate(dateKey: String): String {
        val (y, m, d) = parseDateKey(dateKey)
        val cal = Calendar.getInstance().apply {
            clear()
            set(y, m - 1, d)
        }
        val dow = (cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY).coerceIn(0, 6)
        return "$m 月 $d 日（${weekdayLabels[dow]}）"
    }

    fun weekdayLabelOf(dateKey: String): String {
        val (y, m, d) = parseDateKey(dateKey)
        val cal = Calendar.getInstance().apply {
            clear()
            set(y, m - 1, d)
        }
        val dow = (cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY).coerceIn(0, 6)
        return "星期${weekdayLabels[dow]}"
    }

    fun addDays(dateKey: String, deltaDays: Int): String {
        val (y, m, d) = parseDateKey(dateKey)
        val cal = Calendar.getInstance().apply {
            clear()
            set(y, m - 1, d)
            add(Calendar.DAY_OF_YEAR, deltaDays)
        }
        return dateKeyOf(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun daysBetween(fromDateKey: String, toDateKey: String): Int {
        val (fy, fm, fd) = parseDateKey(fromDateKey)
        val (ty, tm, td) = parseDateKey(toDateKey)
        val fromCal = Calendar.getInstance().apply {
            clear()
            set(fy, fm - 1, fd)
        }
        val toCal = Calendar.getInstance().apply {
            clear()
            set(ty, tm - 1, td)
        }
        val diffMs = toCal.timeInMillis - fromCal.timeInMillis
        return (diffMs / 86_400_000L).toInt()
    }

    /**
     * 1 = 週一 .. 5 = 週五，週末回傳 0
     */
    fun currentSchoolDayOfWeek(): Int {
        val dow = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
        return when (dow) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            else -> 0
        }
    }

    /**
     * 若目前在 1..8 節上課時間內回傳節次，否則回傳 0
     */
    fun currentPeriodNumber(): Int {
        if (currentSchoolDayOfWeek() == 0) return 0
        val cal = Calendar.getInstance()
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return HighSchoolPeriods.list
            .firstOrNull { nowMin in it.startMinuteOfDay..it.endMinuteOfDay }
            ?.number ?: 0
    }

    fun formatDuration(ms: Long): String {
        val totalMinutes = (ms / 60_000L).toInt()
        if (totalMinutes <= 0) return "< 1 分"
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            hours > 0 && minutes > 0 -> "${hours} 小時 ${minutes} 分"
            hours > 0 -> "${hours} 小時"
            else -> "${minutes} 分"
        }
    }
}

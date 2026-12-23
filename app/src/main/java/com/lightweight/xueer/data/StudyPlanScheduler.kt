package com.lightweight.xueer.data

import com.lightweight.xueer.model.RubricType
import com.lightweight.xueer.model.StudyEvent
import com.lightweight.xueer.model.StudyEventType
import com.lightweight.xueer.model.StudySubtask
import com.lightweight.xueer.model.SubjectProfile
import com.lightweight.xueer.model.XueerDateUtils

/**
 * 本地純演算法讀書排程器（0 Token 成本）：
 * 1. 依學科拆解模板（RubricType）自動將考試／作業拆成細項與預估分鐘。
 * 2. 依「今天 → 考試日」剩餘天數與簡易遺忘曲線（考前 D-1 複習節點）分配至每日日曆。
 * 3. 提供未完成細項一鍵順延重排。
 */
object StudyPlanScheduler {

    fun generateAndScheduleSubtasks(
        event: StudyEvent,
        subjectProfiles: List<SubjectProfile>,
        todayKey: String = XueerDateUtils.todayDateKey()
    ): List<StudySubtask> {
        val matchedProfile = findProfile(event.subject, subjectProfiles)
        val rubric = matchedProfile?.rubricType ?: inferRubric(event.subject, event.type)
        val scopePrefix = event.scopeDetail.ifBlank { event.title }.take(18)

        val rawTemplates: List<Triple<String, Int, Boolean>> = when {
            event.type == StudyEventType.HOMEWORK -> listOf(
                Triple("完成 $scopePrefix 題目／內容", 25, false),
                Triple("檢查訂正與標記卡關處", 10, true)
            )
            event.type == StudyEventType.REPORT -> listOf(
                Triple("蒐集 $scopePrefix 資料與大綱", 20, false),
                Triple("撰寫報告／製作簡報內容", 30, false),
                Triple("校稿與口頭演練", 15, true)
            )
            rubric == RubricType.MAGAZINE -> listOf(
                Triple("$scopePrefix 單字片語精讀", 15, false),
                Triple("$scopePrefix 課文與句型文法", 20, false),
                Triple("$scopePrefix 聽力／克漏字考前複習", 15, true)
            )
            rubric == RubricType.TEXTBOOK -> if (event.type == StudyEventType.EXAM) {
                listOf(
                    Triple("$scopePrefix 觀念與課文精讀", 25, false),
                    Triple("$scopePrefix 課本例題與習題演練", 25, false),
                    Triple("$scopePrefix 歷屆／綜合題測驗", 25, false),
                    Triple("$scopePrefix 錯題回顧與考前總複習", 20, true)
                )
            } else {
                listOf(
                    Triple("$scopePrefix 課文與核心觀念", 20, false),
                    Triple("$scopePrefix 例題演練與重點複習", 15, true)
                )
            }
            rubric == RubricType.WORKBOOK -> listOf(
                Triple("$scopePrefix 習作／講義題目演練", 25, false),
                Triple("$scopePrefix 訂正錯題與弱點複習", 15, true)
            )
            else -> if (event.type == StudyEventType.EXAM) {
                listOf(
                    Triple("$scopePrefix 重點整理與研讀", 25, false),
                    Triple("$scopePrefix 題目練習與檢核", 25, false),
                    Triple("$scopePrefix 考前錯題總複習", 20, true)
                )
            } else {
                listOf(
                    Triple("$scopePrefix 重點研讀", 15, false),
                    Triple("$scopePrefix 考前快速複習", 10, true)
                )
            }
        }

        return scheduleTemplatesAcrossDays(
            templates = rawTemplates,
            todayKey = todayKey,
            examDateKey = event.dateKey
        )
    }

    /**
     * 將所有已逾期但尚未勾選的讀書細項，依最新剩餘天數重新分配（0 AI 成本）。
     */
    fun rescheduleOverdueEvents(
        events: List<StudyEvent>,
        todayKey: String = XueerDateUtils.todayDateKey()
    ): Pair<List<StudyEvent>, Int> {
        var movedCount = 0
        val updated = events.map { event ->
            if (event.isDone || event.subtasks.isEmpty()) return@map event
            val overdue = event.subtasks.filter { !it.isDone && it.scheduledDateKey < todayKey }
            if (overdue.isEmpty()) return@map event

            val doneTasks = event.subtasks.filter { it.isDone }
            val pendingTasks = event.subtasks.filter { !it.isDone }
            val targetEnd = if (event.dateKey >= todayKey) event.dateKey else todayKey

            val rescheduledPending = assignDatesToExistingSubtasks(
                subtasks = pendingTasks,
                todayKey = todayKey,
                examDateKey = targetEnd
            )
            movedCount += overdue.size
            event.copy(subtasks = doneTasks + rescheduledPending)
        }
        return updated to movedCount
    }

    private fun scheduleTemplatesAcrossDays(
        templates: List<Triple<String, Int, Boolean>>,
        todayKey: String,
        examDateKey: String
    ): List<StudySubtask> {
        val rawSubtasks = templates.map { (title, mins, isReview) ->
            StudySubtask(
                title = title,
                estimatedMinutes = mins,
                scheduledDateKey = todayKey,
                isDone = false,
                isReviewNode = isReview
            )
        }
        return assignDatesToExistingSubtasks(rawSubtasks, todayKey, examDateKey)
    }

    private fun assignDatesToExistingSubtasks(
        subtasks: List<StudySubtask>,
        todayKey: String,
        examDateKey: String
    ): List<StudySubtask> {
        if (subtasks.isEmpty()) return emptyList()
        val daysLeft = XueerDateUtils.daysBetween(todayKey, examDateKey)
        if (daysLeft <= 1) {
            return subtasks.map { it.copy(scheduledDateKey = todayKey) }
        }

        // 可排程視窗：今天 (offset 0) .. 考前一天 (offset daysLeft - 1)
        val lastStudyOffset = (daysLeft - 1).coerceAtLeast(0)
        val nonReview = subtasks.filter { !it.isReviewNode }
        val reviewNodes = subtasks.filter { it.isReviewNode }

        val scheduledNonReview = nonReview.mapIndexed { idx, task ->
            val availableSpan = if (reviewNodes.isNotEmpty() && lastStudyOffset >= 1) {
                lastStudyOffset - 1
            } else {
                lastStudyOffset
            }
            val offset = if (nonReview.size <= 1 || availableSpan <= 0) {
                0
            } else {
                (idx * availableSpan) / (nonReview.size - 1)
            }
            task.copy(scheduledDateKey = XueerDateUtils.addDays(todayKey, offset))
        }

        // 遺忘曲線複習節點固定保留在考前一天（D-1）
        val scheduledReview = reviewNodes.map { task ->
            task.copy(scheduledDateKey = XueerDateUtils.addDays(todayKey, lastStudyOffset))
        }

        return scheduledNonReview + scheduledReview
    }

    private fun findProfile(subject: String, profiles: List<SubjectProfile>): SubjectProfile? {
        val clean = subject.trim()
        if (clean.isEmpty()) return null
        return profiles.firstOrNull { p ->
            p.canonicalSubject.equals(clean, ignoreCase = true) ||
                p.aliases.any { it.equals(clean, ignoreCase = true) }
        }
    }

    private fun inferRubric(subject: String, type: StudyEventType): RubricType {
        val s = subject.lowercase()
        return when {
            s.contains("雜誌") || s.contains("英雜") || s.contains("live") -> RubricType.MAGAZINE
            type == StudyEventType.HOMEWORK -> RubricType.WORKBOOK
            s.contains("數學") || s.contains("物理") || s.contains("化學") -> RubricType.WORKBOOK
            s.contains("國文") || s.contains("英文") || s.contains("歷史") || s.contains("地理") || s.contains("公民") || s.contains("生物") -> RubricType.TEXTBOOK
            else -> RubricType.GENERAL
        }
    }
}

package com.lightweight.xueer.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lightweight.xueer.ai.AiSettingsStore
import com.lightweight.xueer.ai.BridgeJsonKind
import com.lightweight.xueer.ai.GeminiBridge
import com.lightweight.xueer.ai.GeminiVisionClient
import com.lightweight.xueer.data.AppUsageTracker
import com.lightweight.xueer.data.SchoolNoticeItem
import com.lightweight.xueer.data.SchoolScopeBundle
import com.lightweight.xueer.data.SchoolScopeSync
import com.lightweight.xueer.data.StudyPlanScheduler
import com.lightweight.xueer.data.XueerRepository
import com.lightweight.xueer.data.XueerSnapshot
import com.lightweight.xueer.model.AppUsageCategory
import com.lightweight.xueer.model.AppUsageEntry
import com.lightweight.xueer.model.CalendarMonth
import com.lightweight.xueer.model.DetectedExamCandidate
import com.lightweight.xueer.model.RubricType
import com.lightweight.xueer.model.ScheduledSubtaskItem
import com.lightweight.xueer.model.StudyEvent
import com.lightweight.xueer.model.StudyEventType
import com.lightweight.xueer.model.SubjectProfile
import com.lightweight.xueer.model.TimetableSlot
import com.lightweight.xueer.model.UsageRange
import com.lightweight.xueer.model.XueerDateUtils
import com.lightweight.xueer.ui.theme.SeriesAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class XueerUiState(
    val activeTab: Int = 0, // 0 = 課表(預設首頁), 1 = 日曆, 2 = 使用時間
    val accent: SeriesAccent = SeriesAccent.MATCHA,

    // Tab 0: Timetable
    val timetable: Map<String, TimetableSlot> = emptyMap(),
    val editingSlotDay: Int? = null,
    val editingSlotPeriod: Int? = null,
    val draftSlotSubject: String = "",
    val draftSlotRoom: String = "",
    val draftSlotNote: String = "",

    // Tab 1: Calendar (Homework, Exams & Daily Study Plan)
    val events: List<StudyEvent> = emptyList(),
    val subjectProfiles: List<SubjectProfile> = emptyList(),
    val calendarMonth: CalendarMonth = CalendarMonth.current(),
    val selectedDateKey: String = XueerDateUtils.todayDateKey(),
    val isEventDialogOpen: Boolean = false,
    val editingEventId: String? = null,
    val draftEventTitle: String = "",
    val draftEventSubject: String = "",
    val draftEventType: StudyEventType = StudyEventType.HOMEWORK,
    val draftEventDateKey: String = XueerDateUtils.todayDateKey(),
    val draftEventNote: String = "",

    // 2-Second Confirmation Card & Alias Learning state
    val pendingCandidates: List<DetectedExamCandidate> = emptyList(),
    val pendingAliasLearning: Pair<String, String>? = null, // (aliasToken, canonicalSubject)

    // Tab 2: Phone App Usage Time
    val hasUsagePermission: Boolean = false,
    val usageRange: UsageRange = UsageRange.TODAY,
    val usageEntries: List<AppUsageEntry> = emptyList(),
    val isUsageLoading: Boolean = false,
    val usageCategoryFilter: AppUsageCategory? = null,
    val customAppCategories: Map<String, AppUsageCategory> = emptyMap(),
    val dailyEntertainmentLimitMin: Int = 60,

    // AI API Settings & Vision state
    val aiApiKey: String = "",
    val aiModel: String = AiSettingsStore.DEFAULT_MODEL,
    val isAiProcessing: Boolean = false,
    val aiProcessingLabel: String = "",

    // School Scope Sync (Minglun High School)
    val schoolScope: SchoolScopeBundle? = null,
    val isSyncingSchoolScope: Boolean = false,

    val statusMessage: String? = null
) {
    val hasAiApiKey: Boolean get() = aiApiKey.isNotBlank()
    val isSlotDialogOpen: Boolean get() = editingSlotDay != null && editingSlotPeriod != null

    val timetableSubjects: List<String>
        get() = timetable.values
            .map { it.subject.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()

    val eventsForSelectedDate: List<StudyEvent>
        get() = events
            .filter { it.dateKey == selectedDateKey }
            .sortedWith(
                compareBy<StudyEvent> { it.isDone }
                    .thenByDescending { it.type.isExam }
                    .thenByDescending { it.createdAt }
            )

    val examDates: Set<String>
        get() = events.filter { it.type.isExam && !it.isDone }.map { it.dateKey }.toSet()

    val homeworkDates: Set<String>
        get() = events.filter { !it.type.isExam && !it.isDone }.map { it.dateKey }.toSet()

    val pendingEventsCount: Int
        get() = events.count { !it.isDone }

    val scheduledSubtasksForSelectedDate: List<ScheduledSubtaskItem>
        get() = events
            .filter { !it.isDone }
            .flatMap { ev ->
                ev.subtasks
                    .filter { it.scheduledDateKey == selectedDateKey }
                    .map { sub ->
                        ScheduledSubtaskItem(
                            eventId = ev.id,
                            eventTitle = ev.title,
                            subject = ev.subject,
                            examDateKey = ev.dateKey,
                            subtask = sub
                        )
                    }
            }
            .sortedWith(compareBy<ScheduledSubtaskItem> { it.subtask.isDone }.thenBy { it.examDateKey })

    val scheduledStudyMinutesForSelectedDate: Int
        get() = scheduledSubtasksForSelectedDate
            .filter { !it.subtask.isDone }
            .sumOf { it.subtask.estimatedMinutes }

    val studyPlanDates: Set<String>
        get() = events
            .filter { !it.isDone }
            .flatMap { ev -> ev.subtasks.filter { !it.isDone }.map { it.scheduledDateKey } }
            .toSet()

    val overdueSubtasksCount: Int
        get() {
            val today = XueerDateUtils.todayDateKey()
            return events
                .filter { !it.isDone }
                .sumOf { ev -> ev.subtasks.count { !it.isDone && it.scheduledDateKey < today } }
        }

    val totalUsageMs: Long
        get() = usageEntries.sumOf { it.totalTimeMs }

    val usageByCategoryMs: Map<AppUsageCategory, Long>
        get() = AppUsageCategory.entries.associateWith { cat ->
            usageEntries.filter { it.category == cat }.sumOf { it.totalTimeMs }
        }

    val entertainmentUsageMs: Long
        get() = usageEntries
            .filter { it.category.isEntertainment }
            .sumOf { it.totalTimeMs }

    val filteredUsageEntries: List<AppUsageEntry>
        get() = usageEntries.filter { usageCategoryFilter == null || it.category == usageCategoryFilter }
}

class XueerViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = XueerRepository(application)
    private val aiSettings = AiSettingsStore(application)
    private val _uiState = MutableStateFlow(
        XueerUiState(
            accent = repository.loadAccent(),
            hasUsagePermission = AppUsageTracker.hasUsagePermission(application),
            aiApiKey = aiSettings.getApiKey(),
            aiModel = aiSettings.getModel()
        )
    )
    val uiState: StateFlow<XueerUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val snapshot = repository.loadSnapshot()
            val cachedSchool = SchoolScopeSync.loadCached(getApplication())
            _uiState.update {
                it.copy(
                    timetable = snapshot.timetable,
                    events = snapshot.events,
                    subjectProfiles = snapshot.subjectProfiles,
                    customAppCategories = snapshot.customAppCategories,
                    dailyEntertainmentLimitMin = snapshot.dailyEntertainmentLimitMin,
                    schoolScope = cachedSchool
                )
            }
            refreshUsageStatsInternal()
        }
    }

    private fun persistAsync() {
        val s = _uiState.value
        val snapshot = XueerSnapshot(
            timetable = s.timetable,
            events = s.events,
            subjectProfiles = s.subjectProfiles,
            customAppCategories = s.customAppCategories,
            dailyEntertainmentLimitMin = s.dailyEntertainmentLimitMin
        )
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveSnapshot(snapshot)
        }
    }

    fun selectTab(index: Int) {
        _uiState.update { it.copy(activeTab = index, statusMessage = null) }
        if (index == 2) {
            refreshUsageStats()
        }
    }

    fun selectAccent(accent: SeriesAccent) {
        repository.saveAccent(accent)
        _uiState.update { it.copy(accent = accent, statusMessage = "已切換主題色") }
    }

    // --- AI Settings & Vision Actions ---

    fun saveAiSettings(apiKey: String, model: String) {
        aiSettings.save(apiKey, model)
        val savedKey = aiSettings.getApiKey()
        val savedModel = aiSettings.getModel()
        _uiState.update {
            it.copy(
                aiApiKey = savedKey,
                aiModel = savedModel,
                statusMessage = if (savedKey.isNotBlank()) "已儲存 AI API 設定（$savedModel）" else "已切換為免 Key 跳轉 Gemini App 模式"
            )
        }
    }

    fun buildTimetableBridgePrompt(): String = GeminiVisionClient.buildTimetablePrompt()

    fun buildBlackboardBridgePrompt(): String = GeminiVisionClient.buildBlackboardPrompt(
        referenceDateKey = XueerDateUtils.todayDateKey(),
        subjectProfiles = _uiState.value.subjectProfiles,
        schoolScopeSummary = _uiState.value.schoolScope?.buildPromptSummary().orEmpty()
    )

    fun buildSchoolNoticeBridgePrompt(notice: SchoolNoticeItem): String {
        val schoolName = _uiState.value.schoolScope?.schoolName ?: "臺北市立明倫高級中學"
        val body = notice.scopeText.ifBlank { "（此公告 PDF 為掃描圖檔，請開啟原檔：${notice.pdfUrl.ifBlank { notice.pageUrl }}）" }
        return GeminiVisionClient.buildSchoolScopeNoticePrompt(
            schoolName = schoolName,
            noticeTitle = notice.title,
            scopeText = body,
            referenceDateKey = XueerDateUtils.todayDateKey(),
            subjectProfiles = _uiState.value.subjectProfiles
        )
    }

    fun syncSchoolScope() {
        if (_uiState.value.isSyncingSchoolScope) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingSchoolScope = true, statusMessage = null) }
            val result = SchoolScopeSync.syncLatest(getApplication())
            result.fold(
                onSuccess = { bundle ->
                    _uiState.update {
                        it.copy(
                            schoolScope = bundle,
                            isSyncingSchoolScope = false,
                            statusMessage = "已同步 ${bundle.schoolName}（${bundle.exams.size} 筆段考範圍）"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isSyncingSchoolScope = false,
                            statusMessage = err.message ?: "校網範圍同步失敗，請稍後再試"
                        )
                    }
                }
            )
        }
    }

    fun importFromGeminiText(rawText: String, preferredKind: BridgeJsonKind? = null): Boolean {
        val detected = GeminiBridge.detectJsonKind(rawText)
        val kind = if (detected != BridgeJsonKind.UNKNOWN) detected else (preferredKind ?: BridgeJsonKind.UNKNOWN)

        return when (kind) {
            BridgeJsonKind.TIMETABLE -> {
                val res = GeminiVisionClient.parseTimetableJson(rawText)
                res.fold(
                    onSuccess = { slots ->
                        _uiState.update {
                            it.copy(
                                activeTab = 0,
                                timetable = slots.associateBy { slot -> slot.key },
                                statusMessage = "已從 Gemini 匯入 ${slots.size} 節課表！"
                            )
                        }
                        persistAsync()
                        true
                    },
                    onFailure = { err ->
                        _uiState.update { it.copy(statusMessage = err.message ?: "課表 JSON 解析失敗") }
                        false
                    }
                )
            }
            BridgeJsonKind.BLACKBOARD -> {
                val res = GeminiVisionClient.parseBlackboardJson(rawText)
                res.fold(
                    onSuccess = { candidates ->
                        _uiState.update {
                            it.copy(
                                activeTab = 1,
                                pendingCandidates = candidates,
                                statusMessage = null
                            )
                        }
                        true
                    },
                    onFailure = { err ->
                        _uiState.update { it.copy(statusMessage = err.message ?: "小考／作業 JSON 解析失敗") }
                        false
                    }
                )
            }
            BridgeJsonKind.UNKNOWN -> {
                _uiState.update {
                    it.copy(statusMessage = "剪貼簿內容不是《學而》可辨識的 JSON，請完整複製 Gemini 回覆後再試")
                }
                false
            }
        }
    }

    fun analyzeTimetablePhoto(uri: Uri) {
        val s = _uiState.value
        if (s.isAiProcessing) return
        if (s.aiApiKey.isBlank()) {
            _uiState.update { it.copy(statusMessage = "請先點右上角 AI 圖示設定 Gemini API Key") }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(
                    isAiProcessing = true,
                    aiProcessingLabel = "AI 正在辨識課表照片…",
                    statusMessage = null
                )
            }
            val bitmap = decodeSampledBitmap(getApplication(), uri, maxDim = 1800)
            if (bitmap == null) {
                _uiState.update {
                    it.copy(
                        isAiProcessing = false,
                        aiProcessingLabel = "",
                        statusMessage = "無法讀取照片，請重新拍攝或選擇"
                    )
                }
                return@launch
            }
            val result = try {
                GeminiVisionClient.parseTimetableFromPhoto(
                    apiKey = s.aiApiKey,
                    model = s.aiModel,
                    bitmap = bitmap
                )
            } finally {
                bitmap.recycle()
            }

            result.fold(
                onSuccess = { slots ->
                    val newMap = slots.associateBy { it.key }
                    _uiState.update {
                        it.copy(
                            timetable = newMap,
                            isAiProcessing = false,
                            aiProcessingLabel = "",
                            statusMessage = "AI 已自動填入 ${slots.size} 節課表！"
                        )
                    }
                    persistAsync()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isAiProcessing = false,
                            aiProcessingLabel = "",
                            statusMessage = err.message ?: "課表辨識失敗，請再試一次"
                        )
                    }
                }
            )
        }
    }

    fun analyzeStudyEventsPhoto(uri: Uri) {
        val s = _uiState.value
        if (s.isAiProcessing) return
        if (s.aiApiKey.isBlank()) {
            _uiState.update { it.copy(statusMessage = "請先點右上角 AI 圖示設定 Gemini API Key") }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(
                    isAiProcessing = true,
                    aiProcessingLabel = "AI 正在辨識小考／作業公告…",
                    statusMessage = null
                )
            }
            val bitmap = decodeSampledBitmap(getApplication(), uri, maxDim = 1800)
            if (bitmap == null) {
                _uiState.update {
                    it.copy(
                        isAiProcessing = false,
                        aiProcessingLabel = "",
                        statusMessage = "無法讀取照片，請重新拍攝或選擇"
                    )
                }
                return@launch
            }
            val result = try {
                GeminiVisionClient.detectBlackboardExams(
                    apiKey = s.aiApiKey,
                    model = s.aiModel,
                    bitmap = bitmap,
                    referenceDateKey = XueerDateUtils.todayDateKey(),
                    subjectProfiles = s.subjectProfiles
                )
            } finally {
                bitmap.recycle()
            }

            result.fold(
                onSuccess = { candidates ->
                    _uiState.update { cur ->
                        cur.copy(
                            pendingCandidates = candidates,
                            isAiProcessing = false,
                            aiProcessingLabel = "",
                            statusMessage = null
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isAiProcessing = false,
                            aiProcessingLabel = "",
                            statusMessage = err.message ?: "小考公告辨識失敗，請再試一次"
                        )
                    }
                }
            )
        }
    }

    // --- 2-Second Confirmation Card & Alias Learning ---

    fun toggleCandidateSelected(candidateId: String) {
        _uiState.update { s ->
            s.copy(
                pendingCandidates = s.pendingCandidates.map {
                    if (it.id == candidateId) it.copy(isSelected = !it.isSelected) else it
                }
            )
        }
    }

    fun updateCandidate(
        candidateId: String,
        canonicalSubject: String? = null,
        scopeDetail: String? = null,
        examDateKey: String? = null,
        type: StudyEventType? = null
    ) {
        _uiState.update { s ->
            s.copy(
                pendingCandidates = s.pendingCandidates.map { c ->
                    if (c.id != candidateId) c
                    else {
                        val newSubj = canonicalSubject ?: c.canonicalSubject
                        val matchedProfile = s.subjectProfiles.firstOrNull { p ->
                            p.canonicalSubject.equals(newSubj.trim(), ignoreCase = true) ||
                                p.aliases.any { it.equals(newSubj.trim(), ignoreCase = true) }
                        }
                        c.copy(
                            canonicalSubject = newSubj,
                            resolvedMaterial = matchedProfile?.materialName ?: c.resolvedMaterial,
                            scopeDetail = scopeDetail ?: c.scopeDetail,
                            examDateKey = examDateKey ?: c.examDateKey,
                            type = type ?: c.type
                        )
                    }
                }
            )
        }
    }

    fun dismissCandidates() {
        _uiState.update { it.copy(pendingCandidates = emptyList()) }
    }

    fun confirmDetectedCandidates() {
        val s = _uiState.value
        val selected = s.pendingCandidates.filter { it.isSelected }
        if (selected.isEmpty()) {
            _uiState.update { it.copy(pendingCandidates = emptyList()) }
            return
        }

        val today = XueerDateUtils.todayDateKey()
        var aliasToLearn: Pair<String, String>? = null

        val createdEvents = selected.map { c ->
            val cleanSubj = c.canonicalSubject.trim()
            val origToken = c.originalSubjectToken.trim()
            // 若使用者手動將原本未知的簡稱修正成標準科目，記錄下來詢問是否存入書包字典
            if (aliasToLearn == null &&
                origToken.isNotEmpty() &&
                cleanSubj.isNotEmpty() &&
                !origToken.equals(cleanSubj, ignoreCase = true)
            ) {
                val alreadyKnown = s.subjectProfiles.any { p ->
                    p.canonicalSubject.equals(origToken, ignoreCase = true) ||
                        p.aliases.any { it.equals(origToken, ignoreCase = true) }
                }
                if (!alreadyKnown) {
                    aliasToLearn = origToken to cleanSubj
                }
            }

            val finalDate = c.examDateKey ?: s.selectedDateKey
            val title = buildString {
                if (cleanSubj.isNotEmpty()) append(cleanSubj)
                if (c.scopeDetail.isNotBlank()) {
                    if (isNotEmpty()) append(" ")
                    append(c.scopeDetail.trim())
                }
                if (isEmpty()) append(c.rawOcrText.ifBlank { c.type.label })
            }
            val baseEvent = StudyEvent(
                title = title,
                subject = cleanSubj,
                type = c.type,
                dateKey = finalDate,
                rawOcrText = c.rawOcrText,
                resolvedMaterial = c.resolvedMaterial,
                scopeDetail = c.scopeDetail,
                confidence = c.confidence
            )
            baseEvent.copy(
                subtasks = StudyPlanScheduler.generateAndScheduleSubtasks(
                    event = baseEvent,
                    subjectProfiles = s.subjectProfiles,
                    todayKey = today
                )
            )
        }

        val firstDate = createdEvents.firstOrNull()?.dateKey ?: s.selectedDateKey
        val totalSubtasks = createdEvents.sumOf { it.subtasks.size }

        _uiState.update { cur ->
            cur.copy(
                events = createdEvents + cur.events,
                pendingCandidates = emptyList(),
                pendingAliasLearning = aliasToLearn,
                selectedDateKey = firstDate,
                calendarMonth = CalendarMonth.fromDateKey(firstDate),
                statusMessage = "已加入 ${createdEvents.size} 筆項目並自動排程 $totalSubtasks 個讀書細項！"
            )
        }
        persistAsync()
    }

    fun acceptAliasLearning() {
        val pair = _uiState.value.pendingAliasLearning ?: return
        val (aliasToken, targetSubject) = pair
        addAliasToProfile(aliasToken, targetSubject)
        _uiState.update {
            it.copy(
                pendingAliasLearning = null,
                statusMessage = "已將「$aliasToken」存入「$targetSubject」的書包字典！"
            )
        }
    }

    fun dismissAliasLearning() {
        _uiState.update { it.copy(pendingAliasLearning = null) }
    }

    // --- Subject Dictionary (書包字典) Actions ---

    fun saveSubjectProfile(
        id: String?,
        canonicalSubject: String,
        aliasesRaw: String,
        materialName: String,
        rubricType: RubricType
    ) {
        val cleanSubject = canonicalSubject.trim()
        if (cleanSubject.isEmpty()) return
        val aliases = aliasesRaw
            .split(",", "，", "、", " ")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

        val current = _uiState.value.subjectProfiles
        val updated = if (id != null && current.any { it.id == id }) {
            current.map { p ->
                if (p.id == id) {
                    p.copy(
                        canonicalSubject = cleanSubject,
                        aliases = aliases,
                        materialName = materialName.trim(),
                        rubricType = rubricType
                    )
                } else p
            }
        } else {
            current + SubjectProfile(
                canonicalSubject = cleanSubject,
                aliases = aliases,
                materialName = materialName.trim(),
                rubricType = rubricType
            )
        }

        _uiState.update {
            it.copy(
                subjectProfiles = updated,
                statusMessage = "已儲存書包字典：$cleanSubject"
            )
        }
        persistAsync()
    }

    fun deleteSubjectProfile(profileId: String) {
        _uiState.update { s ->
            s.copy(
                subjectProfiles = s.subjectProfiles.filterNot { it.id == profileId },
                statusMessage = "已移除書包字典項目"
            )
        }
        persistAsync()
    }

    private fun addAliasToProfile(aliasToken: String, canonicalSubject: String) {
        val current = _uiState.value.subjectProfiles
        val existing = current.firstOrNull { it.canonicalSubject.equals(canonicalSubject, ignoreCase = true) }
        val updated = if (existing != null) {
            current.map { p ->
                if (p.id == existing.id) {
                    p.copy(aliases = (p.aliases + aliasToken).distinct())
                } else p
            }
        } else {
            current + SubjectProfile(
                canonicalSubject = canonicalSubject,
                aliases = listOf(aliasToken),
                rubricType = RubricType.GENERAL
            )
        }
        _uiState.update { it.copy(subjectProfiles = updated) }
        persistAsync()
    }

    // --- Subtask & Local Rescheduler Actions ---

    fun toggleSubtaskDone(eventId: String, subtaskId: String) {
        _uiState.update { s ->
            s.copy(
                events = s.events.map { ev ->
                    if (ev.id != eventId) ev
                    else ev.copy(
                        subtasks = ev.subtasks.map { sub ->
                            if (sub.id == subtaskId) sub.copy(isDone = !sub.isDone) else sub
                        }
                    )
                }
            )
        }
        persistAsync()
    }

    fun rescheduleOverdueSubtasks() {
        val (updatedEvents, movedCount) = StudyPlanScheduler.rescheduleOverdueEvents(
            events = _uiState.value.events,
            todayKey = XueerDateUtils.todayDateKey()
        )
        if (movedCount == 0) {
            _uiState.update { it.copy(statusMessage = "目前沒有逾期未完成的讀書細項") }
            return
        }
        _uiState.update {
            it.copy(
                events = updatedEvents,
                statusMessage = "已將 $movedCount 個未完成細項依剩餘天數重新排程！"
            )
        }
        persistAsync()
    }

    private fun decodeSampledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sampleSize = 1
            val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
            while (maxSide / (sampleSize * 2) >= maxDim) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        }.getOrNull()
    }

    // --- Tab 0: Timetable ---

    fun openSlotEditor(dayOfWeek: Int, period: Int) {
        val existing = _uiState.value.timetable[TimetableSlot.slotKey(dayOfWeek, period)]
        _uiState.update {
            it.copy(
                editingSlotDay = dayOfWeek,
                editingSlotPeriod = period,
                draftSlotSubject = existing?.subject ?: "",
                draftSlotRoom = existing?.room ?: "",
                draftSlotNote = existing?.note ?: "",
                statusMessage = null
            )
        }
    }

    fun closeSlotEditor() {
        _uiState.update { it.copy(editingSlotDay = null, editingSlotPeriod = null) }
    }

    fun updateDraftSlotSubject(value: String) {
        _uiState.update { it.copy(draftSlotSubject = value) }
    }

    fun updateDraftSlotRoom(value: String) {
        _uiState.update { it.copy(draftSlotRoom = value) }
    }

    fun updateDraftSlotNote(value: String) {
        _uiState.update { it.copy(draftSlotNote = value) }
    }

    fun saveSlotEdit() {
        val s = _uiState.value
        val day = s.editingSlotDay ?: return
        val period = s.editingSlotPeriod ?: return
        val key = TimetableSlot.slotKey(day, period)
        val subject = s.draftSlotSubject.trim()

        val updated = s.timetable.toMutableMap()
        if (subject.isEmpty()) {
            updated.remove(key)
        } else {
            updated[key] = TimetableSlot(
                dayOfWeek = day,
                period = period,
                subject = subject,
                room = s.draftSlotRoom.trim(),
                note = s.draftSlotNote.trim()
            )
        }

        _uiState.update {
            it.copy(
                timetable = updated,
                editingSlotDay = null,
                editingSlotPeriod = null,
                statusMessage = if (subject.isEmpty()) "已清空該節課" else "已更新課表：$subject"
            )
        }
        persistAsync()
    }

    fun clearSlot() {
        val s = _uiState.value
        val day = s.editingSlotDay ?: return
        val period = s.editingSlotPeriod ?: return
        val updated = s.timetable.toMutableMap()
        updated.remove(TimetableSlot.slotKey(day, period))
        _uiState.update {
            it.copy(
                timetable = updated,
                editingSlotDay = null,
                editingSlotPeriod = null,
                statusMessage = "已清空該節課"
            )
        }
        persistAsync()
    }

    // --- Tab 1: Calendar (Homework & Exams) ---

    fun selectCalendarDate(dateKey: String) {
        _uiState.update {
            it.copy(
                selectedDateKey = dateKey,
                calendarMonth = CalendarMonth.fromDateKey(dateKey),
                statusMessage = null
            )
        }
    }

    fun prevCalendarMonth() {
        _uiState.update { it.copy(calendarMonth = it.calendarMonth.prevMonth()) }
    }

    fun nextCalendarMonth() {
        _uiState.update { it.copy(calendarMonth = it.calendarMonth.nextMonth()) }
    }

    fun jumpToToday() {
        val today = XueerDateUtils.todayDateKey()
        _uiState.update {
            it.copy(
                calendarMonth = CalendarMonth.current(),
                selectedDateKey = today,
                statusMessage = null
            )
        }
    }

    fun openNewEventDialog() {
        _uiState.update {
            it.copy(
                isEventDialogOpen = true,
                editingEventId = null,
                draftEventTitle = "",
                draftEventSubject = "",
                draftEventType = StudyEventType.HOMEWORK,
                draftEventDateKey = it.selectedDateKey,
                draftEventNote = "",
                statusMessage = null
            )
        }
    }

    fun openEditEventDialog(event: StudyEvent) {
        _uiState.update {
            it.copy(
                isEventDialogOpen = true,
                editingEventId = event.id,
                draftEventTitle = event.title,
                draftEventSubject = event.subject,
                draftEventType = event.type,
                draftEventDateKey = event.dateKey,
                draftEventNote = event.note,
                statusMessage = null
            )
        }
    }

    fun closeEventDialog() {
        _uiState.update { it.copy(isEventDialogOpen = false, editingEventId = null) }
    }

    fun updateDraftEventTitle(value: String) {
        _uiState.update { it.copy(draftEventTitle = value) }
    }

    fun updateDraftEventSubject(value: String) {
        _uiState.update { it.copy(draftEventSubject = value) }
    }

    fun updateDraftEventType(type: StudyEventType) {
        _uiState.update { it.copy(draftEventType = type) }
    }

    fun updateDraftEventNote(value: String) {
        _uiState.update { it.copy(draftEventNote = value) }
    }

    fun saveDraftEvent() {
        val s = _uiState.value
        val title = s.draftEventTitle.trim()
        val subject = s.draftEventSubject.trim()
        if (title.isEmpty() && subject.isEmpty()) return

        val resolvedTitle = title.ifBlank { "$subject ${s.draftEventType.label}" }
        val editId = s.editingEventId

        val updated = if (editId != null) {
            s.events.map { existing ->
                if (existing.id == editId) {
                    existing.copy(
                        title = resolvedTitle,
                        subject = subject,
                        type = s.draftEventType,
                        dateKey = s.draftEventDateKey,
                        note = s.draftEventNote.trim()
                    )
                } else existing
            }
        } else {
            val matchedProfile = s.subjectProfiles.firstOrNull { p ->
                p.canonicalSubject.equals(subject, ignoreCase = true) ||
                    p.aliases.any { it.equals(subject, ignoreCase = true) }
            }
            val newEvent = StudyEvent(
                title = resolvedTitle,
                subject = matchedProfile?.canonicalSubject ?: subject,
                type = s.draftEventType,
                dateKey = s.draftEventDateKey,
                note = s.draftEventNote.trim(),
                resolvedMaterial = matchedProfile?.materialName.orEmpty(),
                scopeDetail = title
            )
            val withSubtasks = newEvent.copy(
                subtasks = StudyPlanScheduler.generateAndScheduleSubtasks(
                    event = newEvent,
                    subjectProfiles = s.subjectProfiles,
                    todayKey = XueerDateUtils.todayDateKey()
                )
            )
            listOf(withSubtasks) + s.events
        }

        _uiState.update {
            it.copy(
                events = updated,
                isEventDialogOpen = false,
                editingEventId = null,
                statusMessage = if (editId != null) "已更新項目" else "已加入日曆：$resolvedTitle"
            )
        }
        persistAsync()
    }

    fun toggleEventDone(eventId: String) {
        _uiState.update { s ->
            s.copy(
                events = s.events.map { if (it.id == eventId) it.copy(isDone = !it.isDone) else it }
            )
        }
        persistAsync()
    }

    fun deleteEvent(eventId: String) {
        _uiState.update { s ->
            s.copy(
                events = s.events.filterNot { it.id == eventId },
                statusMessage = "已刪除項目"
            )
        }
        persistAsync()
    }

    // --- Tab 2: Phone App Usage Time ---

    fun setUsageRange(range: UsageRange) {
        _uiState.update { it.copy(usageRange = range) }
        refreshUsageStats()
    }

    fun setUsageCategoryFilter(category: AppUsageCategory?) {
        _uiState.update { it.copy(usageCategoryFilter = category) }
    }

    fun updateDailyEntertainmentLimit(minutes: Int) {
        _uiState.update {
            it.copy(
                dailyEntertainmentLimitMin = minutes.coerceIn(15, 360),
                statusMessage = "每日娛樂上限已設為 $minutes 分鐘"
            )
        }
        persistAsync()
    }

    fun updateAppCategory(packageName: String, newCategory: AppUsageCategory) {
        val updatedCats = _uiState.value.customAppCategories + (packageName to newCategory)
        val updatedEntries = _uiState.value.usageEntries.map { entry ->
            if (entry.packageName == packageName) entry.copy(category = newCategory) else entry
        }
        _uiState.update {
            it.copy(
                customAppCategories = updatedCats,
                usageEntries = updatedEntries,
                statusMessage = "已更新分類為「${newCategory.label}」"
            )
        }
        persistAsync()
    }

    fun refreshUsageStats() {
        viewModelScope.launch(Dispatchers.IO) {
            refreshUsageStatsInternal()
        }
    }

    private fun refreshUsageStatsInternal() {
        val app = getApplication<Application>()
        val granted = AppUsageTracker.hasUsagePermission(app)
        if (!granted) {
            _uiState.update {
                it.copy(hasUsagePermission = false, usageEntries = emptyList(), isUsageLoading = false)
            }
            return
        }
        _uiState.update { it.copy(hasUsagePermission = true, isUsageLoading = true) }
        val entries = AppUsageTracker.loadUsageEntries(
            context = app,
            range = _uiState.value.usageRange,
            customCategories = _uiState.value.customAppCategories
        )
        _uiState.update {
            it.copy(
                hasUsagePermission = true,
                usageEntries = entries,
                isUsageLoading = false
            )
        }
    }
}

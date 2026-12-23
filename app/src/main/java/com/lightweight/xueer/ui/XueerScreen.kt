package com.lightweight.xueer.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.delay
import com.lightweight.xueer.ai.BridgeJsonKind
import com.lightweight.xueer.ai.GeminiBridge
import com.lightweight.xueer.data.SchoolNoticeItem
import com.lightweight.xueer.data.SchoolScopeBundle
import com.lightweight.xueer.model.AppUsageCategory
import com.lightweight.xueer.model.AppUsageEntry
import com.lightweight.xueer.model.CalendarMonth
import com.lightweight.xueer.model.DetectedExamCandidate
import com.lightweight.xueer.model.DetectionConfidence
import com.lightweight.xueer.model.HighSchoolPeriods
import com.lightweight.xueer.model.RubricType
import com.lightweight.xueer.model.ScheduledSubtaskItem
import com.lightweight.xueer.model.StudyEvent
import com.lightweight.xueer.model.StudyEventType
import com.lightweight.xueer.model.SubjectProfile
import com.lightweight.xueer.model.TimetableSlot
import com.lightweight.xueer.model.UsageRange
import com.lightweight.xueer.model.XueerDateUtils
import com.lightweight.xueer.ui.components.SeriesAlertDialog
import com.lightweight.xueer.ui.components.SeriesFilterChipRow
import com.lightweight.xueer.ui.components.SeriesFullScreenDetailDialog
import com.lightweight.xueer.ui.components.SeriesHeader
import com.lightweight.xueer.ui.components.SeriesOutlinedButton
import com.lightweight.xueer.ui.components.SeriesPrimaryButton
import com.lightweight.xueer.ui.components.SeriesSectionCard
import com.lightweight.xueer.ui.components.SeriesSplashOverlay
import com.lightweight.xueer.ui.components.SeriesStatusBanner
import com.lightweight.xueer.ui.components.SeriesTabSwitcher
import com.lightweight.xueer.ui.components.SeriesTag
import com.lightweight.xueer.ui.theme.SeriesAccent
import com.lightweight.xueer.ui.theme.SeriesDimens
import com.lightweight.xueer.ui.theme.SeriesShapes
import com.lightweight.xueer.ui.theme.SeriesTheme

private enum class AiCaptureTarget {
    TIMETABLE,
    STUDY_EVENTS
}

private fun createTempCameraUri(context: Context): Uri {
    val dir = File(context.cacheDir, "camera").apply { mkdirs() }
    val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

@Composable
fun XueerScreen(viewModel: XueerViewModel) {
    val state by viewModel.uiState.collectAsState()
    val colors = SeriesTheme.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var showSplash by remember { mutableStateOf(true) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showAiSettingsDialog by remember { mutableStateOf(false) }
    var showDictionaryDialog by remember { mutableStateOf(false) }
    var showLimitDialog by remember { mutableStateOf(false) }
    var recategorizeTarget by remember { mutableStateOf<AppUsageEntry?>(null) }

    var pendingCaptureTarget by remember { mutableStateOf<AiCaptureTarget?>(null) }
    var activeCaptureTarget by remember { mutableStateOf<AiCaptureTarget?>(null) }
    var tempCameraUri by remember { mutableStateOf<Uri?>(null) }
    var bridgeImportTarget by remember { mutableStateOf<AiCaptureTarget?>(null) }
    var clipboardBridgeCandidate by remember { mutableStateOf<Pair<BridgeJsonKind, String>?>(null) }
    var lastImportedClipHash by remember { mutableStateOf<Int?>(null) }

    fun dispatchPickedImage(uri: Uri) {
        val target = activeCaptureTarget
        activeCaptureTarget = null
        if (target == null) return

        if (state.hasAiApiKey) {
            when (target) {
                AiCaptureTarget.TIMETABLE -> viewModel.analyzeTimetablePhoto(uri)
                AiCaptureTarget.STUDY_EVENTS -> viewModel.analyzeStudyEventsPhoto(uri)
            }
        } else {
            val prompt = when (target) {
                AiCaptureTarget.TIMETABLE -> viewModel.buildTimetableBridgePrompt()
                AiCaptureTarget.STUDY_EVENTS -> viewModel.buildBlackboardBridgePrompt()
            }
            GeminiBridge.sharePhotoAndCopyPrompt(context, uri, prompt)
            bridgeImportTarget = target
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = tempCameraUri
        if (success && uri != null) {
            dispatchPickedImage(uri)
        } else {
            activeCaptureTarget = null
        }
    }

    val pickGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            dispatchPickedImage(uri)
        } else {
            activeCaptureTarget = null
        }
    }

    fun requestAiCapture(target: AiCaptureTarget) {
        pendingCaptureTarget = target
    }

    // 每次從系統設定或 Gemini App 返回時自動檢查使用權限與剪貼簿 JSON
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshUsageStats()
                val clip = GeminiBridge.readClipboardText(context)
                val kind = GeminiBridge.detectJsonKind(clip)
                if (clip != null && kind != BridgeJsonKind.UNKNOWN && clip.hashCode() != lastImportedClipHash) {
                    clipboardBridgeCandidate = kind to clip
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        containerColor = colors.paperBg,
        floatingActionButton = {
            if (state.activeTab == 1) {
                Box(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .size(56.dp)
                        .shadow(elevation = 4.dp, shape = CircleShape)
                        .clip(CircleShape)
                        .background(colors.accent, CircleShape)
                        .clickable { viewModel.openNewEventDialog() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = "新增作業或考試",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(innerPadding)
                .padding(horizontal = SeriesDimens.ScreenHorizontalPadding)
        ) {
            Spacer(modifier = Modifier.height(6.dp))
            SeriesHeader(
                trailing = {
                    IconButton(
                        onClick = { showDictionaryDialog = true },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MenuBook,
                            contentDescription = "書包字典",
                            tint = colors.inkSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = { showAiSettingsDialog = true },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = "AI API 設定",
                            tint = if (state.hasAiApiKey) colors.accent else colors.inkSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = { showThemeDialog = true },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Palette,
                            contentDescription = "切換主題色",
                            tint = colors.inkSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            )
            Spacer(modifier = Modifier.height(8.dp))

            SeriesTabSwitcher(
                tabs = listOf(
                    "課表",
                    if (state.pendingEventsCount > 0) "日曆 (${state.pendingEventsCount})" else "日曆",
                    "使用時間"
                ),
                selectedIndex = state.activeTab,
                onSelect = viewModel::selectTab
            )

            // 偵測到剪貼簿有 Gemini 回覆 JSON 時顯示一鍵匯入橫幅
            clipboardBridgeCandidate?.let { (kind, clipText) ->
                Spacer(modifier = Modifier.height(8.dp))
                val kindLabel = if (kind == BridgeJsonKind.TIMETABLE) "課表" else "小考／作業"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.accent, SeriesShapes.Card)
                        .clickable {
                            lastImportedClipHash = clipText.hashCode()
                            clipboardBridgeCandidate = null
                            bridgeImportTarget = null
                            viewModel.importFromGeminiText(clipText, kind)
                        }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentPaste,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "偵測到 Gemini $kindLabel 結果 · 點此一鍵匯入",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    IconButton(
                        onClick = {
                            lastImportedClipHash = clipText.hashCode()
                            clipboardBridgeCandidate = null
                        },
                        modifier = Modifier.size(22.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "略過",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            if (state.isAiProcessing) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.accentSoft, SeriesShapes.Badge)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = colors.accent
                    )
                    Text(
                        text = state.aiProcessingLabel.ifBlank { "AI 辨識中…" },
                        color = colors.accent,
                        fontSize = 12.sp
                    )
                }
            } else {
                state.statusMessage?.let { msg ->
                    Spacer(modifier = Modifier.height(8.dp))
                    SeriesStatusBanner(message = msg)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            when (state.activeTab) {
                0 -> TimetableTab(
                    timetable = state.timetable,
                    isAiProcessing = state.isAiProcessing,
                    onClickSlot = viewModel::openSlotEditor,
                    onAiScanTimetable = { requestAiCapture(AiCaptureTarget.TIMETABLE) }
                )
                1 -> StudyCalendarTab(
                    state = state,
                    onPrevMonth = viewModel::prevCalendarMonth,
                    onNextMonth = viewModel::nextCalendarMonth,
                    onJumpToday = viewModel::jumpToToday,
                    onSelectDate = viewModel::selectCalendarDate,
                    onToggleDone = viewModel::toggleEventDone,
                    onToggleSubtaskDone = viewModel::toggleSubtaskDone,
                    onRescheduleOverdue = viewModel::rescheduleOverdueSubtasks,
                    onEditEvent = viewModel::openEditEventDialog,
                    onDeleteEvent = viewModel::deleteEvent,
                    onAiScanExam = { requestAiCapture(AiCaptureTarget.STUDY_EVENTS) }
                )
                else -> AppUsageTab(
                    state = state,
                    onSelectRange = viewModel::setUsageRange,
                    onSelectCategoryFilter = viewModel::setUsageCategoryFilter,
                    onRefresh = viewModel::refreshUsageStats,
                    onOpenLimitDialog = { showLimitDialog = true },
                    onClickApp = { recategorizeTarget = it }
                )
            }
        }
    }

    // 編輯課表格子
    if (state.isSlotDialogOpen) {
        val day = state.editingSlotDay ?: 1
        val period = state.editingSlotPeriod ?: 1
        val hasExisting = state.timetable.containsKey(TimetableSlot.slotKey(day, period))
        val dayLabel = HighSchoolPeriods.dayLabels.getOrElse(day - 1) { "一" }

        SeriesAlertDialog(
            title = "週$dayLabel · 第 $period 節",
            icon = Icons.Outlined.Edit,
            confirmText = "儲存",
            dismissText = "取消",
            onConfirm = viewModel::saveSlotEdit,
            onDismiss = viewModel::closeSlotEditor
        ) {
            OutlinedTextField(
                value = state.draftSlotSubject,
                onValueChange = viewModel::updateDraftSlotSubject,
                label = { Text("科目名稱（留空即清除）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = state.draftSlotRoom,
                onValueChange = viewModel::updateDraftSlotRoom,
                label = { Text("教室／老師（選填）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = state.draftSlotNote,
                onValueChange = viewModel::updateDraftSlotNote,
                label = { Text("課堂備忘（選填）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (hasExisting) {
                TextButton(
                    onClick = viewModel::clearSlot,
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text("清空這一節課", color = colors.warning, fontSize = 12.sp)
                }
            }
        }
    }

    // 新增／編輯作業與考試
    if (state.isEventDialogOpen) {
        StudyEventDialog(
            isEditing = state.editingEventId != null,
            dateKey = state.draftEventDateKey,
            title = state.draftEventTitle,
            subject = state.draftEventSubject,
            type = state.draftEventType,
            note = state.draftEventNote,
            suggestedSubjects = state.timetableSubjects,
            onTitleChange = viewModel::updateDraftEventTitle,
            onSubjectChange = viewModel::updateDraftEventSubject,
            onTypeChange = viewModel::updateDraftEventType,
            onNoteChange = viewModel::updateDraftEventNote,
            onSave = viewModel::saveDraftEvent,
            onDismiss = viewModel::closeEventDialog
        )
    }

    // 調整每日娛樂上限
    if (showLimitDialog) {
        val options = listOf(30, 45, 60, 90, 120, 180)
        SeriesAlertDialog(
            title = "每日娛樂時間上限",
            icon = Icons.Outlined.Tune,
            confirmText = "完成",
            dismissText = "關閉",
            onConfirm = { showLimitDialog = false },
            onDismiss = { showLimitDialog = false }
        ) {
            Text(
                text = "計算「社群＋影音遊戲」的每日總時長，超過上限會以臙脂紅提醒：",
                color = colors.inkSecondary,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                options.forEach { mins ->
                    FilterChip(
                        selected = state.dailyEntertainmentLimitMin == mins,
                        onClick = { viewModel.updateDailyEntertainmentLimit(mins) },
                        label = { Text("${mins} 分", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.accentSoft,
                            selectedLabelColor = colors.accent
                        )
                    )
                }
            }
        }
    }

    // 重新指派單一 App 分類
    recategorizeTarget?.let { target ->
        SeriesAlertDialog(
            title = target.appName,
            icon = Icons.Outlined.HourglassTop,
            confirmText = "關閉",
            dismissText = "取消",
            onConfirm = { recategorizeTarget = null },
            onDismiss = { recategorizeTarget = null }
        ) {
            Text(
                text = "選擇這個 App 的分類（系統會自動記憶）：",
                color = colors.inkSecondary,
                fontSize = 12.sp
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AppUsageCategory.entries.forEach { cat ->
                    val selected = target.category == cat
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (selected) colors.accentSoft else colors.paperBg,
                                SeriesShapes.Badge
                            )
                            .border(
                                SeriesDimens.HairlineWidth,
                                if (selected) colors.accent else colors.hairline,
                                SeriesShapes.Badge
                            )
                            .clickable {
                                viewModel.updateAppCategory(target.packageName, cat)
                                recategorizeTarget = null
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = cat.label + if (cat.isEntertainment) "（計入娛樂上限）" else "",
                            color = if (selected) colors.accent else colors.inkPrimary,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        )
                        if (selected) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // 書包字典與明倫校網範圍管理視窗
    if (showDictionaryDialog) {
        SubjectProfilesDialog(
            profiles = state.subjectProfiles,
            schoolScope = state.schoolScope,
            isSyncingSchool = state.isSyncingSchoolScope,
            onSyncSchool = viewModel::syncSchoolScope,
            onSendNoticeToGemini = { notice ->
                val prompt = viewModel.buildSchoolNoticeBridgePrompt(notice)
                GeminiBridge.shareTextAndCopyPrompt(context, prompt)
                showDictionaryDialog = false
                bridgeImportTarget = AiCaptureTarget.STUDY_EVENTS
            },
            onOpenUrl = { url ->
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }
            },
            onSaveProfile = viewModel::saveSubjectProfile,
            onDeleteProfile = viewModel::deleteSubjectProfile,
            onDismiss = { showDictionaryDialog = false }
        )
    }

    // 拍黑板「2 秒確認卡片」
    if (state.pendingCandidates.isNotEmpty()) {
        BlackboardConfirmDialog(
            candidates = state.pendingCandidates,
            profiles = state.subjectProfiles,
            onToggleSelected = viewModel::toggleCandidateSelected,
            onUpdateCandidate = viewModel::updateCandidate,
            onConfirmAll = viewModel::confirmDetectedCandidates,
            onDismiss = viewModel::dismissCandidates
        )
    }

    // 簡稱自動學習詢問視窗
    state.pendingAliasLearning?.let { (aliasToken, canonicalSubject) ->
        SeriesAlertDialog(
            title = "存入書包簡稱字典？",
            icon = Icons.Outlined.MenuBook,
            confirmText = "存入字典",
            dismissText = "先不用",
            onConfirm = viewModel::acceptAliasLearning,
            onDismiss = viewModel::dismissAliasLearning
        ) {
            Text(
                text = "剛才你將黑板簡稱「$aliasToken」修正為「$canonicalSubject」。\n\n要將它存入書包字典嗎？下次拍到「$aliasToken」時 AI 就會自動補全教材並排程！",
                color = colors.inkSecondary,
                fontSize = 13.sp,
                lineHeight = 20.sp
            )
        }
    }

    // AI API 設定視窗
    if (showAiSettingsDialog) {
        var draftKey by remember(state.aiApiKey) { mutableStateOf(state.aiApiKey) }
        var draftModel by remember(state.aiModel) { mutableStateOf(state.aiModel) }
        SeriesAlertDialog(
            title = "AI 辨識模式設定",
            icon = Icons.Outlined.AutoAwesome,
            confirmText = "儲存",
            dismissText = "取消",
            onConfirm = {
                viewModel.saveAiSettings(draftKey, draftModel)
                showAiSettingsDialog = false
            },
            onDismiss = { showAiSettingsDialog = false }
        ) {
            Text(
                text = "・留空（免信用卡推薦）：拍完照自動複製 Prompt 並跳轉手機 Gemini App，直接用你的 Google AI Pro 額度辨識，複製回覆切回即可匯入！\n・填入 API Key：改為背景全自動直連辨識。",
                color = colors.inkSecondary,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
            OutlinedTextField(
                value = draftKey,
                onValueChange = { draftKey = it },
                label = { Text("Gemini API Key（留空＝免 Key 跳轉模式）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = draftModel,
                onValueChange = { draftModel = it },
                label = { Text("API 模型名稱（預設 gemini-2.5-flash）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    // 選擇拍照或從相簿匯入
    pendingCaptureTarget?.let { target ->
        val titleText = if (target == AiCaptureTarget.TIMETABLE) "AI 拍課表自動填入" else "AI 拍小考／作業加入日曆"
        val modeHint = if (state.hasAiApiKey) {
            "目前：API 全自動辨識模式"
        } else {
            "目前：免 API Key 跳轉 Gemini App（吃你的 Pro 方案）"
        }
        val descText = if (target == AiCaptureTarget.TIMETABLE) {
            "拍完課表後會自動帶入指令跳轉 Gemini；把回覆複製切回《學而》即可自動填入課表。"
        } else {
            "拍完黑板後會自動帶入「今日日期＋你的書包字典」跳轉 Gemini；複製回覆切回即開 2 秒確認卡片並排程。"
        }
        SeriesAlertDialog(
            title = titleText,
            icon = Icons.Outlined.CameraAlt,
            confirmText = "關閉",
            dismissText = "取消",
            onConfirm = { pendingCaptureTarget = null },
            onDismiss = { pendingCaptureTarget = null }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.accentSoft, SeriesShapes.Badge)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(modeHint, color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
            Text(
                text = descText,
                color = colors.inkSecondary,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
            SeriesPrimaryButton(
                text = "立即拍照",
                icon = Icons.Outlined.CameraAlt,
                onClick = {
                    pendingCaptureTarget = null
                    activeCaptureTarget = target
                    val uri = createTempCameraUri(context)
                    tempCameraUri = uri
                    takePictureLauncher.launch(uri)
                }
            )
            SeriesOutlinedButton(
                text = "從相簿選取照片",
                icon = Icons.Outlined.PhotoLibrary,
                accentBorder = true,
                onClick = {
                    pendingCaptureTarget = null
                    activeCaptureTarget = target
                    pickGalleryLauncher.launch("image/*")
                }
            )
            SeriesOutlinedButton(
                text = "直接貼上 Gemini 回覆結果",
                icon = Icons.Outlined.ContentPaste,
                onClick = {
                    pendingCaptureTarget = null
                    bridgeImportTarget = target
                }
            )
        }
    }

    // 跳轉 Gemini App 後等待匯入回覆的視窗
    bridgeImportTarget?.let { target ->
        var pastedText by remember(target) { mutableStateOf("") }
        val preferredKind = if (target == AiCaptureTarget.TIMETABLE) BridgeJsonKind.TIMETABLE else BridgeJsonKind.BLACKBOARD
        val targetName = if (target == AiCaptureTarget.TIMETABLE) "課表" else "小考／作業"

        SeriesAlertDialog(
            title = "匯入 Gemini $targetName 結果",
            icon = Icons.Outlined.ContentPaste,
            confirmText = "解析並匯入",
            dismissText = "稍後再說",
            onConfirm = {
                val raw = pastedText.ifBlank { GeminiBridge.readClipboardText(context).orEmpty() }
                if (raw.isNotBlank()) {
                    lastImportedClipHash = raw.hashCode()
                    clipboardBridgeCandidate = null
                    if (viewModel.importFromGeminiText(raw, preferredKind)) {
                        bridgeImportTarget = null
                    }
                }
            },
            onDismiss = { bridgeImportTarget = null }
        ) {
            Text(
                text = "1. 在 Gemini 貼上剛才已自動複製的指令並送出\n2. 複製 Gemini 的 JSON 回覆\n3. 回到這裡點下方按鈕一鍵匯入：",
                color = colors.inkSecondary,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
            SeriesPrimaryButton(
                text = "從剪貼簿一鍵匯入",
                icon = Icons.Outlined.ContentPaste,
                onClick = {
                    val clip = GeminiBridge.readClipboardText(context).orEmpty()
                    if (clip.isNotBlank()) {
                        lastImportedClipHash = clip.hashCode()
                        clipboardBridgeCandidate = null
                        if (viewModel.importFromGeminiText(clip, preferredKind)) {
                            bridgeImportTarget = null
                        }
                    } else {
                        viewModel.importFromGeminiText("", preferredKind)
                    }
                }
            )
            OutlinedTextField(
                value = pastedText,
                onValueChange = { pastedText = it },
                label = { Text("或直接手動貼上 Gemini 回覆（選填）") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    // 主題色切換
    if (showThemeDialog) {
        SeriesAlertDialog(
            title = "切換系列印章色",
            icon = Icons.Outlined.Palette,
            confirmText = "完成",
            dismissText = "關閉",
            onConfirm = { showThemeDialog = false },
            onDismiss = { showThemeDialog = false }
        ) {
            Text(
                text = "選擇一款無印日式印章色作為《學而 XUEER》的主題色：",
                color = colors.inkSecondary,
                fontSize = 12.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SeriesAccent.entries.forEach { accent ->
                    val selected = accent == state.accent
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .background(accent.primary, SeriesShapes.Badge)
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) colors.inkPrimary else colors.hairline,
                                shape = SeriesShapes.Badge
                            )
                            .clickable { viewModel.selectAccent(accent) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Text("✓", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    SeriesSplashOverlay(
        visible = showSplash,
        onFinished = { showSplash = false }
    )
}

// ==================== Tab 0: 整週課表 ====================

@Composable
private fun TimetableTab(
    timetable: Map<String, TimetableSlot>,
    isAiProcessing: Boolean,
    onClickSlot: (dayOfWeek: Int, period: Int) -> Unit,
    onAiScanTimetable: () -> Unit
) {
    val colors = SeriesTheme.colors
    var todayDay by remember { mutableIntStateOf(XueerDateUtils.currentSchoolDayOfWeek()) }
    var currentPeriod by remember { mutableIntStateOf(XueerDateUtils.currentPeriodNumber()) }

    // 每 30 秒自動更新目前節次，確保換節時即時標註顏色
    LaunchedEffect(Unit) {
        while (true) {
            todayDay = XueerDateUtils.currentSchoolDayOfWeek()
            currentPeriod = XueerDateUtils.currentPeriodNumber()
            delay(30_000L)
        }
    }

    val activePeriodInfo = HighSchoolPeriods.list.firstOrNull { it.number == currentPeriod }
    val activeSlot = if (todayDay in 1..5 && currentPeriod in 1..8) {
        timetable[TimetableSlot.slotKey(todayDay, currentPeriod)]
    } else null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        if (activePeriodInfo != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .background(colors.accentSoft, SeriesShapes.Card)
                    .border(SeriesDimens.HairlineWidth, colors.accent.copy(alpha = 0.35f), SeriesShapes.Card)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(colors.accent, CircleShape)
                    )
                    Text(
                        text = "上課中 · 第 ${activePeriodInfo.number} 節 ${activeSlot?.subject ?: "空堂"}",
                        color = colors.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = "${activePeriodInfo.startText}–${activePeriodInfo.endText}",
                    color = colors.accent.copy(alpha = 0.85f),
                    fontSize = 11.sp
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.cardBg, SeriesShapes.Card)
                .border(SeriesDimens.HairlineWidth, colors.hairline, SeriesShapes.Card)
        ) {
            // 星期標頭列
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.softSurface)
                    .height(34.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.width(38.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("節", color = colors.inkMuted, fontSize = 11.sp)
                }
                HighSchoolPeriods.dayLabels.forEachIndexed { idx, label ->
                    val dayNum = idx + 1
                    val isToday = dayNum == todayDay
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(if (isToday) colors.accentSoft else Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "週$label",
                            color = if (isToday) colors.accent else colors.inkSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }
            }

            // 第 1 ~ 8 節（第 8 節常態留空，但同樣可點選填入）
            HighSchoolPeriods.list.forEach { period ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(SeriesDimens.HairlineWidth)
                        .background(colors.hairline)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isCurrentPeriodRow = period.number == currentPeriod
                    // 節次與時間
                    Column(
                        modifier = Modifier
                            .width(38.dp)
                            .fillMaxHeight()
                            .background(if (isCurrentPeriodRow) colors.accentSoft else colors.paperBg),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = period.number.toString(),
                            color = if (isCurrentPeriodRow) colors.accent else colors.inkPrimary,
                            fontSize = 12.sp,
                            fontWeight = if (isCurrentPeriodRow) FontWeight.Bold else FontWeight.Medium
                        )
                        Text(
                            text = period.startText,
                            color = if (isCurrentPeriodRow) colors.accent else colors.inkMuted,
                            fontSize = 8.sp
                        )
                    }

                    for (day in 1..5) {
                        Box(
                            modifier = Modifier
                                .width(SeriesDimens.HairlineWidth)
                                .fillMaxHeight()
                                .background(colors.hairline)
                        )
                        val slot = timetable[TimetableSlot.slotKey(day, period.number)]
                        val isNow = day == todayDay && period.number == currentPeriod
                        val isTodayCol = day == todayDay

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(
                                    when {
                                        isNow -> colors.accent
                                        isTodayCol -> colors.accentSoft.copy(alpha = 0.45f)
                                        period.number == 8 && slot == null -> colors.paperBg.copy(alpha = 0.4f)
                                        else -> colors.cardBg
                                    }
                                )
                                .clickable { onClickSlot(day, period.number) }
                                .padding(horizontal = 3.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (slot != null) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = slot.subject,
                                        color = if (isNow) Color.White else colors.inkPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = if (isNow) FontWeight.Bold else FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        lineHeight = 14.sp
                                    )
                                    if (slot.room.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = slot.room,
                                            color = if (isNow) Color.White.copy(alpha = 0.85f) else colors.inkMuted,
                                            fontSize = 9.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            } else if (isNow) {
                                Text(
                                    text = "現在",
                                    color = Color.White.copy(alpha = 0.9f),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        SeriesOutlinedButton(
            text = "AI 拍課表自動填入",
            icon = Icons.Outlined.CameraAlt,
            accentBorder = true,
            enabled = !isAiProcessing,
            onClick = onAiScanTimetable
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "點任一格子可手動編輯科目或留空（上課中節次自動亮色標註）",
            color = colors.inkMuted,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

// ==================== Tab 1: 作業與考試日曆 ====================

@Composable
private fun StudyCalendarTab(
    state: XueerUiState,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onJumpToday: () -> Unit,
    onSelectDate: (String) -> Unit,
    onToggleDone: (String) -> Unit,
    onToggleSubtaskDone: (eventId: String, subtaskId: String) -> Unit,
    onRescheduleOverdue: () -> Unit,
    onEditEvent: (StudyEvent) -> Unit,
    onDeleteEvent: (String) -> Unit,
    onAiScanExam: () -> Unit
) {
    val colors = SeriesTheme.colors
    val todayKey = remember { XueerDateUtils.todayDateKey() }
    val dayEvents = state.eventsForSelectedDate
    val daySubtasks = state.scheduledSubtasksForSelectedDate
    val dayMinutes = state.scheduledStudyMinutesForSelectedDate

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 86.dp)
    ) {
        if (state.overdueSubtasksCount > 0) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.warningSoft, SeriesShapes.Card)
                        .border(SeriesDimens.HairlineWidth, colors.warning.copy(alpha = 0.3f), SeriesShapes.Card)
                        .clickable { onRescheduleOverdue() }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "有 ${state.overdueSubtasksCount} 項未完成讀書細項已逾期",
                        color = colors.warning,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "一鍵重排 →",
                        color = colors.warning,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        item {
            StudyMonthCalendarCard(
                month = state.calendarMonth,
                selectedDateKey = state.selectedDateKey,
                todayDateKey = todayKey,
                examDates = state.examDates,
                homeworkDates = state.homeworkDates + state.studyPlanDates,
                onPrevMonth = onPrevMonth,
                onNextMonth = onNextMonth,
                onJumpToday = onJumpToday,
                onSelectDate = onSelectDate
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = XueerDateUtils.formatDisplayDate(state.selectedDateKey),
                    color = colors.inkPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(modifier = Modifier.size(6.dp).background(colors.warning, CircleShape))
                        Text("考試", color = colors.inkMuted, fontSize = 10.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(modifier = Modifier.size(6.dp).background(colors.accent, CircleShape))
                        Text("進度", color = colors.inkMuted, fontSize = 10.sp)
                    }
                    Row(
                        modifier = Modifier
                            .background(colors.accentSoft, SeriesShapes.Badge)
                            .border(SeriesDimens.HairlineWidth, colors.accent.copy(alpha = 0.35f), SeriesShapes.Badge)
                            .clickable(enabled = !state.isAiProcessing) { onAiScanExam() }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CameraAlt,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "AI 拍小考",
                            color = colors.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        // 當日自動排程的讀書細項（Phase 2 核心）
        if (daySubtasks.isNotEmpty()) {
            item {
                SeriesSectionCard(
                    title = if (dayMinutes > 0) "當日讀書進度 · 剩餘約 $dayMinutes 分鐘" else "當日讀書進度 · 已全數完成"
                ) {
                    daySubtasks.forEach { item: ScheduledSubtaskItem ->
                        val sub = item.subtask
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (sub.isDone) colors.paperBg else colors.cardBg,
                                    SeriesShapes.Badge
                                )
                                .border(SeriesDimens.HairlineWidth, colors.hairline, SeriesShapes.Badge)
                                .clickable { onToggleSubtaskDone(item.eventId, sub.id) }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .background(
                                        if (sub.isDone) colors.accent else colors.cardBg,
                                        SeriesShapes.Badge
                                    )
                                    .border(
                                        1.5.dp,
                                        if (sub.isDone) colors.accent else colors.inkMuted,
                                        SeriesShapes.Badge
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (sub.isDone) {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    if (item.subject.isNotBlank()) {
                                        SeriesTag(text = item.subject)
                                    }
                                    if (sub.isReviewNode) {
                                        Box(
                                            modifier = Modifier
                                                .background(colors.warningSoft, SeriesShapes.MicroTag)
                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                        ) {
                                            Text("考前複習", color = colors.warning, fontSize = 9.sp, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                }
                                Text(
                                    text = sub.title,
                                    color = if (sub.isDone) colors.inkMuted else colors.inkPrimary,
                                    fontSize = 13.sp,
                                    textDecoration = if (sub.isDone) TextDecoration.LineThrough else TextDecoration.None
                                )
                            }
                            Text(
                                text = "${sub.estimatedMinutes} 分",
                                color = colors.inkMuted,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }

        if (dayEvents.isEmpty() && daySubtasks.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "這天沒有考試或讀書排程，點「AI 拍小考」或右下角 ＋ 新增",
                        color = colors.inkMuted,
                        fontSize = 12.sp
                    )
                }
            }
        } else if (dayEvents.isNotEmpty()) {
            item {
                Text(
                    text = "當日考試與作業 (${dayEvents.size})",
                    color = colors.inkMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            items(dayEvents, key = { it.id }) { ev ->
                StudyEventRow(
                    event = ev,
                    onToggleDone = { onToggleDone(ev.id) },
                    onEdit = { onEditEvent(ev) },
                    onDelete = { onDeleteEvent(ev.id) }
                )
            }
        }
    }
}

@Composable
private fun StudyMonthCalendarCard(
    month: CalendarMonth,
    selectedDateKey: String,
    todayDateKey: String,
    examDates: Set<String>,
    homeworkDates: Set<String>,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onJumpToday: () -> Unit,
    onSelectDate: (String) -> Unit
) {
    val colors = SeriesTheme.colors
    val weekdays = listOf("日", "一", "二", "三", "四", "五", "六")
    val offset = month.firstDayOfWeekOffset()
    val daysInMonth = month.daysInMonth()
    val totalCells = ((offset + daysInMonth + 6) / 7) * 7
    val rowCount = totalCells / 7
    val isCurrentMonthAndToday = month == CalendarMonth.current() && selectedDateKey == todayDateKey

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.cardBg, SeriesShapes.Card)
            .border(SeriesDimens.HairlineWidth, colors.hairline, SeriesShapes.Card)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onPrevMonth, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Outlined.ChevronLeft, contentDescription = "上個月", tint = colors.inkPrimary)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = month.label(),
                    color = colors.inkPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.sp
                )
                if (!isCurrentMonthAndToday) {
                    Box(
                        modifier = Modifier
                            .background(colors.accentSoft, SeriesShapes.MicroTag)
                            .clickable { onJumpToday() }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text("今天", color = colors.accent, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
            IconButton(onClick = onNextMonth, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Outlined.ChevronRight, contentDescription = "下個月", tint = colors.inkPrimary)
            }
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            weekdays.forEachIndexed { idx, label ->
                Text(
                    text = label,
                    color = if (idx == 0 || idx == 6) colors.accent.copy(alpha = 0.7f) else colors.inkMuted,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(SeriesDimens.HairlineWidth)
                .background(colors.hairline)
        )

        for (row in 0 until rowCount) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                for (col in 0 until 7) {
                    val day = row * 7 + col - offset + 1
                    if (day !in 1..daysInMonth) {
                        Spacer(modifier = Modifier.weight(1f).height(40.dp))
                    } else {
                        val dateKey = XueerDateUtils.dateKeyOf(month.year, month.month, day)
                        val isSelected = dateKey == selectedDateKey
                        val isToday = dateKey == todayDateKey
                        val hasExam = examDates.contains(dateKey)
                        val hasHw = homeworkDates.contains(dateKey)

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .background(
                                    color = when {
                                        isSelected -> colors.accent
                                        isToday -> colors.accentSoft
                                        else -> Color.Transparent
                                    },
                                    shape = SeriesShapes.Badge
                                )
                                .then(
                                    if (isToday && !isSelected) {
                                        Modifier.border(
                                            SeriesDimens.HairlineWidth,
                                            colors.accent.copy(alpha = 0.45f),
                                            SeriesShapes.Badge
                                        )
                                    } else Modifier
                                )
                                .clickable { onSelectDate(dateKey) },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = day.toString(),
                                    color = when {
                                        isSelected -> Color.White
                                        isToday -> colors.accent
                                        else -> colors.inkPrimary
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected || isToday) FontWeight.SemiBold else FontWeight.Normal
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    if (hasExam) {
                                        Box(
                                            modifier = Modifier
                                                .size(4.dp)
                                                .background(
                                                    if (isSelected) Color.White else colors.warning,
                                                    CircleShape
                                                )
                                        )
                                    }
                                    if (hasHw) {
                                        Box(
                                            modifier = Modifier
                                                .size(4.dp)
                                                .background(
                                                    if (isSelected) Color.White.copy(alpha = 0.85f) else colors.accent,
                                                    CircleShape
                                                )
                                        )
                                    }
                                    if (!hasExam && !hasHw) {
                                        Spacer(modifier = Modifier.size(4.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudyEventRow(
    event: StudyEvent,
    onToggleDone: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = SeriesTheme.colors
    val badgeBg = if (event.type.isExam) colors.warningSoft else colors.accentSoft
    val badgeFg = if (event.type.isExam) colors.warning else colors.accent

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (event.isDone) colors.paperBg else colors.cardBg, SeriesShapes.Card)
            .border(SeriesDimens.HairlineWidth, colors.hairline, SeriesShapes.Card)
            .clickable { onEdit() }
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .background(
                    if (event.isDone) colors.accent else colors.cardBg,
                    SeriesShapes.Badge
                )
                .border(
                    width = 1.5.dp,
                    color = if (event.isDone) colors.accent else colors.inkMuted,
                    shape = SeriesShapes.Badge
                )
                .clickable { onToggleDone() },
            contentAlignment = Alignment.Center
        ) {
            if (event.isDone) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .background(badgeBg, SeriesShapes.MicroTag)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = event.type.label,
                        color = badgeFg,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                if (event.subject.isNotBlank()) {
                    SeriesTag(text = event.subject)
                }
                if (event.hasSubtasks) {
                    Text(
                        text = "進度 ${event.doneSubtaskCount}/${event.subtasks.size}",
                        color = colors.inkMuted,
                        fontSize = 10.sp
                    )
                }
            }
            Text(
                text = event.title,
                color = if (event.isDone) colors.inkMuted else colors.inkPrimary,
                fontSize = 14.sp,
                textDecoration = if (event.isDone) TextDecoration.LineThrough else TextDecoration.None
            )
            if (event.resolvedMaterial.isNotBlank()) {
                Text(
                    text = "教材：${event.resolvedMaterial}",
                    color = colors.inkSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (event.note.isNotBlank()) {
                Text(
                    text = event.note,
                    color = colors.inkMuted,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = "刪除",
                tint = colors.inkMuted,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun StudyEventDialog(
    isEditing: Boolean,
    dateKey: String,
    title: String,
    subject: String,
    type: StudyEventType,
    note: String,
    suggestedSubjects: List<String>,
    onTitleChange: (String) -> Unit,
    onSubjectChange: (String) -> Unit,
    onTypeChange: (StudyEventType) -> Unit,
    onNoteChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeriesTheme.colors
    SeriesAlertDialog(
        title = if (isEditing) "編輯作業／考試" else "新增作業／考試",
        icon = Icons.Outlined.EventNote,
        confirmText = "儲存",
        dismissText = "取消",
        onConfirm = onSave,
        onDismiss = onDismiss
    ) {
        Text(
            text = "日期：${XueerDateUtils.formatDisplayDate(dateKey)}",
            color = colors.inkMuted,
            fontSize = 11.sp
        )
        SeriesFilterChipRow(
            items = StudyEventType.entries,
            selectedItem = type,
            labelOf = { it.label },
            onSelect = { if (it != null) onTypeChange(it) },
            allLabel = null
        )
        OutlinedTextField(
            value = title,
            onValueChange = onTitleChange,
            label = { Text("內容（例如：習作 3-2、單字 Unit 5）") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = subject,
            onValueChange = onSubjectChange,
            label = { Text("科目（選填，可點下方快選）") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        if (suggestedSubjects.isNotEmpty()) {
            SeriesFilterChipRow(
                items = suggestedSubjects,
                selectedItem = suggestedSubjects.firstOrNull { it == subject },
                labelOf = { it },
                onSelect = { if (it != null) onSubjectChange(it) },
                allLabel = null
            )
        }
        OutlinedTextField(
            value = note,
            onValueChange = onNoteChange,
            label = { Text("備註（選填）") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

// ==================== 書包字典管理與 2 秒確認卡片 ====================

@Composable
private fun SubjectProfilesDialog(
    profiles: List<SubjectProfile>,
    schoolScope: SchoolScopeBundle?,
    isSyncingSchool: Boolean,
    onSyncSchool: () -> Unit,
    onSendNoticeToGemini: (SchoolNoticeItem) -> Unit,
    onOpenUrl: (String) -> Unit,
    onSaveProfile: (id: String?, canonicalSubject: String, aliasesRaw: String, materialName: String, rubricType: RubricType) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeriesTheme.colors
    var editingProfile by remember { mutableStateOf<SubjectProfile?>(null) }
    var isAddingNew by remember { mutableStateOf(false) }

    SeriesFullScreenDetailDialog(
        title = "書包字典與校網範圍",
        tag = "明倫高中",
        onDismiss = onDismiss,
        trailingAction = {
            TextButton(onClick = {
                editingProfile = null
                isAddingNew = true
            }) {
                Text("＋ 新增科目", color = colors.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    ) {
        // 明倫高中例行收集範圍同步卡片
        SeriesSectionCard(
            title = "明倫高中段考範圍（自動排程收集）",
            trailing = {
                TextButton(
                    onClick = onSyncSchool,
                    enabled = !isSyncingSchool,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                ) {
                    Text(
                        text = if (isSyncingSchool) "同步中…" else "同步最新",
                        color = colors.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        ) {
            if (schoolScope == null) {
                Text(
                    text = "點右上角「同步最新」即可下載每週例行收集的明倫高中教務處段考範圍，拍黑板時會自動注入給 Gemini 參考。",
                    color = colors.inkSecondary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            } else {
                Text(
                    text = "最後收集：${schoolScope.syncedAt} · 共 ${schoolScope.exams.size} 筆段考公告",
                    color = colors.inkMuted,
                    fontSize = 11.sp
                )
                schoolScope.exams.take(5).forEach { notice ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.paperBg, SeriesShapes.Badge)
                            .border(SeriesDimens.HairlineWidth, colors.hairline, SeriesShapes.Badge)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SeriesTag(text = notice.grade)
                            Text(
                                text = notice.updatedAt,
                                color = colors.inkMuted,
                                fontSize = 10.sp
                            )
                        }
                        Text(
                            text = notice.title,
                            color = colors.inkPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .background(colors.accent, SeriesShapes.CompactButton)
                                    .clickable { onSendNoticeToGemini(notice) }
                                    .padding(horizontal = 9.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "送給 Gemini 解析排程",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            val targetUrl = notice.pdfUrl.ifBlank { notice.pageUrl }
                            if (targetUrl.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .background(colors.cardBg, SeriesShapes.CompactButton)
                                        .border(SeriesDimens.HairlineWidth, colors.hairline, SeriesShapes.CompactButton)
                                        .clickable { onOpenUrl(targetUrl) }
                                        .padding(horizontal = 9.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = if (notice.pdfUrl.isNotBlank()) "開原檔 PDF" else "看公告頁",
                                        color = colors.inkSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Text(
            text = "個人書包字典（補全黑板簡稱與教材名稱）",
            color = colors.inkMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )

        if (profiles.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("尚無書包字典項目，點右上角「＋ 新增」", color = colors.inkMuted, fontSize = 12.sp)
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                profiles.forEach { profile ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.cardBg, SeriesShapes.Card)
                            .border(SeriesDimens.HairlineWidth, colors.hairline, SeriesShapes.Card)
                            .clickable {
                                editingProfile = profile
                                isAddingNew = true
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = profile.canonicalSubject,
                                    color = colors.inkPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                SeriesTag(text = profile.rubricType.label)
                            }
                            if (profile.materialName.isNotBlank()) {
                                Text(
                                    text = "教材：${profile.materialName}",
                                    color = colors.inkSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            if (profile.aliases.isNotEmpty()) {
                                Text(
                                    text = "簡稱：${profile.aliases.joinToString("、")}",
                                    color = colors.inkMuted,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        IconButton(
                            onClick = { onDeleteProfile(profile.id) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "刪除",
                                tint = colors.inkMuted,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (isAddingNew) {
        val target = editingProfile
        var subj by remember(target) { mutableStateOf(target?.canonicalSubject ?: "") }
        var aliases by remember(target) { mutableStateOf(target?.aliases?.joinToString("、") ?: "") }
        var material by remember(target) { mutableStateOf(target?.materialName ?: "") }
        var rubric by remember(target) { mutableStateOf(target?.rubricType ?: RubricType.GENERAL) }

        SeriesAlertDialog(
            title = if (target != null) "編輯書包項目" else "新增書包項目",
            icon = Icons.Outlined.MenuBook,
            confirmText = "儲存",
            dismissText = "取消",
            onConfirm = {
                onSaveProfile(target?.id, subj, aliases, material, rubric)
                isAddingNew = false
            },
            onDismiss = { isAddingNew = false }
        ) {
            OutlinedTextField(
                value = subj,
                onValueChange = { subj = it },
                label = { Text("標準科目（例：英文雜誌）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = aliases,
                onValueChange = { aliases = it },
                label = { Text("黑板簡稱（頓號或逗號分隔）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = material,
                onValueChange = { material = it },
                label = { Text("實際教材與期數（例：Live 12月號）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            SeriesFilterChipRow(
                items = RubricType.entries,
                selectedItem = rubric,
                labelOf = { it.label },
                onSelect = { if (it != null) rubric = it },
                allLabel = null
            )
        }
    }
}

@Composable
private fun BlackboardConfirmDialog(
    candidates: List<DetectedExamCandidate>,
    profiles: List<SubjectProfile>,
    onToggleSelected: (String) -> Unit,
    onUpdateCandidate: (
        candidateId: String,
        canonicalSubject: String?,
        scopeDetail: String?,
        examDateKey: String?,
        type: StudyEventType?
    ) -> Unit,
    onConfirmAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeriesTheme.colors
    val todayKey = remember { XueerDateUtils.todayDateKey() }
    val quickDateOptions = remember(todayKey) {
        listOf(
            "今天" to todayKey,
            "明天" to XueerDateUtils.addDays(todayKey, 1),
            "後天" to XueerDateUtils.addDays(todayKey, 2),
            "+3天" to XueerDateUtils.addDays(todayKey, 3),
            "+7天" to XueerDateUtils.addDays(todayKey, 7)
        )
    }

    SeriesFullScreenDetailDialog(
        title = "2 秒確認卡片 (${candidates.count { it.isSelected }}/${candidates.size})",
        tag = "AI 辨識",
        onDismiss = onDismiss,
        trailingAction = {
            TextButton(onClick = onConfirmAll) {
                Text("確認排程", color = colors.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    ) {
        Text(
            text = "核對辨識出的科目、範圍與日期，按下「確認並自動排程」後會自動依模板拆解讀書細項並排進日曆：",
            color = colors.inkSecondary,
            fontSize = 12.sp,
            lineHeight = 18.sp
        )

        candidates.forEach { c ->
            val needsAttention = c.confidence != DetectionConfidence.HIGH || c.examDateKey == null
            val borderColor = if (needsAttention) colors.warning else colors.hairline

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.cardBg, SeriesShapes.Card)
                    .border(
                        width = if (needsAttention) 1.5.dp else SeriesDimens.HairlineWidth,
                        color = borderColor,
                        shape = SeriesShapes.Card
                    )
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 頂部：勾選 + 原始黑板文字 + 信心度標籤
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .background(
                                    if (c.isSelected) colors.accent else colors.cardBg,
                                    SeriesShapes.Badge
                                )
                                .border(
                                    1.5.dp,
                                    if (c.isSelected) colors.accent else colors.inkMuted,
                                    SeriesShapes.Badge
                                )
                                .clickable { onToggleSelected(c.id) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (c.isSelected) {
                                Icon(Icons.Outlined.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            }
                        }
                        Text(
                            text = "原文：${c.rawOcrText}",
                            color = colors.inkMuted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .background(
                                if (needsAttention) colors.warningSoft else colors.accentSoft,
                                SeriesShapes.MicroTag
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = c.confidence.label,
                            color = if (needsAttention) colors.warning else colors.accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                if (needsAttention && c.needsReviewReason.isNotBlank()) {
                    Text(
                        text = "提醒：${c.needsReviewReason}",
                        color = colors.warning,
                        fontSize = 11.sp
                    )
                }

                // 類型快選
                SeriesFilterChipRow(
                    items = StudyEventType.entries,
                    selectedItem = c.type,
                    labelOf = { it.label },
                    onSelect = { if (it != null) onUpdateCandidate(c.id, null, null, null, it) },
                    allLabel = null
                )

                // 科目與範圍編輯
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = c.canonicalSubject,
                        onValueChange = { onUpdateCandidate(c.id, it, null, null, null) },
                        label = { Text("科目", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(0.45f)
                    )
                    OutlinedTextField(
                        value = c.scopeDetail,
                        onValueChange = { onUpdateCandidate(c.id, null, it, null, null) },
                        label = { Text("考試／作業範圍", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(0.55f)
                    )
                }

                // 若對照字典科目可快速點選
                if (profiles.isNotEmpty() && c.confidence == DetectionConfidence.LOW) {
                    SeriesFilterChipRow(
                        items = profiles.map { it.canonicalSubject },
                        selectedItem = profiles.map { it.canonicalSubject }.firstOrNull { it == c.canonicalSubject },
                        labelOf = { it },
                        onSelect = { if (it != null) onUpdateCandidate(c.id, it, null, null, null) },
                        allLabel = null
                    )
                }

                // 日期顯示與快速選擇列
                Text(
                    text = if (c.examDateKey != null) {
                        "日期：${XueerDateUtils.formatDisplayDate(c.examDateKey)}（${c.examDateKey}）"
                    } else {
                        "日期：尚未確定（請點下方快速指定）"
                    },
                    color = if (c.examDateKey == null) colors.warning else colors.inkPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickDateOptions.forEach { (label, dateKey) ->
                        FilterChip(
                            selected = c.examDateKey == dateKey,
                            onClick = { onUpdateCandidate(c.id, null, null, dateKey, null) },
                            label = { Text(label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.accentSoft,
                                selectedLabelColor = colors.accent
                            )
                        )
                    }
                }
            }
        }

        SeriesPrimaryButton(
            text = "確認並自動拆解排程（${candidates.count { it.isSelected }} 筆）",
            onClick = onConfirmAll
        )
        Spacer(modifier = Modifier.height(12.dp))
    }
}

// ==================== Tab 2: 手機 App 分類使用時間 ====================

@Composable
private fun AppUsageTab(
    state: XueerUiState,
    onSelectRange: (UsageRange) -> Unit,
    onSelectCategoryFilter: (AppUsageCategory?) -> Unit,
    onRefresh: () -> Unit,
    onOpenLimitDialog: () -> Unit,
    onClickApp: (AppUsageEntry) -> Unit
) {
    val colors = SeriesTheme.colors
    val context = LocalContext.current

    if (!state.hasUsagePermission) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SeriesSectionCard(
                title = "需要開啟使用情況存取權",
                icon = Icons.Outlined.HourglassTop
            ) {
                Text(
                    text = "開啟後，《學而》即可在完全離線的狀態下讀取手機上各 App 的使用時間，並依「社群、影音遊戲、學習工具、其他」分類統計。\n\n所有紀錄僅留在本機，不會上傳網路。",
                    color = colors.inkSecondary,
                    fontSize = 13.sp,
                    lineHeight = 20.sp
                )
                SeriesPrimaryButton(
                    text = "前往系統設定開啟權限",
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                        }
                    }
                )
            }
        }
        return
    }

    val totalMs = state.totalUsageMs
    val entertainmentMs = state.entertainmentUsageMs
    val limitMs = if (state.usageRange == UsageRange.TODAY) {
        state.dailyEntertainmentLimitMin * 60_000L
    } else {
        state.dailyEntertainmentLimitMin * 60_000L * 7L
    }
    val ratio = if (limitMs > 0L) (entertainmentMs.toFloat() / limitMs.toFloat()) else 0f
    val isOverLimit = entertainmentMs > limitMs

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        // 區間切換 + 重新整理
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    UsageRange.entries.forEach { range ->
                        FilterChip(
                            selected = state.usageRange == range,
                            onClick = { onSelectRange(range) },
                            label = { Text(range.label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.accentSoft,
                                selectedLabelColor = colors.accent
                            )
                        )
                    }
                }
                IconButton(onClick = onRefresh, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "重新整理",
                        tint = colors.inkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // 總時間與每日娛樂上限進度條
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.cardBg, SeriesShapes.Card)
                    .border(SeriesDimens.HairlineWidth, colors.hairline, SeriesShapes.Card)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Text(
                            text = "${state.usageRange.label}總螢幕使用",
                            color = colors.inkMuted,
                            fontSize = 11.sp
                        )
                        Text(
                            text = XueerDateUtils.formatDuration(totalMs),
                            color = colors.inkPrimary,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    TextButton(
                        onClick = onOpenLimitDialog,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "上限 ${state.dailyEntertainmentLimitMin} 分/日",
                            color = colors.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(SeriesDimens.HairlineWidth)
                        .background(colors.hairline)
                )

                // 每日娛樂時間上限進度條
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isOverLimit) "娛樂時間已超過上限" else "娛樂時間（社群＋影音遊戲）",
                            color = if (isOverLimit) colors.warning else colors.inkSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (isOverLimit) FontWeight.SemiBold else FontWeight.Normal
                        )
                        Text(
                            text = "${XueerDateUtils.formatDuration(entertainmentMs)} / ${XueerDateUtils.formatDuration(limitMs)}",
                            color = if (isOverLimit) colors.warning else colors.inkPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .background(colors.softSurface, SeriesShapes.MicroTag)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(ratio.coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .background(
                                    if (isOverLimit) colors.warning else colors.accent,
                                    SeriesShapes.MicroTag
                                )
                        )
                    }
                }
            }
        }

        // 四大分類圓餅圖與佔比統計
        item {
            SeriesSectionCard(title = "分類統計") {
                UsageCategoryPieChart(
                    usageByCategoryMs = state.usageByCategoryMs,
                    totalMs = totalMs
                )
            }
        }

        // 分類篩選列
        item {
            SeriesFilterChipRow(
                items = AppUsageCategory.entries,
                selectedItem = state.usageCategoryFilter,
                labelOf = { it.label },
                onSelect = onSelectCategoryFilter,
                allLabel = "全部 App"
            )
        }

        if (state.isUsageLoading) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("讀取使用紀錄中…", color = colors.inkMuted, fontSize = 12.sp)
                }
            }
        } else if (state.filteredUsageEntries.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("目前沒有符合的使用紀錄", color = colors.inkMuted, fontSize = 12.sp)
                }
            }
        } else {
            val maxEntryMs = state.filteredUsageEntries.maxOfOrNull { it.totalTimeMs } ?: 1L
            items(state.filteredUsageEntries, key = { it.packageName }) { entry ->
                val barRatio = (entry.totalTimeMs.toFloat() / maxEntryMs.toFloat()).coerceIn(0.03f, 1f)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.cardBg, SeriesShapes.Card)
                        .border(SeriesDimens.HairlineWidth, colors.hairline, SeriesShapes.Card)
                        .clickable { onClickApp(entry) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = entry.appName,
                                color = colors.inkPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            SeriesTag(text = entry.category.label)
                        }
                        Text(
                            text = XueerDateUtils.formatDuration(entry.totalTimeMs),
                            color = colors.inkSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(colors.softSurface, SeriesShapes.MicroTag)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(barRatio)
                                .fillMaxHeight()
                                .background(
                                    categoryChartColor(entry.category),
                                    SeriesShapes.MicroTag
                                )
                        )
                    }
                }
            }
            item {
                Text(
                    text = "點任一 App 可手動調整它的分類",
                    color = colors.inkMuted,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                )
            }
        }
    }
}

private fun categoryChartColor(category: AppUsageCategory): Color = when (category) {
    AppUsageCategory.SOCIAL -> Color(0xFF9B2C2C)      // 無印臙脂紅
    AppUsageCategory.MEDIA_GAME -> Color(0xFFC07A4B)  // 陶土橘棕
    AppUsageCategory.STUDY -> Color(0xFF3B5249)       // 抹茶綠
    AppUsageCategory.OTHER -> Color(0xFF9E9A90)       // 暖石炭灰
}

@Composable
private fun UsageCategoryPieChart(
    usageByCategoryMs: Map<AppUsageCategory, Long>,
    totalMs: Long
) {
    val colors = SeriesTheme.colors
    val slices = AppUsageCategory.entries.map { cat ->
        Triple(cat, usageByCategoryMs[cat] ?: 0L, categoryChartColor(cat))
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 無印風圓環圓餅圖
        Box(
            modifier = Modifier.size(124.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = 22.dp.toPx()
                val arcSize = Size(size.width - strokePx, size.height - strokePx)
                val topLeft = Offset(strokePx / 2f, strokePx / 2f)

                if (totalMs <= 0L) {
                    drawArc(
                        color = colors.softSurface,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Butt)
                    )
                } else {
                    var startAngle = -90f
                    val nonZeroCount = slices.count { it.second > 0L }
                    val gapAngle = if (nonZeroCount > 1) 1.5f else 0f

                    slices.forEach { (_, ms, sliceColor) ->
                        if (ms > 0L) {
                            val rawSweep = (ms.toFloat() / totalMs.toFloat()) * 360f
                            val sweep = (rawSweep - gapAngle).coerceAtLeast(1f)
                            drawArc(
                                color = sliceColor,
                                startAngle = startAngle,
                                sweepAngle = sweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokePx, cap = StrokeCap.Butt)
                            )
                            startAngle += rawSweep
                        }
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (totalMs > 0L) "分類佔比" else "無紀錄",
                    color = colors.inkMuted,
                    fontSize = 10.sp
                )
                if (totalMs > 0L) {
                    val entPct = ((slices.filter { it.first.isEntertainment }.sumOf { it.second } * 100L) / totalMs).toInt()
                    Text(
                        text = "娛樂 $entPct%",
                        color = colors.inkPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // 右側分類圖例（色點 + 名稱 + 百分比 + 時間）
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            slices.forEach { (cat, ms, sliceColor) ->
                val pct = if (totalMs > 0L) ((ms * 100L) / totalMs).toInt() else 0
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(sliceColor, CircleShape)
                        )
                        Text(
                            text = cat.label,
                            color = colors.inkPrimary,
                            fontSize = 12.sp
                        )
                    }
                    Text(
                        text = "$pct% · ${XueerDateUtils.formatDuration(ms)}",
                        color = colors.inkSecondary,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

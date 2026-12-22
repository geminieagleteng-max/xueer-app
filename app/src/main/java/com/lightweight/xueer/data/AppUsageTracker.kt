package com.lightweight.xueer.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import com.lightweight.xueer.model.AppUsageCategory
import com.lightweight.xueer.model.AppUsageEntry
import com.lightweight.xueer.model.UsageRange
import java.util.Calendar

object AppUsageTracker {

    fun hasUsagePermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun loadUsageEntries(
        context: Context,
        range: UsageRange,
        customCategories: Map<String, AppUsageCategory>
    ): List<AppUsageEntry> {
        if (!hasUsagePermission(context)) return emptyList()

        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return emptyList()
        val pm = context.packageManager

        val now = System.currentTimeMillis()
        val startCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (range == UsageRange.WEEK) {
                add(Calendar.DAY_OF_YEAR, -6)
            }
        }
        val startTime = startCal.timeInMillis

        val totalsByPkg: Map<String, Long> = if (range == UsageRange.TODAY) {
            val fromEvents = queryExactForegroundFromEvents(usm, startTime, now)
            if (fromEvents.isNotEmpty()) fromEvents else queryAggregatedStats(usm, startTime, now)
        } else {
            queryAggregatedStats(usm, startTime, now)
        }

        val selfPkg = context.packageName
        return totalsByPkg.entries
            .asSequence()
            .filter { (pkg, ms) ->
                ms >= 60_000L &&
                    pkg != selfPkg &&
                    !pkg.contains("launcher", ignoreCase = true) &&
                    pm.getLaunchIntentForPackage(pkg) != null
            }
            .map { (pkg, ms) ->
                val appInfo = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()
                val label = appInfo?.let { pm.getApplicationLabel(it).toString() } ?: pkg
                val category = customCategories[pkg] ?: inferCategory(pkg, appInfo)
                AppUsageEntry(
                    packageName = pkg,
                    appName = label,
                    totalTimeMs = ms,
                    category = category
                )
            }
            .sortedByDescending { it.totalTimeMs }
            .toList()
    }

    private fun queryExactForegroundFromEvents(
        usm: UsageStatsManager,
        startTime: Long,
        endTime: Long
    ): Map<String, Long> {
        val events = usm.queryEvents(startTime, endTime) ?: return emptyMap()
        val event = UsageEvents.Event()
        val activeStart = mutableMapOf<String, Long>()
        val totals = mutableMapOf<String, Long>()

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    activeStart[pkg] = event.timeStamp
                }
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED -> {
                    val started = activeStart.remove(pkg)
                    if (started != null && event.timeStamp > started) {
                        totals[pkg] = (totals[pkg] ?: 0L) + (event.timeStamp - started)
                    }
                }
            }
        }
        return totals
    }

    private fun queryAggregatedStats(
        usm: UsageStatsManager,
        startTime: Long,
        endTime: Long
    ): Map<String, Long> {
        val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, startTime, endTime)
            ?: return emptyMap()
        val totals = mutableMapOf<String, Long>()
        for (stat in stats) {
            if (stat.totalTimeInForeground > 0L) {
                totals[stat.packageName] = (totals[stat.packageName] ?: 0L) + stat.totalTimeInForeground
            }
        }
        return totals
    }

    private fun inferCategory(pkg: String, appInfo: ApplicationInfo?): AppUsageCategory {
        val lower = pkg.lowercase()

        // 學習工具優先
        val studyKeywords = listOf(
            "com.lightweight.", "notion", "anki", "quizlet", "forest", "duolingo",
            "classroom", "translate", "docs", "sheets", "slides", "drive",
            "photomath", "wolfram", "dict", "dictionary", "camscanner", "goodnotes",
            "onenote", "evernote", "kindle", "readmoo", "kobo", "calculator", "study"
        )
        if (studyKeywords.any { lower.contains(it) }) return AppUsageCategory.STUDY

        // 社群
        val socialKeywords = listOf(
            "instagram", "barcelona", "facebook", "orca", "jp.naver.line",
            "discord", "twitter", "snapchat", "whatsapp", "telegram",
            "tencent.mm", "dcard", "ptt", "reddit", "plurk", "messenger"
        )
        if (socialKeywords.any { lower.contains(it) }) return AppUsageCategory.SOCIAL

        // 影音與遊戲
        val mediaGameKeywords = listOf(
            "youtube", "tiktok", "musically", "bilibili", "twitch", "netflix",
            "disney", "spotify", "kkbox", "iqiyi", "bahamut",
            "supercell", "mihoyo", "hoyoverse", "garena", "riotgames",
            "minecraft", "roblox", "niantic", "pubg", "genshin", "honkai", "game"
        )
        if (mediaGameKeywords.any { lower.contains(it) }) return AppUsageCategory.MEDIA_GAME

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && appInfo != null) {
            return when (appInfo.category) {
                ApplicationInfo.CATEGORY_SOCIAL -> AppUsageCategory.SOCIAL
                ApplicationInfo.CATEGORY_GAME,
                ApplicationInfo.CATEGORY_VIDEO,
                ApplicationInfo.CATEGORY_AUDIO -> AppUsageCategory.MEDIA_GAME
                ApplicationInfo.CATEGORY_PRODUCTIVITY -> AppUsageCategory.STUDY
                else -> AppUsageCategory.OTHER
            }
        }
        return AppUsageCategory.OTHER
    }
}

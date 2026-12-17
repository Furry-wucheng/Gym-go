package com.gymgo.app.data.repo

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import androidx.sqlite.db.SimpleSQLiteQuery
import com.gymgo.app.data.db.BodyMetricEntity
import com.gymgo.app.data.db.GymGoDatabase
import com.gymgo.app.data.db.LoggedExerciseEntity
import com.gymgo.app.data.db.LoggedSetEntity
import com.gymgo.app.data.db.PlanCycleEntity
import com.gymgo.app.data.db.PlanDayEntity
import com.gymgo.app.data.db.PlanExerciseEntity
import com.gymgo.app.data.db.WorkoutSessionEntity
import com.gymgo.app.data.model.AiAdherenceSummary
import com.gymgo.app.data.model.AiBodySummary
import com.gymgo.app.data.model.AiCardioExercise
import com.gymgo.app.data.model.AiMetricChange
import com.gymgo.app.data.model.AiPlanSummary
import com.gymgo.app.data.model.AiReviewPackageJson
import com.gymgo.app.data.model.AiSessionSummary
import com.gymgo.app.data.model.AiStrengthExercise
import com.gymgo.app.data.model.AppJson
import com.gymgo.app.data.model.BodyMetricBackup
import com.gymgo.app.data.model.BodySide
import com.gymgo.app.data.model.CardioPreset
import com.gymgo.app.data.model.ExerciseType
import com.gymgo.app.data.model.FullBackupJson
import com.gymgo.app.data.model.LoggedExerciseBackup
import com.gymgo.app.data.model.LoggedSetBackup
import com.gymgo.app.data.model.MetricCondition
import com.gymgo.app.data.model.MetricType
import com.gymgo.app.data.model.PlanCycleBackup
import com.gymgo.app.data.model.PlanDayBackup
import com.gymgo.app.data.model.PlanExerciseBackup
import com.gymgo.app.data.model.WorkoutSessionBackup
import com.gymgo.app.data.model.decodeCardioPreset
import com.gymgo.app.data.prefs.SettingsDataStore
import com.gymgo.app.domain.DateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class ExportBackupRepository(
    private val context: Context,
    private val dbProvider: () -> GymGoDatabase,
    private val settingsDataStore: SettingsDataStore,
    private val onDatabaseReplaced: () -> Unit
) {
    private val db: GymGoDatabase get() = dbProvider()

    suspend fun buildAiReviewPackage(
        startDate: LocalDate,
        endDate: LocalDate
    ): AiReviewPackageJson = withContext(Dispatchers.IO) {
        val startIso = DateUtils.formatIso(startDate)
        val endIso = DateUtils.formatIso(endDate)
        val activeCycle = db.planDao().getActiveCycleForDate(endIso)
            ?: db.planDao().getActiveCycleForDate(startIso)
        val sessions = db.workoutDao().getSessionsInRange(startIso, endIso)
        val sessionByDate = sessions.associateBy { it.session.date }

        var plannedTrainingDays = 0
        var completedTrainingDays = 0
        val missedDates = mutableListOf<String>()
        val extraSessions = mutableListOf<String>()

        var cursor = startDate
        while (!cursor.isAfter(endDate)) {
            val iso = DateUtils.formatIso(cursor)
            val cycleForDay = db.planDao().getActiveCycleForDate(iso)
            val planDay = cycleForDay?.days?.firstOrNull { it.day.dayOfWeek == cursor.dayOfWeek.value }
            val session = sessionByDate[iso]
            val hasCompletedWork = session?.exercises?.any { ex -> ex.sets.any { it.completed } } == true

            if (planDay != null && !planDay.day.isRestDay) {
                plannedTrainingDays++
                if (hasCompletedWork) {
                    completedTrainingDays++
                } else {
                    missedDates += "$iso (${planDay.day.title})"
                }
            } else if (hasCompletedWork) {
                extraSessions += "$iso (${session?.session?.title ?: "加练"})"
            }
            cursor = cursor.plusDays(1)
        }

        val swappedList = mutableListOf<String>()
        val addedList = mutableListOf<String>()
        val planExerciseById = db.planDao().getAllExercises().associateBy { it.id }
        val sessionSummaries = sessions.mapNotNull { s ->
            val strength = mutableListOf<AiStrengthExercise>()
            val cardio = mutableListOf<AiCardioExercise>()
            for (exWithSets in s.sortedExercises) {
                val ex = exWithSets.exercise
                val planEx = ex.planExerciseId?.let { planExerciseById[it] }
                val isAdded = ex.planExerciseId == null
                if (ex.isSwapped) swappedList += "${s.session.date}: ${ex.name}"
                if (isAdded && exWithSets.sets.any { it.completed }) {
                    addedList += "${s.session.date}: ${ex.name}"
                }
                if (ex.type == ExerciseType.CARDIO.name) {
                    val set = exWithSets.sortedSets.firstOrNull()
                    if (set != null && (set.completed || set.durationSec != null)) {
                        val preset = decodeCardioPreset(ex.cardioPresetJson)
                            ?: decodeCardioPreset(planEx?.cardioPresetJson)
                        cardio += AiCardioExercise(
                            name = ex.name,
                            plannedRef = formatCardioPlannedRef(preset),
                            durationSec = set.durationSec,
                            inclinePct = set.inclinePct,
                            speedKmh = set.speedKmh,
                            avgHr = set.avgHr,
                            note = ex.note.trim(),
                            completed = set.completed
                        )
                    }
                } else {
                    val completedSets = exWithSets.sortedSets.filter { it.completed }
                    if (completedSets.isNotEmpty()) {
                        val cueForBasis = ex.cue.ifBlank { planEx?.cue.orEmpty() }
                        val weightBasis = inferWeightBasis(cueForBasis)
                        val repRange = ex.repRange.ifBlank { planEx?.repRange.orEmpty() }.trim()
                        val plannedRef = buildStrengthPlannedRef(ex, planEx, repRange, weightBasis)
                        val setStrings = completedSets.map { st ->
                            val w = st.weightKg?.let { "${DateUtils.formatWeight(it)}kg" } ?: "BW"
                            val r = st.reps?.toString() ?: "?"
                            val rir = st.rir?.let { " @RIR${DateUtils.formatNumber(it)}" } ?: ""
                            val warmup = if (st.isWarmup) "[W]" else ""
                            "$warmup$w×$r$rir"
                        }
                        strength += AiStrengthExercise(
                            name = ex.name,
                            targetMuscle = ex.targetMuscle,
                            isSwapped = ex.isSwapped,
                            isAdded = isAdded,
                            plannedRef = plannedRef,
                            repRange = repRange,
                            weightBasis = weightBasis,
                            note = ex.note.trim(),
                            sets = setStrings
                        )
                    }
                }
            }
            if (strength.isEmpty() && cardio.isEmpty() && s.session.note.isBlank()) {
                null
            } else {
                AiSessionSummary(
                    date = s.session.date,
                    title = s.session.title,
                    note = s.session.note,
                    strength = strength,
                    cardio = cardio
                )
            }
        }

        // Body metrics & sleep
        val rangeStartMillis = DateUtils.localDateStartMillis(startDate)
        val endMillis = DateUtils.localDateEndMillis(endDate)
        val allMetricsUpToEnd = db.bodyMetricDao().getAllMetrics().filter { it.timestamp <= endMillis }
        val metricStartMillis = DateUtils.localDateStartMillis(startDate.minusDays(7))
        val maWindowMetrics = allMetricsUpToEnd.filter { it.timestamp >= metricStartMillis }

        // Weight 7-day moving average (prefer FASTED; if none, fall back to all weights)
        val fastedWeights = maWindowMetrics.filter {
            it.metricType == MetricType.WEIGHT.name && it.condition == MetricCondition.FASTED.name
        }
        val weightSeriesRaw = (if (fastedWeights.isNotEmpty()) fastedWeights else maWindowMetrics.filter { it.metricType == MetricType.WEIGHT.name })
            .groupBy { DateUtils.millisToLocalDate(it.timestamp) }
            .mapValues { (_, list) -> list.map { it.value }.average() }
            .entries.sortedBy { it.key }
            .map { it.key to it.value }
        val maSeries = DateUtils.compute7DayMovingAverage(weightSeriesRaw)
            .filter { !it.first.isBefore(startDate) }
        val wStart = maSeries.firstOrNull()?.second?.round2()
        val wEnd = maSeries.lastOrNull()?.second?.round2()
        val wDelta = if (wStart != null && wEnd != null) (wEnd - wStart).round2() else null

        // Sleep average in range
        val rangeMetrics = allMetricsUpToEnd.filter { it.timestamp >= rangeStartMillis }
        val sleepValues = rangeMetrics.filter { it.metricType == MetricType.SLEEP.name }.map { it.value }
        val avgSleep = sleepValues.takeIf { it.isNotEmpty() }?.average()?.round2()

        // Measurements grouped by (metricType, side, condition): from selected startDate to latest
        // (falls back to latest pre-range baseline when no entry exists inside the range).
        val changes = allMetricsUpToEnd
            .filter { it.metricType != MetricType.SLEEP.name }
            .groupBy { Triple(it.metricType, it.side, it.condition) }
            .mapNotNull { (key, list) ->
                val sorted = list.sortedBy { it.timestamp }
                val inRange = sorted.filter { it.timestamp >= rangeStartMillis }
                val first = inRange.firstOrNull() ?: sorted.lastOrNull() ?: return@mapNotNull null
                val last = inRange.lastOrNull() ?: first
                val type = runCatching { MetricType.valueOf(key.first) }.getOrNull() ?: return@mapNotNull null
                val side = runCatching { BodySide.valueOf(key.second) }.getOrDefault(BodySide.NONE)
                val cond = runCatching { MetricCondition.valueOf(key.third) }.getOrDefault(MetricCondition.NONE)
                AiMetricChange(
                    metric = type.label,
                    side = side.shortLabel,
                    condition = cond.label,
                    unit = type.unit,
                    startDate = DateUtils.formatIso(DateUtils.millisToLocalDate(first.timestamp)),
                    startValue = first.value.round2(),
                    endDate = DateUtils.formatIso(DateUtils.millisToLocalDate(last.timestamp)),
                    endValue = last.value.round2(),
                    delta = (last.value - first.value).round2()
                )
            }
            .sortedWith(compareBy({ it.metric }, { it.condition }, { it.side }))

        val fitnessGoal = settingsDataStore.getSettings().fitnessGoal

        AiReviewPackageJson(
            rangeStart = startIso,
            rangeEnd = endIso,
            generatedAt = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE),
            fitnessGoal = fitnessGoal,
            activePlan = activeCycle?.cycle?.let {
                AiPlanSummary(it.title, it.startDate, it.endDate, it.desc)
            },
            activePlanJson = activeCycle?.toJsonDto(),
            adherence = AiAdherenceSummary(
                plannedTrainingDays = plannedTrainingDays,
                completedTrainingDays = completedTrainingDays,
                missedDates = missedDates,
                extraSessions = extraSessions,
                swappedExercises = swappedList,
                adHocAddedExercises = addedList
            ),
            sessions = sessionSummaries,
            bodyMetrics = AiBodySummary(
                weight7DayAvgStart = wStart,
                weight7DayAvgEnd = wEnd,
                weight7DayAvgDelta = wDelta,
                avgSleepHours = avgSleep,
                measurements = changes
            )
        )
    }

    fun formatAiReviewAsMarkdown(pkg: AiReviewPackageJson): String = buildString {
        appendLine("# 健身周期复盘包 (${pkg.rangeStart} ~ ${pkg.rangeEnd})")
        appendLine()
        appendLine("> **声明**：以下内容均为**上一阶段（${pkg.rangeStart} ~ ${pkg.rangeEnd}）的实际计划与执行记录**，仅供复盘评估与制定下一阶段新计划参考，请勿将其误认为新阶段的待执行计划。")
        appendLine()
        if (pkg.fitnessGoal.isNotBlank()) {
            appendLine("## 0. 总体健身目标与背景")
            appendLine(pkg.fitnessGoal.trim())
            appendLine()
        }
        pkg.activePlan?.let { p ->
            appendLine("## 1. 上阶段实际计划与阶段目标")
            appendLine("- **${p.title}** (${p.startDate} ~ ${p.endDate})")
            if (p.desc.isNotBlank()) {
                appendLine()
                appendLine(p.desc.trim())
            }
            appendLine()
        }
        appendLine("## 2. 执行完成度")
        val rate = if (pkg.adherence.plannedTrainingDays > 0) {
            (pkg.adherence.completedTrainingDays * 100 / pkg.adherence.plannedTrainingDays)
        } else 0
        appendLine("- 计划训练日：${pkg.adherence.completedTrainingDays}/${pkg.adherence.plannedTrainingDays} (${rate}%)")
        if (pkg.adherence.missedDates.isNotEmpty()) {
            appendLine("- 漏训：${pkg.adherence.missedDates.joinToString("、")}")
        }
        if (pkg.adherence.extraSessions.isNotEmpty()) {
            appendLine("- 额外加练：${pkg.adherence.extraSessions.joinToString("、")}")
        }
        if (pkg.adherence.swappedExercises.isNotEmpty()) {
            appendLine("- 替补替换：${pkg.adherence.swappedExercises.joinToString("、")}")
        }
        if (pkg.adherence.adHocAddedExercises.isNotEmpty()) {
            appendLine("- 临时加动作：${pkg.adherence.adHocAddedExercises.joinToString("、")}")
        }
        appendLine()

        appendLine("## 3. 身体围度与睡眠")
        if (pkg.bodyMetrics.weight7DayAvgEnd != null) {
            val wStart = pkg.bodyMetrics.weight7DayAvgStart
            val wEnd = pkg.bodyMetrics.weight7DayAvgEnd
            val wDelta = pkg.bodyMetrics.weight7DayAvgDelta
            val endStr = "${DateUtils.formatNumber(wEnd)}kg"
            if (wStart == null || wStart == wEnd || wDelta == 0.0) {
                appendLine("- 体重 7 日均重：$endStr")
            } else {
                val startStr = "${DateUtils.formatNumber(wStart)}kg"
                val sign = if ((wDelta ?: 0.0) > 0) "+" else ""
                val deltaStr = wDelta?.let { " ($sign${DateUtils.formatNumber(it)}kg)" } ?: ""
                appendLine("- 体重 7 日均重：$startStr → $endStr$deltaStr")
            }
        }
        if (pkg.bodyMetrics.avgSleepHours != null) {
            appendLine("- 平均睡眠：${DateUtils.formatSleepHours(pkg.bodyMetrics.avgSleepHours)}")
        }
        pkg.bodyMetrics.measurements.forEach { m ->
            val sideTag = if (m.side.isNotEmpty()) "(${m.side})" else ""
            val condTag = if (m.condition.isNotEmpty() && m.condition != "无") "[${m.condition}]" else ""
            if (m.startDate == m.endDate || m.delta == 0.0) {
                appendLine("- ${m.metric}$sideTag$condTag：${DateUtils.formatNumber(m.endValue)}${m.unit} (${m.endDate})")
            } else {
                val sign = if (m.delta > 0) "+" else ""
                appendLine("- ${m.metric}$sideTag$condTag：${DateUtils.formatNumber(m.startValue)} → ${DateUtils.formatNumber(m.endValue)}${m.unit} ($sign${DateUtils.formatNumber(m.delta)}, ${m.startDate}~${m.endDate})")
            }
        }
        appendLine()

        appendLine("## 4. 上阶段实际训练明细")
        appendLine("> 口径说明：标注 `(单边)` 为单侧负重，`(插片)` 为器械插片，`/侧` 为单侧次数；`BW` 表示自重或未填重量，`[W]` 为热身组，`[换]` 为替补动作，`[加]` 为临时加练。")
        if (pkg.sessions.isEmpty()) {
            appendLine("- 该区间暂无已完成训练记录。")
        } else {
            pkg.sessions.forEach { s ->
                appendLine("### ${s.date} · ${s.title}")
                s.strength.forEach { ex ->
                    val flags = buildList {
                        if (ex.isSwapped) add("换")
                        if (ex.isAdded) add("加")
                    }.takeIf { it.isNotEmpty() }?.joinToString(",", "[", "]") ?: ""
                    val muscle = ex.targetMuscle.takeIf { it.isNotBlank() }?.let { "($it)" } ?: ""
                    val ref = ex.plannedRef?.takeIf { it.isNotBlank() }?.let { " [计划: $it]" } ?: ""
                    val noteSuffix = ex.note.takeIf { it.isNotBlank() }?.let { " — 注：$it" } ?: ""
                    appendLine("- ${ex.name}$muscle$flags$ref: ${ex.sets.joinToString(", ")}$noteSuffix")
                }
                s.cardio.forEach { c ->
                    val parts = buildList {
                        c.durationSec?.let { add(DateUtils.formatDurationReadable(it)) }
                        c.inclinePct?.let { add("坡度${DateUtils.formatNumber(it)}%") }
                        c.speedKmh?.let { add("速度${DateUtils.formatNumber(it)}") }
                        c.avgHr?.let { add("心率${it}bpm") }
                    }
                    val status = if (c.completed) "✓" else "未完成"
                    val ref = c.plannedRef?.takeIf { it.isNotBlank() }?.let { " [计划: $it]" } ?: ""
                    val noteSuffix = c.note.takeIf { it.isNotBlank() }?.let { " — 注：$it" } ?: ""
                    appendLine("- [有氧] ${c.name}$ref: ${parts.joinToString(" / ")} ($status)$noteSuffix")
                }
                if (s.note.isNotBlank()) {
                    appendLine("  > 当日备注：${s.note}")
                }
            }
        }
        appendLine()

        appendLine("## 5. 给 AI 的输出要求与训练计划 JSON 格式")
        appendLine("请结合以上总体目标、阶段目标、身体数据变化与训练明细给出复盘建议。")
        appendLine("如果需要生成**下一周期或调整后的训练计划**，请**严格保持下方 JSON 的字段名与结构**，完整放入单个 ```json 代码块中（不要拆段，不要加注释），以便我直接导入 GymGo App：")
        appendLine("- `dayOfWeek` 为 `1`（周一）到 `7`（周日）；休息日设 `isRestDay: true`，如有可选恢复有氧仍可放入 `exercises`。")
        appendLine("- 单侧动作请在 `repRange` 中注明 `/侧`（如 `\"12-15/侧\"`）；单边哑铃请在 `cue` 开头标注 `[单边重量]`，插片器械标注 `[插片]`。")
        appendLine("- 力量动作 `restSeconds` 为组间休息秒数（可选，也可提供 `setRestSeconds` 数组）；有氧动作 `type` 为 `\"CARDIO\"`，使用 `cardioPreset`（`durationSec` 单位为秒）。")
        appendLine()
        val planJsonText = if (pkg.activePlanJson != null) {
            appendLine("> **说明**：下方 JSON 为**上一阶段实际使用的原计划**（仅作为结构参考与微调基准，并非新计划；实际完成情况请以第 4 节为准）。")
            appendLine()
            AppJson.encodeToString(pkg.activePlanJson)
        } else {
            appendLine("> **说明**：当前无生效周期，下方为**最小 JSON 结构模板**。")
            appendLine()
            MINIMAL_PLAN_TEMPLATE_JSON
        }
        appendLine("```json")
        appendLine(planJsonText)
        appendLine("```")
    }

    fun formatAiReviewAsJson(pkg: AiReviewPackageJson): String = AppJson.encodeToString(pkg)

    suspend fun exportFullBackupJson(): String = withContext(Dispatchers.IO) {
        val goal = settingsDataStore.getSettings().fitnessGoal.takeIf { it.isNotBlank() }
        val backup = FullBackupJson(
            schemaVersion = 2,
            exportedAt = System.currentTimeMillis(),
            fitnessGoal = goal,
            planCycles = db.planDao().getAllCycles().map {
                PlanCycleBackup(it.id, it.title, it.desc, it.startDate, it.endDate, it.createdAt)
            },
            planDays = db.planDao().getAllDays().map {
                PlanDayBackup(it.id, it.cycleId, it.dayOfWeek, it.title, it.summary, it.isRestDay)
            },
            planExercises = db.planDao().getAllExercises().map {
                PlanExerciseBackup(
                    it.id, it.planDayId, it.orderIndex, it.name, it.type, it.targetMuscle,
                    it.targetSets, it.repRange, it.targetRir, it.defaultWeightKg, it.restSeconds,
                    it.setRestSecondsJson, it.cardioPresetJson, it.cue, it.alternativesJson
                )
            },
            workoutSessions = db.workoutDao().getAllSessions().map {
                WorkoutSessionBackup(it.id, it.date, it.cycleId, it.planDayId, it.title, it.startedAt, it.finishedAt, it.note)
            },
            loggedExercises = db.workoutDao().getAllLoggedExercises().map {
                LoggedExerciseBackup(
                    it.id, it.sessionId, it.planExerciseId, it.name, it.type, it.targetMuscle,
                    it.orderIndex, it.isSwapped, it.note, it.cue, it.repRange, it.targetRir,
                    it.restSeconds, it.setRestSecondsJson, it.cardioPresetJson, it.alternativesJson
                )
            },
            loggedSets = db.workoutDao().getAllLoggedSets().map {
                LoggedSetBackup(
                    it.id, it.loggedExerciseId, it.setIndex, it.isWarmup, it.weightKg, it.reps,
                    it.rir, it.restSeconds, it.durationSec, it.inclinePct, it.speedKmh, it.avgHr, it.completed, it.completedAt
                )
            },
            bodyMetrics = db.bodyMetricDao().getAllMetrics().map {
                BodyMetricBackup(it.id, it.timestamp, it.metricType, it.side, it.condition, it.value, it.quality, it.note)
            }
        )
        AppJson.encodeToString(backup)
    }

    suspend fun importFullBackupJson(rawJson: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val backup = AppJson.decodeFromString<FullBackupJson>(rawJson)
            db.withTransaction {
                db.planDao().deleteAllCycles()
                db.workoutDao().deleteAllSessions()
                db.bodyMetricDao().deleteAll()

                db.planDao().insertCyclesRaw(backup.planCycles.map {
                    PlanCycleEntity(it.id, it.title, it.desc, it.startDate, it.endDate, it.createdAt)
                })
                db.planDao().insertDays(backup.planDays.map {
                    PlanDayEntity(it.id, it.cycleId, it.dayOfWeek, it.title, it.summary, it.isRestDay)
                })
                db.planDao().insertExercises(backup.planExercises.map {
                    PlanExerciseEntity(
                        it.id, it.planDayId, it.orderIndex, it.name, it.type, it.targetMuscle,
                        it.targetSets, it.repRange, it.targetRir, it.defaultWeightKg, it.restSeconds,
                        it.setRestSecondsJson, it.cardioPresetJson, it.cue, it.alternativesJson
                    )
                })
                db.workoutDao().insertSessionsRaw(backup.workoutSessions.map {
                    WorkoutSessionEntity(it.id, it.date, it.cycleId, it.planDayId, it.title, it.startedAt, it.finishedAt, it.note)
                })
                db.workoutDao().insertLoggedExercises(backup.loggedExercises.map {
                    LoggedExerciseEntity(
                        it.id, it.sessionId, it.planExerciseId, it.name, it.type, it.targetMuscle,
                        it.orderIndex, it.isSwapped, it.note, it.cue, it.repRange, it.targetRir,
                        it.restSeconds, it.setRestSecondsJson, it.cardioPresetJson, it.alternativesJson
                    )
                })
                db.workoutDao().insertLoggedSets(backup.loggedSets.map {
                    LoggedSetEntity(
                        it.id, it.loggedExerciseId, it.setIndex, it.isWarmup, it.weightKg, it.reps,
                        it.rir, it.restSeconds, it.durationSec, it.inclinePct, it.speedKmh, it.avgHr, it.completed, it.completedAt
                    )
                })
                db.bodyMetricDao().insertAll(backup.bodyMetrics.map {
                    BodyMetricEntity(it.id, it.timestamp, it.metricType, it.side, it.condition, it.value, it.quality, it.note)
                })
            }
            if (backup.fitnessGoal != null) {
                settingsDataStore.setFitnessGoal(backup.fitnessGoal)
            }
        }
    }

    suspend fun exportDatabaseFile(targetUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            // Flush WAL into main db file before copying
            db.openHelper.writableDatabase.query(SimpleSQLiteQuery("PRAGMA wal_checkpoint(FULL)")).close()
            val dbFile = context.getDatabasePath(GymGoDatabase.DB_NAME)
            require(dbFile.exists()) { "数据库文件不存在" }
            context.contentResolver.openOutputStream(targetUri)?.use { out ->
                FileInputStream(dbFile).use { input ->
                    input.copyTo(out)
                }
            } ?: error("无法打开导出目标文件")
            Unit
        }
    }

    suspend fun importDatabaseFile(sourceUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val dbFile = context.getDatabasePath(GymGoDatabase.DB_NAME)
            val tempFile = File(context.cacheDir, "restore_temp.db")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(tempFile).use { out ->
                    input.copyTo(out)
                }
            } ?: error("无法读取备份文件")

            // Basic SQLite header check: "SQLite format 3\u0000"
            val header = ByteArray(16)
            FileInputStream(tempFile).use { it.read(header) }
            val magic = String(header, Charsets.US_ASCII)
            require(magic.startsWith("SQLite format 3")) { "所选文件不是有效的 SQLite 数据库" }

            GymGoDatabase.closeAndReset()
            File("${dbFile.path}-wal").delete()
            File("${dbFile.path}-shm").delete()
            FileInputStream(tempFile).use { input ->
                FileOutputStream(dbFile).use { out ->
                    input.copyTo(out)
                }
            }
            tempFile.delete()
            onDatabaseReplaced()
        }
    }

    private fun inferWeightBasis(cue: String): String? = when {
        cue.contains("单边") || cue.contains("单侧") -> "PER_SIDE"
        cue.contains("插片") || cue.contains("本机") -> "STACK"
        else -> null
    }

    private fun buildStrengthPlannedRef(
        ex: LoggedExerciseEntity,
        planEx: PlanExerciseEntity?,
        repRange: String,
        weightBasis: String?
    ): String? {
        val basisTag = when (weightBasis) {
            "PER_SIDE" -> "(单边)"
            "STACK" -> "(插片)"
            else -> ""
        }
        val sets = planEx?.targetSets?.takeIf { it > 0 }
        val rir = ex.targetRir.ifBlank { planEx?.targetRir.orEmpty() }.trim()
        val weight = planEx?.defaultWeightKg
        val parts = buildList {
            if (sets != null && repRange.isNotBlank()) {
                add("${sets}×$repRange")
            } else if (repRange.isNotBlank()) {
                add(repRange)
            } else if (sets != null) {
                add("${sets}组")
            }
            if (weight != null) {
                add("@${DateUtils.formatWeight(weight)}kg$basisTag")
            } else if (basisTag.isNotEmpty()) {
                add(basisTag)
            }
            if (rir.isNotBlank()) {
                add("RIR$rir")
            }
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" ")
    }

    private fun formatCardioPlannedRef(preset: CardioPreset?): String? {
        if (preset == null) return null
        val parts = buildList {
            if (preset.durationSec > 0) add(DateUtils.formatDurationReadable(preset.durationSec))
            preset.inclinePct?.let { add("坡度${DateUtils.formatNumber(it)}%") }
            preset.speedKmh?.let { add("速度${DateUtils.formatNumber(it)}") }
            preset.targetHrHint.takeIf { it.isNotBlank() }?.let { add(it) }
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" / ")
    }

    private fun Double.round2(): Double = String.format(Locale.US, "%.2f", this).toDouble()

    companion object {
        private val MINIMAL_PLAN_TEMPLATE_JSON = """
            {
              "title": "训练计划名称",
              "desc": "【周期目标】...\n【核心微调】...",
              "startDate": "2026-12-29",
              "endDate": "2027-01-11",
              "days": [
                {
                  "dayOfWeek": 1,
                  "title": "示例训练日",
                  "summary": "简述",
                  "isRestDay": false,
                  "exercises": [
                    {
                      "name": "上斜哑铃推胸",
                      "type": "STRENGTH",
                      "targetMuscle": "上胸",
                      "targetSets": 3,
                      "repRange": "8-12",
                      "targetRir": "2",
                      "defaultWeightKg": 22.0,
                      "restSeconds": 150,
                      "cue": "[单边重量] 凳角15-30°，控制下降。",
                      "alternatives": [{ "name": "上斜器械推胸" }]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
    }
}

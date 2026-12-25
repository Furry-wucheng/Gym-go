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
import com.gymgo.app.data.model.AiMetricPoint
import com.gymgo.app.data.model.AiPlanSummary
import com.gymgo.app.data.model.AiReviewPackageJson
import com.gymgo.app.data.model.AiSessionSummary
import com.gymgo.app.data.model.AiSleepSummary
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
import com.gymgo.app.data.model.SleepQuality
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
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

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
        val bodySummary = buildAiBodySummary(
            allMetrics = db.bodyMetricDao().getAllMetrics(),
            startDate = startDate,
            endDate = endDate
        )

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
            bodyMetrics = bodySummary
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

        appendLine("## 3. 身体围度与睡眠 (${pkg.rangeStart} ~ ${pkg.rangeEnd})")
        append(formatBodySummaryMarkdown(pkg.bodyMetrics, pkg.rangeEnd))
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

    companion object {
        private data class DailyMetricRecord(
            val date: LocalDate,
            val value: Double,
            val quality: String? = null,
            val note: String = ""
        )

        fun buildAiBodySummary(
            allMetrics: List<BodyMetricEntity>,
            startDate: LocalDate,
            endDate: LocalDate,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): AiBodySummary {
            val metricsUpToEnd = allMetrics
                .filter { !DateUtils.millisToLocalDate(it.timestamp, zoneId).isAfter(endDate) }
                .sortedBy { it.timestamp }

            // 1. Weight 7-day moving average (prefer FASTED if any exist up to endDate)
            val allWeights = metricsUpToEnd.filter { it.metricType == MetricType.WEIGHT.name }
            val fastedWeights = allWeights.filter { it.condition == MetricCondition.FASTED.name }
            val chosenWeights = if (fastedWeights.isNotEmpty()) fastedWeights else allWeights
            val dailyWeights = chosenWeights
                .groupBy { DateUtils.millisToLocalDate(it.timestamp, zoneId) }
                .mapValues { (_, list) -> list.map { it.value }.average() }
                .entries.sortedBy { it.key }
                .map { it.key to it.value }
            val allMa = DateUtils.compute7DayMovingAverage(dailyWeights)
            val preRangeMa = allMa.filter { it.first.isBefore(startDate) }
            val inRangeMa = allMa.filter { !it.first.isBefore(startDate) }

            val wBaselineFromPre = inRangeMa.size == 1 && preRangeMa.isNotEmpty()
            val wBaselinePoint = when {
                inRangeMa.isEmpty() -> null
                wBaselineFromPre -> preRangeMa.last()
                else -> inRangeMa.first()
            }
            val wEndPoint = inRangeMa.lastOrNull()
            val wStart = wBaselinePoint?.second?.round2Value()
            val wEnd = wEndPoint?.second?.round2Value()
            val wDelta = if (wStart != null && wEnd != null) (wEnd - wStart).round2Value() else null
            val wSeriesRaw = buildList {
                if (wBaselineFromPre && wBaselinePoint != null) add(wBaselinePoint)
                addAll(inRangeMa)
            }
            val wSeries = wSeriesRaw.mapIndexed { idx, (date, value) ->
                val rounded = value.round2Value()
                val prev = if (idx > 0) wSeriesRaw[idx - 1].second.round2Value() else null
                AiMetricPoint(
                    date = DateUtils.formatIso(date),
                    value = rounded,
                    deltaFromPrev = prev?.let { (rounded - it).round2Value() }
                )
            }

            // 2. Sleep progression & previous equal-length period comparison
            val dailySleep = metricsUpToEnd
                .filter { it.metricType == MetricType.SLEEP.name }
                .groupBy { DateUtils.millisToLocalDate(it.timestamp, zoneId) }
                .entries.sortedBy { it.key }
                .map { (date, list) ->
                    val latest = list.last()
                    DailyMetricRecord(
                        date = date,
                        value = latest.value,
                        quality = SleepQuality.fromString(latest.quality)?.label,
                        note = latest.note.trim()
                    )
                }
            val inRangeSleep = dailySleep.filter { !it.date.isBefore(startDate) }
            val sleepSummary = if (inRangeSleep.isNotEmpty()) {
                val avgHours = inRangeSleep.map { it.value }.average().round2Value()
                val minHours = inRangeSleep.minOf { it.value }.round2Value()
                val maxHours = inRangeSleep.maxOf { it.value }.round2Value()
                val rangeDays = ChronoUnit.DAYS.between(startDate, endDate).coerceAtLeast(0L) + 1L
                val prevStart = startDate.minusDays(rangeDays)
                val prevEnd = startDate.minusDays(1)
                val prevSleep = dailySleep.filter { !it.date.isBefore(prevStart) && !it.date.isAfter(prevEnd) }
                val prevAvg = prevSleep.takeIf { it.isNotEmpty() }?.map { it.value }?.average()?.round2Value()
                val deltaHours = prevAvg?.let { (avgHours - it).round2Value() }
                val sleepPoints = inRangeSleep.mapIndexed { idx, rec ->
                    val rounded = rec.value.round2Value()
                    val prev = if (idx > 0) inRangeSleep[idx - 1].value.round2Value() else null
                    AiMetricPoint(
                        date = DateUtils.formatIso(rec.date),
                        value = rounded,
                        deltaFromPrev = prev?.let { (rounded - it).round2Value() },
                        quality = rec.quality,
                        note = rec.note
                    )
                }
                AiSleepSummary(
                    avgHours = avgHours,
                    prevPeriodAvgHours = prevAvg,
                    deltaHours = deltaHours,
                    minHours = minHours,
                    maxHours = maxHours,
                    records = sleepPoints
                )
            } else {
                null
            }

            // 3. Body measurements grouped by (metricType, side, condition)
            val changes = metricsUpToEnd
                .filter { it.metricType != MetricType.SLEEP.name }
                .groupBy { Triple(it.metricType, it.side, it.condition) }
                .mapNotNull { (key, list) ->
                    val type = runCatching { MetricType.valueOf(key.first) }.getOrNull() ?: return@mapNotNull null
                    val side = runCatching { BodySide.valueOf(key.second) }.getOrDefault(BodySide.NONE)
                    val cond = runCatching { MetricCondition.valueOf(key.third) }.getOrDefault(MetricCondition.NONE)
                    val daily = list
                        .groupBy { DateUtils.millisToLocalDate(it.timestamp, zoneId) }
                        .entries.sortedBy { it.key }
                        .map { (date, dayList) ->
                            val latest = dayList.last()
                            DailyMetricRecord(
                                date = date,
                                value = latest.value,
                                note = latest.note.trim()
                            )
                        }
                    val preRange = daily.filter { it.date.isBefore(startDate) }
                    val inRange = daily.filter { !it.date.isBefore(startDate) }

                    val hasInRange = inRange.isNotEmpty()
                    val baselineFromPre: Boolean
                    val rawPoints: List<DailyMetricRecord>

                    when {
                        inRange.size >= 2 -> {
                            baselineFromPre = false
                            rawPoints = inRange
                        }
                        inRange.size == 1 && preRange.isNotEmpty() -> {
                            baselineFromPre = true
                            rawPoints = listOf(preRange.last(), inRange.first())
                        }
                        inRange.size == 1 -> {
                            baselineFromPre = false
                            rawPoints = inRange
                        }
                        preRange.size >= 2 -> {
                            baselineFromPre = true
                            rawPoints = preRange.takeLast(2)
                        }
                        preRange.size == 1 -> {
                            baselineFromPre = true
                            rawPoints = preRange
                        }
                        else -> return@mapNotNull null
                    }

                    val first = rawPoints.first()
                    val last = rawPoints.last()
                    val startVal = first.value.round2Value()
                    val endVal = last.value.round2Value()
                    val points = rawPoints.mapIndexed { idx, rec ->
                        val rounded = rec.value.round2Value()
                        val prev = if (idx > 0) rawPoints[idx - 1].value.round2Value() else null
                        AiMetricPoint(
                            date = DateUtils.formatIso(rec.date),
                            value = rounded,
                            deltaFromPrev = prev?.let { (rounded - it).round2Value() },
                            note = rec.note
                        )
                    }

                    AiMetricChange(
                        metric = type.label,
                        side = side.shortLabel,
                        condition = cond.label,
                        unit = type.unit,
                        startDate = DateUtils.formatIso(first.date),
                        startValue = startVal,
                        endDate = DateUtils.formatIso(last.date),
                        endValue = endVal,
                        delta = (endVal - startVal).round2Value(),
                        hasInRangeData = hasInRange,
                        baselineFromPreRange = baselineFromPre,
                        points = points
                    )
                }
                .sortedWith(compareBy({ !it.hasInRangeData }, { it.metric }, { it.condition }, { it.side }))

            return AiBodySummary(
                weight7DayAvgStart = wStart,
                weight7DayAvgEnd = wEnd,
                weight7DayAvgDelta = wDelta,
                weight7DayAvgBaselineDate = wBaselinePoint?.first?.let(DateUtils::formatIso),
                weight7DayAvgEndDate = wEndPoint?.first?.let(DateUtils::formatIso),
                weight7DayAvgBaselineFromPreRange = wBaselineFromPre,
                weight7DayAvgSeries = wSeries,
                avgSleepHours = sleepSummary?.avgHours,
                sleepSummary = sleepSummary,
                measurements = changes
            )
        }

        fun formatBodySummaryMarkdown(body: AiBodySummary, rangeEnd: String): String = buildString {
            val refYear = rangeEnd.take(4)
            var wroteAny = false

            // 1. Weight 7-day moving average
            val wEnd = body.weight7DayAvgEnd
            if (wEnd != null) {
                wroteAny = true
                val wStart = body.weight7DayAvgStart
                val wDelta = body.weight7DayAvgDelta
                val startDate = body.weight7DayAvgBaselineDate
                val endDate = body.weight7DayAvgEndDate
                if (wStart != null && wDelta != null && startDate != null && endDate != null && startDate != endDate) {
                    val scopeLabel = if (body.weight7DayAvgBaselineFromPreRange) {
                        "对比期前基准 $startDate → $endDate"
                    } else {
                        "$startDate ~ $endDate"
                    }
                    appendLine(
                        "- 体重 7 日均重：${DateUtils.formatNumber(wStart)} → ${DateUtils.formatNumber(wEnd)}kg" +
                            " (${formatSignedDelta(wDelta, "kg")}，$scopeLabel)"
                    )
                } else {
                    val dateTag = endDate?.let { "（$it 首次记录，暂无更早基准可对比）" } ?: ""
                    appendLine("- 体重 7 日均重：${DateUtils.formatNumber(wEnd)}kg$dateTag")
                }
                if (body.weight7DayAvgSeries.size >= 2) {
                    val seriesStr = body.weight7DayAvgSeries.joinToString(" → ") { pt ->
                        val d = compactDate(pt.date, refYear)
                        val deltaPart = pt.deltaFromPrev?.let { " (${formatSignedDelta(it)})" } ?: ""
                        "$d ${DateUtils.formatNumber(pt.value)}$deltaPart"
                    }
                    appendLine("  - 均重变化：$seriesStr")
                }
            }

            // 2. Sleep summary & daily records
            val sleep = body.sleepSummary
            if (sleep != null) {
                wroteAny = true
                val details = buildList {
                    if (sleep.prevPeriodAvgHours != null && sleep.deltaHours != null) {
                        add("较上一周期 ${DateUtils.formatSleepHours(sleep.prevPeriodAvgHours)}，${formatSignedSleepDelta(sleep.deltaHours)}")
                    }
                    if (sleep.records.size >= 2) {
                        add("范围 ${DateUtils.formatSleepHours(sleep.minHours)} ~ ${DateUtils.formatSleepHours(sleep.maxHours)}")
                    }
                    add("共 ${sleep.records.size} 天")
                }.joinToString("；")
                appendLine("- 睡眠时长：均值 ${DateUtils.formatSleepHours(sleep.avgHours)}（$details）")
                if (sleep.records.isNotEmpty()) {
                    val dailyStr = sleep.records.joinToString(" → ") { rec ->
                        val d = compactDate(rec.date, refYear)
                        val extras = buildList {
                            rec.quality?.takeIf { it.isNotBlank() }?.let { add(it) }
                            rec.note.takeIf { it.isNotBlank() }?.let { add(it) }
                        }.takeIf { it.isNotEmpty() }?.joinToString("，", "(", ")") ?: ""
                        "$d ${DateUtils.formatSleepHours(rec.value)}$extras"
                    }
                    appendLine("  - 逐日记录：$dailyStr")
                }
            } else if (body.avgSleepHours != null) {
                wroteAny = true
                appendLine("- 平均睡眠：${DateUtils.formatSleepHours(body.avgSleepHours)}")
            }

            // 3. Measurements inside range vs. pre-range-only reference
            val inRangeMeasurements = body.measurements.filter { it.hasInRangeData }
            val preRangeOnlyMeasurements = body.measurements.filter { !it.hasInRangeData }

            inRangeMeasurements.forEach { m ->
                wroteAny = true
                val label = formatMetricLabel(m)
                if (m.startDate == m.endDate) {
                    appendLine("- $label：${DateUtils.formatNumber(m.endValue)}${m.unit}（${m.endDate} 首次记录，暂无更早基准可对比）")
                } else {
                    val rangeTag = if (m.baselineFromPreRange) {
                        "对比期前基准 ${m.startDate} → ${m.endDate}"
                    } else {
                        "${m.startDate} ~ ${m.endDate}"
                    }
                    appendLine(
                        "- $label：${DateUtils.formatNumber(m.startValue)} → ${DateUtils.formatNumber(m.endValue)}${m.unit}" +
                            " (${formatSignedDelta(m.delta, m.unit)}，$rangeTag)"
                    )
                    if (m.points.size >= 3) {
                        val trail = m.points.joinToString(" → ") { pt ->
                            val d = compactDate(pt.date, refYear)
                            val deltaPart = pt.deltaFromPrev?.let { " (${formatSignedDelta(it)})" } ?: ""
                            val notePart = pt.note.takeIf { it.isNotBlank() }?.let { "[$it]" } ?: ""
                            "$d ${DateUtils.formatNumber(pt.value)}$deltaPart$notePart"
                        }
                        appendLine("  - 变化过程：$trail")
                    }
                }
            }

            if (preRangeOnlyMeasurements.isNotEmpty()) {
                wroteAny = true
                appendLine("- 区间内未复测（期前最近参考）：")
                preRangeOnlyMeasurements.forEach { m ->
                    val label = formatMetricLabel(m)
                    if (m.startDate == m.endDate) {
                        appendLine("  - $label：${DateUtils.formatNumber(m.endValue)}${m.unit}（期前 ${m.endDate}，本区间无新记录）")
                    } else {
                        appendLine(
                            "  - $label：${DateUtils.formatNumber(m.startValue)} → ${DateUtils.formatNumber(m.endValue)}${m.unit}" +
                                " (${formatSignedDelta(m.delta, m.unit)}，期前 ${m.startDate} ~ ${m.endDate}，本区间无新记录)"
                        )
                    }
                }
            }

            if (!wroteAny) {
                appendLine("- 该区间及之前暂无身体围度与睡眠记录。")
            }
        }

        private fun formatMetricLabel(m: AiMetricChange): String {
            val sideTag = if (m.side.isNotEmpty()) "(${m.side})" else ""
            val condTag = if (m.condition.isNotEmpty() && m.condition != "无" && m.condition != MetricCondition.NONE.label) {
                "[${m.condition}]"
            } else {
                ""
            }
            return "${m.metric}$sideTag$condTag"
        }

        private fun compactDate(isoDate: String, refYear: String): String =
            if (isoDate.length == 10 && refYear.length == 4 && isoDate.startsWith(refYear)) {
                isoDate.substring(5)
            } else {
                isoDate
            }

        private fun formatSignedDelta(delta: Double, unit: String = ""): String {
            val rounded = delta.round2Value()
            if (rounded == 0.0) return if (unit.isEmpty()) "持平" else "持平 0$unit"
            val sign = if (rounded > 0.0) "+" else ""
            return "$sign${DateUtils.formatNumber(rounded)}$unit"
        }

        private fun formatSignedSleepDelta(deltaHours: Double): String {
            val totalMinutes = (deltaHours * 60.0).roundToInt()
            if (totalMinutes == 0) return "持平"
            val sign = if (totalMinutes > 0) "+" else "-"
            val absMin = abs(totalMinutes)
            val h = absMin / 60
            val m = absMin % 60
            return when {
                h > 0 && m > 0 -> "$sign${h}h ${m}m"
                h > 0 -> "$sign${h}h"
                else -> "$sign${m}m"
            }
        }

        private fun Double.round2Value(): Double {
            val v = String.format(Locale.US, "%.2f", this).toDouble()
            return if (v == 0.0) 0.0 else v
        }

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

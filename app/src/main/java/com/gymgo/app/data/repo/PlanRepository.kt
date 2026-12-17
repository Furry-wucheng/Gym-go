package com.gymgo.app.data.repo

import androidx.room.withTransaction
import com.gymgo.app.data.db.GymGoDatabase
import com.gymgo.app.data.db.PlanCycleEntity
import com.gymgo.app.data.db.PlanCycleWithDays
import com.gymgo.app.data.db.PlanDao
import com.gymgo.app.data.db.PlanDayEntity
import com.gymgo.app.data.db.PlanExerciseEntity
import com.gymgo.app.data.model.AppJson
import com.gymgo.app.data.model.ExerciseType
import com.gymgo.app.data.model.PlanCycleJson
import com.gymgo.app.data.model.PlanDayJson
import com.gymgo.app.data.model.PlanExerciseJson
import com.gymgo.app.data.model.decodeAlternatives
import com.gymgo.app.data.model.decodeCardioPreset
import com.gymgo.app.data.model.decodeSetRestSeconds
import com.gymgo.app.data.model.encodeAlternatives
import com.gymgo.app.data.model.encodeCardioPreset
import com.gymgo.app.data.model.encodeSetRestSeconds
import com.gymgo.app.domain.DateUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class PlanRepository(
    private val dbProvider: () -> GymGoDatabase
) {
    private val db: GymGoDatabase get() = dbProvider()
    private val planDao: PlanDao get() = db.planDao()

    fun observeAllCycles(): Flow<List<PlanCycleEntity>> = planDao.observeAllCycles()

    fun observeAllCyclesWithDays(): Flow<List<PlanCycleWithDays>> = planDao.observeAllCyclesWithDays()

    fun observeActiveCycleForDate(isoDate: String): Flow<PlanCycleWithDays?> =
        planDao.observeActiveCycleForDate(isoDate)

    suspend fun getAllCycles(): List<PlanCycleEntity> = planDao.getAllCycles()

    suspend fun getCycleWithDays(cycleId: Long): PlanCycleWithDays? = planDao.getCycleWithDays(cycleId)

    suspend fun getActiveCycleForDate(isoDate: String): PlanCycleWithDays? =
        planDao.getActiveCycleForDate(isoDate)

    suspend fun findOverlappingCycles(
        startDate: String,
        endDate: String,
        excludeCycleId: Long? = null
    ): List<PlanCycleEntity> {
        return planDao.getAllCycles().filter { existing ->
            existing.id != excludeCycleId &&
                DateUtils.datesOverlap(startDate, endDate, existing.startDate, existing.endDate)
        }
    }

    suspend fun importPlanFromJson(rawJson: String): Result<Long> = runCatching {
        val dto = parseFlexiblePlanJson(rawJson.trim())
        validatePlanDto(dto)
        savePlanDto(dto, existingCycleId = null)
    }

    /**
     * Supports both GymGo's flat [PlanCycleJson] format and AI-generated nested format
     * (`strength: { ... }`, `cardio: { durationMinutes, ... }`, `alternatives: ["..."]`).
     */
    private fun parseFlexiblePlanJson(raw: String): PlanCycleJson {
        val root = AppJson.parseToJsonElement(raw).jsonObject
        val daysElem = root["days"] as? JsonArray ?: JsonArray(emptyList())
        val parsedDays = daysElem.map { dayEl ->
            val dObj = dayEl.jsonObject
            val exList = (dObj["exercises"] as? JsonArray ?: JsonArray(emptyList())).map { exEl ->
                val eObj = exEl.jsonObject
                val strengthObj = eObj["strength"] as? JsonObject
                val cardioObj = (eObj["cardioPreset"] as? JsonObject) ?: (eObj["cardio"] as? JsonObject)
                val typeStr = eObj["type"]?.jsonPrimitive?.contentOrNull ?: ExerciseType.STRENGTH.name

                val cardioPreset = if (typeStr.equals(ExerciseType.CARDIO.name, ignoreCase = true) && cardioObj != null) {
                    val durSec = cardioObj["durationSec"]?.jsonPrimitive?.intOrNull
                        ?: cardioObj["durationMinutes"]?.jsonPrimitive?.intOrNull?.times(60)
                        ?: 1800
                    val hrHint = cardioObj["targetHrHint"]?.jsonPrimitive?.contentOrNull
                        ?: cardioObj["targetHrRange"]?.jsonPrimitive?.contentOrNull?.let { "心率 $it bpm" }
                        ?: ""
                    com.gymgo.app.data.model.CardioPreset(
                        durationSec = durSec,
                        inclinePct = cardioObj["inclinePct"]?.jsonPrimitive?.doubleOrNull,
                        speedKmh = cardioObj["speedKmh"]?.jsonPrimitive?.doubleOrNull,
                        targetHrHint = hrHint
                    )
                } else null

                val alts = (eObj["alternatives"] as? JsonArray)?.mapNotNull { altEl ->
                    when (altEl) {
                        is JsonPrimitive -> altEl.contentOrNull?.takeIf { it.isNotBlank() }?.let {
                            com.gymgo.app.data.model.AlternativeExercise(name = it)
                        }
                        is JsonObject -> runCatching {
                            AppJson.decodeFromString<com.gymgo.app.data.model.AlternativeExercise>(altEl.toString())
                        }.getOrNull()
                        else -> null
                    }
                } ?: emptyList()

                val setRests = ((eObj["setRestSeconds"] ?: strengthObj?.get("setRestSeconds")) as? JsonArray)
                    ?.mapNotNull { it.jsonPrimitive.intOrNull }
                    ?.takeIf { it.isNotEmpty() }

                val weightBasis = strengthObj?.get("weightBasis")?.jsonPrimitive?.contentOrNull
                val rawCue = eObj["cue"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val cueWithBasis = when (weightBasis?.uppercase()) {
                    "PER_SIDE" -> if (rawCue.contains("单边")) rawCue else "[单边重量] $rawCue".trim()
                    "STACK" -> if (rawCue.contains("插片") || rawCue.contains("本机")) rawCue else "[插片] $rawCue".trim()
                    else -> rawCue
                }

                PlanExerciseJson(
                    name = eObj["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    type = typeStr,
                    targetMuscle = eObj["targetMuscle"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    targetSets = (eObj["targetSets"] ?: strengthObj?.get("targetSets"))?.jsonPrimitive?.intOrNull ?: 3,
                    repRange = (eObj["repRange"] ?: strengthObj?.get("repRange"))?.jsonPrimitive?.contentOrNull ?: "8-12",
                    targetRir = (eObj["targetRir"] ?: strengthObj?.get("targetRir"))?.jsonPrimitive?.contentOrNull ?: "2",
                    defaultWeightKg = (eObj["defaultWeightKg"] ?: strengthObj?.get("defaultWeightKg"))?.jsonPrimitive?.doubleOrNull,
                    restSeconds = (eObj["restSeconds"] ?: strengthObj?.get("restSeconds"))?.jsonPrimitive?.intOrNull,
                    setRestSeconds = setRests,
                    cardioPreset = cardioPreset,
                    cue = cueWithBasis,
                    alternatives = alts
                )
            }
            PlanDayJson(
                dayOfWeek = dObj["dayOfWeek"]?.jsonPrimitive?.intOrNull ?: 1,
                title = dObj["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                summary = dObj["summary"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                isRestDay = dObj["isRestDay"]?.jsonPrimitive?.booleanOrNull ?: false,
                exercises = exList
            )
        }
        return PlanCycleJson(
            title = root["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            desc = root["desc"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            startDate = root["startDate"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            endDate = root["endDate"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            days = parsedDays
        )
    }

    suspend fun savePlanDto(dto: PlanCycleJson, existingCycleId: Long? = null): Long {
        validatePlanDto(dto)
        return db.withTransaction {
            val cycleId = if (existingCycleId != null && existingCycleId > 0L) {
                val existing = planDao.getCycleWithDays(existingCycleId)?.cycle
                planDao.updateCycle(
                    PlanCycleEntity(
                        id = existingCycleId,
                        title = dto.title.trim(),
                        desc = dto.desc.trim(),
                        startDate = dto.startDate.trim(),
                        endDate = dto.endDate.trim(),
                        createdAt = existing?.createdAt ?: System.currentTimeMillis()
                    )
                )
                planDao.deleteDaysForCycle(existingCycleId)
                existingCycleId
            } else {
                planDao.insertCycle(
                    PlanCycleEntity(
                        title = dto.title.trim(),
                        desc = dto.desc.trim(),
                        startDate = dto.startDate.trim(),
                        endDate = dto.endDate.trim()
                    )
                )
            }

            val dayMap = dto.days.associateBy { it.dayOfWeek }
            for (dow in 1..7) {
                val dayDto = dayMap[dow] ?: PlanDayJson(
                    dayOfWeek = dow,
                    title = "休息日",
                    summary = "",
                    isRestDay = true
                )
                val dayId = planDao.insertDay(
                    PlanDayEntity(
                        cycleId = cycleId,
                        dayOfWeek = dow,
                        title = dayDto.title.trim().ifEmpty { if (dayDto.isRestDay) "休息日" else "${DateUtils.dayOfWeekLabel(dow)}训练" },
                        summary = dayDto.summary.trim(),
                        isRestDay = dayDto.isRestDay
                    )
                )
                // Preserve exercises even on rest/recovery days (e.g., optional light treadmill walk)
                if (dayDto.exercises.isNotEmpty()) {
                    val exercises = dayDto.exercises.mapIndexed { index, ex ->
                        val type = if (ex.type.equals(ExerciseType.CARDIO.name, ignoreCase = true)) {
                            ExerciseType.CARDIO.name
                        } else {
                            ExerciseType.STRENGTH.name
                        }
                        PlanExerciseEntity(
                            planDayId = dayId,
                            orderIndex = index,
                            name = ex.name.trim(),
                            type = type,
                            targetMuscle = ex.targetMuscle.trim(),
                            targetSets = if (type == ExerciseType.CARDIO.name) 1 else ex.targetSets.coerceAtLeast(1),
                            repRange = ex.repRange.trim(),
                            targetRir = ex.targetRir.trim(),
                            defaultWeightKg = ex.defaultWeightKg,
                            restSeconds = ex.restSeconds?.takeIf { it > 0 }?.coerceIn(15, 600) ?: 0,
                            setRestSecondsJson = encodeSetRestSeconds(ex.setRestSeconds),
                            cardioPresetJson = encodeCardioPreset(ex.cardioPreset),
                            cue = ex.cue.trim(),
                            alternativesJson = encodeAlternatives(ex.alternatives)
                        )
                    }
                    planDao.insertExercises(exercises)
                }
            }
            cycleId
        }
    }

    suspend fun exportPlanToJson(cycleId: Long): String? {
        val full = planDao.getCycleWithDays(cycleId) ?: return null
        return AppJson.encodeToString(full.toJsonDto())
    }

    suspend fun createShiftedCopyDraft(cycleId: Long): PlanCycleJson? {
        val full = planDao.getCycleWithDays(cycleId) ?: return null
        val dto = full.toJsonDto()
        val (newStart, newEnd) = DateUtils.shiftCycleForward(dto.startDate, dto.endDate)
        return dto.copy(
            title = "${dto.title}（续）",
            startDate = newStart,
            endDate = newEnd
        )
    }

    suspend fun deleteCycle(cycleId: Long) {
        planDao.deleteCycleById(cycleId)
    }

    private fun validatePlanDto(dto: PlanCycleJson) {
        require(dto.title.isNotBlank()) { "计划名称不能为空" }
        val start = DateUtils.parseIso(dto.startDate) ?: error("开始日期格式错误，需为 yyyy-MM-dd")
        val end = DateUtils.parseIso(dto.endDate) ?: error("结束日期格式错误，需为 yyyy-MM-dd")
        require(!end.isBefore(start)) { "结束日期不能早于开始日期" }
    }
}

fun PlanCycleWithDays.toJsonDto(): PlanCycleJson {
    val byDow = sortedDays.associateBy { it.day.dayOfWeek }
    val normalizedDays = (1..7).map { dow ->
        val dayWithEx = byDow[dow]
        if (dayWithEx == null) {
            PlanDayJson(dayOfWeek = dow, title = "休息日", isRestDay = true)
        } else {
            PlanDayJson(
                dayOfWeek = dow,
                title = dayWithEx.day.title,
                summary = dayWithEx.day.summary,
                isRestDay = dayWithEx.day.isRestDay,
                exercises = dayWithEx.sortedExercises.map { ex ->
                    PlanExerciseJson(
                        name = ex.name,
                        type = ex.type,
                        targetMuscle = ex.targetMuscle,
                        targetSets = ex.targetSets,
                        repRange = ex.repRange,
                        targetRir = ex.targetRir,
                        defaultWeightKg = ex.defaultWeightKg,
                        restSeconds = ex.restSeconds.takeIf { it > 0 },
                        setRestSeconds = decodeSetRestSeconds(ex.setRestSecondsJson),
                        cardioPreset = decodeCardioPreset(ex.cardioPresetJson),
                        cue = ex.cue,
                        alternatives = decodeAlternatives(ex.alternativesJson)
                    )
                }
            )
        }
    }
    return PlanCycleJson(
        title = cycle.title,
        desc = cycle.desc,
        startDate = cycle.startDate,
        endDate = cycle.endDate,
        days = normalizedDays
    )
}

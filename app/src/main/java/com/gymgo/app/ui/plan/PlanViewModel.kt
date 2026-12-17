package com.gymgo.app.ui.plan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.gymgo.app.data.db.PlanCycleEntity
import com.gymgo.app.data.db.PlanCycleWithDays
import com.gymgo.app.data.model.PlanCycleJson
import com.gymgo.app.data.repo.PlanRepository
import com.gymgo.app.data.repo.toJsonDto
import com.gymgo.app.domain.DateUtils
import com.gymgo.app.domain.SamplePlanProvider
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PlanViewModel(
    private val planRepository: PlanRepository
) : ViewModel() {

    val cycles: StateFlow<List<PlanCycleWithDays>> =
        planRepository.observeAllCyclesWithDays()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun importJson(raw: String, onResult: (Result<Long>) -> Unit) {
        viewModelScope.launch {
            val result = planRepository.importPlanFromJson(raw)
            onResult(result)
        }
    }

    fun importStarterPlan(onResult: (Result<Long>) -> Unit) {
        viewModelScope.launch {
            val result = runCatching {
                planRepository.savePlanDto(SamplePlanProvider.createStarterPlan(), existingCycleId = null)
            }
            onResult(result)
        }
    }

    fun exportJson(cycleId: Long, onResult: (String?) -> Unit) {
        viewModelScope.launch {
            val json = planRepository.exportPlanToJson(cycleId)
            onResult(json)
        }
    }

    fun prepareEditDraft(cycleId: Long, onReady: (PlanCycleJson) -> Unit) {
        viewModelScope.launch {
            val full = planRepository.getCycleWithDays(cycleId) ?: return@launch
            onReady(full.toJsonDto())
        }
    }

    fun prepareCopyDraft(cycleId: Long, onReady: (PlanCycleJson) -> Unit) {
        viewModelScope.launch {
            val draft = planRepository.createShiftedCopyDraft(cycleId) ?: return@launch
            onReady(draft)
        }
    }

    fun checkOverlapAndSave(
        draft: PlanCycleJson,
        existingCycleId: Long?,
        forceOverlap: Boolean,
        onOverlap: (List<PlanCycleEntity>) -> Unit,
        onSaved: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                if (draft.title.isBlank()) {
                    onError("计划名称不能为空")
                    return@launch
                }
                val start = DateUtils.parseIso(draft.startDate)
                if (start == null) {
                    onError("开始日期格式错误，需为 yyyy-MM-dd")
                    return@launch
                }
                val end = DateUtils.parseIso(draft.endDate)
                if (end == null) {
                    onError("结束日期格式错误，需为 yyyy-MM-dd")
                    return@launch
                }
                if (end.isBefore(start)) {
                    onError("结束日期不能早于开始日期")
                    return@launch
                }

                if (!forceOverlap) {
                    val overlaps = planRepository.findOverlappingCycles(
                        startDate = draft.startDate.trim(),
                        endDate = draft.endDate.trim(),
                        excludeCycleId = existingCycleId
                    )
                    if (overlaps.isNotEmpty()) {
                        onOverlap(overlaps)
                        return@launch
                    }
                }

                planRepository.savePlanDto(draft, existingCycleId = existingCycleId)
                onSaved()
            } catch (e: Exception) {
                onError(e.message ?: "保存计划失败")
            }
        }
    }

    fun deleteCycle(cycleId: Long) {
        viewModelScope.launch {
            planRepository.deleteCycle(cycleId)
        }
    }

    companion object {
        fun factory(planRepository: PlanRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return PlanViewModel(planRepository) as T
                }
            }
    }
}

package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.GroupPreferences
import com.example.data.RoutineRepository
import com.example.domain.RoutineCalculator
import com.example.model.RoutineConfig
import com.example.model.RoutineSlot
import com.example.model.RoutineSnapshot
import com.example.model.StudentGroup
import com.example.widget.WidgetUpdateScheduler
import com.example.widget.pushWidgetStateAndRefresh
import java.time.DayOfWeek
import java.time.ZonedDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RoutineUiState(
    val snapshot: RoutineSnapshot,
    val config: RoutineConfig,
    val selectedDay: DayOfWeek,
    val selectedDayClasses: List<RoutineSlot>,
    val hasCustomEdits: Boolean,
)

class RoutineViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val selectedDayFlow = MutableStateFlow(defaultWeekday())

    private val tickerFlow = flow {
        while (true) {
            emit(ZonedDateTime.now(RoutineCalculator.KATHMANDU_ZONE))
            delay(15_000L)
        }
    }

    val uiState: StateFlow<RoutineUiState> = combine(
        tickerFlow,
        GroupPreferences.observeGroup(appContext),
        RoutineRepository.observeRoutine(appContext),
        selectedDayFlow,
    ) { now, group, routineConfig, selectedDay ->
        val snapshot = RoutineCalculator.getCurrentAndNext(now, group, routineConfig)
        val dayClasses = RoutineCalculator.classesForDay(selectedDay, group, routineConfig)
        RoutineUiState(
            snapshot = snapshot,
            config = routineConfig,
            selectedDay = selectedDay,
            selectedDayClasses = dayClasses,
            hasCustomEdits = RoutineRepository.hasCustomRoutine(appContext),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = buildInitialState(),
    )

    init {
        viewModelScope.launch {
            WidgetUpdateScheduler.ensurePeriodicSafetyNet(appContext)
            WidgetUpdateScheduler.scheduleNextBoundary(appContext)
            pushWidgetStateAndRefresh(appContext)
        }
    }

    fun selectGroup(group: StudentGroup) {
        viewModelScope.launch {
            GroupPreferences.setGroup(appContext, group)
            pushWidgetStateAndRefresh(appContext)
            WidgetUpdateScheduler.scheduleNextBoundary(appContext)
        }
    }

    fun selectDay(dayOfWeek: DayOfWeek) {
        selectedDayFlow.value = dayOfWeek
    }

    fun updateMetadata(
        college: String,
        semester: String,
        room: String,
        effectiveFrom: String,
    ) {
        viewModelScope.launch {
            val current = RoutineRepository.getRoutine(appContext)
            val updated = current.copy(
                college = college.trim().ifEmpty { current.college },
                semester = semester.trim().ifEmpty { current.semester },
                room = room.trim().ifEmpty { current.room },
                effectiveFrom = effectiveFrom.trim().ifEmpty { current.effectiveFrom },
            )
            saveAndSyncWidget(updated)
        }
    }

    fun upsertSlot(
        dayOfWeek: DayOfWeek,
        originalSlot: RoutineSlot?,
        updatedSlot: RoutineSlot,
    ) {
        viewModelScope.launch {
            val current = RoutineRepository.getRoutine(appContext)
            val existingDaySlots = current.days[dayOfWeek].orEmpty().toMutableList()
            if (originalSlot != null) {
                val idx = existingDaySlots.indexOfFirst { it == originalSlot }
                if (idx >= 0) {
                    existingDaySlots[idx] = updatedSlot
                } else {
                    existingDaySlots.add(updatedSlot)
                }
            } else {
                existingDaySlots.add(updatedSlot)
            }

            val updatedSubjects = current.subjects.toMutableMap().apply {
                put(updatedSlot.subjectCode, updatedSlot.subjectName)
            }
            val updatedDays = current.days.toMutableMap().apply {
                put(dayOfWeek, existingDaySlots.sortedBy { it.startTime })
            }
            saveAndSyncWidget(
                current.copy(
                    subjects = updatedSubjects,
                    days = updatedDays,
                ),
            )
        }
    }

    fun deleteSlot(dayOfWeek: DayOfWeek, slot: RoutineSlot) {
        viewModelScope.launch {
            val current = RoutineRepository.getRoutine(appContext)
            val updatedDaySlots = current.days[dayOfWeek].orEmpty().filterNot { it == slot }
            val updatedDays = current.days.toMutableMap().apply {
                put(dayOfWeek, updatedDaySlots)
            }
            saveAndSyncWidget(current.copy(days = updatedDays))
        }
    }

    fun upsertSubject(originalCode: String?, newCode: String, fullName: String) {
        val cleanCode = newCode.trim()
        if (cleanCode.isEmpty()) return
        val cleanName = fullName.trim().ifEmpty { cleanCode }

        viewModelScope.launch {
            val current = RoutineRepository.getRoutine(appContext)
            val updatedSubjects = current.subjects.toMutableMap()
            if (originalCode != null && originalCode != cleanCode) {
                updatedSubjects.remove(originalCode)
            }
            updatedSubjects[cleanCode] = cleanName

            val updatedDays = current.days.mapValues { (_, slots) ->
                slots.map { slot ->
                    if (originalCode != null && slot.subjectCode == originalCode) {
                        slot.copy(subjectCode = cleanCode, subjectName = cleanName)
                    } else if (slot.subjectCode == cleanCode) {
                        slot.copy(subjectName = cleanName)
                    } else {
                        slot
                    }
                }
            }

            saveAndSyncWidget(
                current.copy(
                    subjects = updatedSubjects,
                    days = updatedDays,
                ),
            )
        }
    }

    fun deleteSubject(code: String) {
        viewModelScope.launch {
            val current = RoutineRepository.getRoutine(appContext)
            val updatedSubjects = current.subjects.toMutableMap().apply { remove(code) }
            saveAndSyncWidget(current.copy(subjects = updatedSubjects))
        }
    }

    fun resetRoutineToDefault() {
        viewModelScope.launch {
            RoutineRepository.resetToDefault(appContext)
            pushWidgetStateAndRefresh(appContext)
            WidgetUpdateScheduler.scheduleNextBoundary(appContext)
        }
    }

    private suspend fun saveAndSyncWidget(updated: RoutineConfig) {
        RoutineRepository.saveRoutine(appContext, updated)
        pushWidgetStateAndRefresh(appContext)
        WidgetUpdateScheduler.scheduleNextBoundary(appContext)
    }

    private fun buildInitialState(): RoutineUiState {
        val routineConfig = RoutineRepository.getRoutine(appContext)
        val now = ZonedDateTime.now(RoutineCalculator.KATHMANDU_ZONE)
        val initialGroup = StudentGroup.A
        val initialDay = defaultWeekday()
        return RoutineUiState(
            snapshot = RoutineCalculator.getCurrentAndNext(now, initialGroup, routineConfig),
            config = routineConfig,
            selectedDay = initialDay,
            selectedDayClasses = RoutineCalculator.classesForDay(initialDay, initialGroup, routineConfig),
            hasCustomEdits = RoutineRepository.hasCustomRoutine(appContext),
        )
    }

    private fun defaultWeekday(): DayOfWeek {
        val today = ZonedDateTime.now(RoutineCalculator.KATHMANDU_ZONE).dayOfWeek
        return if (today == DayOfWeek.SATURDAY || today == DayOfWeek.SUNDAY) {
            DayOfWeek.MONDAY
        } else {
            today
        }
    }
}

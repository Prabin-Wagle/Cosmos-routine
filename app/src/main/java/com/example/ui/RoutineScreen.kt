package com.example.ui

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Weekend
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.RoutineCalculator
import com.example.model.ClassType
import com.example.model.RoutineSlot
import com.example.model.RoutineSnapshot
import com.example.model.SlotGroup
import com.example.model.SlotStatus
import com.example.model.StudentGroup
import com.example.widget.RoutineWidgetReceiver
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

private val WEEKDAYS = listOf(
    DayOfWeek.MONDAY,
    DayOfWeek.TUESDAY,
    DayOfWeek.WEDNESDAY,
    DayOfWeek.THURSDAY,
    DayOfWeek.FRIDAY,
)

private val CLOCK_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("hh:mm a", Locale.US)

@Composable
fun RoutineScreen(
    viewModel: RoutineViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var showHiddenEditor by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .detectTwoFingerPinch {
                if (!showHiddenEditor) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    showHiddenEditor = true
                }
            },
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item {
                    HeaderHeroCard(
                        snapshot = uiState.snapshot,
                        onSelectGroup = viewModel::selectGroup,
                    )
                }

                item {
                    LiveStatusCards(snapshot = uiState.snapshot)
                }

                item {
                    DaySelectorSection(
                        selectedDay = uiState.selectedDay,
                        todayDayOfWeek = uiState.snapshot.now.dayOfWeek,
                        onSelectDay = viewModel::selectDay,
                    )
                }

                item {
                    ScheduleTimelineCard(
                        selectedDay = uiState.selectedDay,
                        snapshot = uiState.snapshot,
                        slots = uiState.selectedDayClasses,
                    )
                }

                item {
                    WidgetPinCard(
                        onPinWidget = {
                            val resultMessage = requestPinRoutineWidget(context)
                            scope.launch {
                                snackbarHostState.showSnackbar(resultMessage)
                            }
                        },
                    )
                }

                item {
                    SubjectLegendCard(subjects = uiState.config.subjects)
                }

                item {
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }

    if (showHiddenEditor) {
        RoutineEditorSheet(
            config = uiState.config,
            initialDay = uiState.selectedDay,
            hasCustomEdits = uiState.hasCustomEdits,
            onDismiss = { showHiddenEditor = false },
            onUpsertSlot = viewModel::upsertSlot,
            onDeleteSlot = viewModel::deleteSlot,
            onUpsertSubject = viewModel::upsertSubject,
            onDeleteSubject = viewModel::deleteSubject,
            onUpdateMetadata = viewModel::updateMetadata,
            onResetToDefault = viewModel::resetRoutineToDefault,
        )
    }
}

private fun Modifier.detectTwoFingerPinch(
    onPinchTriggered: () -> Unit,
): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        var initialSpan: Float? = null
        var triggered = false
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val pressed = event.changes.filter { it.pressed }
            if (pressed.isEmpty()) break

            if (pressed.size >= 2 && !triggered) {
                val span = (pressed[0].position - pressed[1].position).getDistance()
                val startSpan = initialSpan
                if (startSpan == null) {
                    if (span > 40f) {
                        initialSpan = span
                    }
                } else if (span < startSpan * 0.74f && (startSpan - span) > 48f) {
                    triggered = true
                    pressed.forEach { it.consume() }
                    onPinchTriggered()
                }
            } else if (pressed.size < 2) {
                initialSpan = null
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HeaderHeroCard(
    snapshot: RoutineSnapshot,
    onSelectGroup: (StudentGroup) -> Unit,
) {
    val headerBrush = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.88f),
        ),
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(headerBrush)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.School,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "${snapshot.college} • ${snapshot.semester}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
                    )
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
                ) {
                    Text(
                        text = snapshot.now.format(CLOCK_FORMATTER),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = RoutineCalculator.formatHeaderDate(snapshot.now),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = "Room: ${snapshot.room}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
                        )
                    }
                    Text(
                        text = "• Eff. ${snapshot.effectiveFrom}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f),
                    )
                }
            }

            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth(),
            ) {
                StudentGroup.entries.forEachIndexed { index, group ->
                    val selected = snapshot.group == group
                    SegmentedButton(
                        selected = selected,
                        onClick = { onSelectGroup(group) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = StudentGroup.entries.size,
                        ),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = MaterialTheme.colorScheme.surface,
                            activeContentColor = MaterialTheme.colorScheme.primary,
                            inactiveContainerColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.12f),
                            inactiveContentColor = MaterialTheme.colorScheme.onPrimary,
                            activeBorderColor = MaterialTheme.colorScheme.surface,
                            inactiveBorderColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.28f),
                        ),
                        modifier = Modifier.testTag(
                            if (group == StudentGroup.A) "group_a_button" else "group_b_button",
                        ),
                    ) {
                        Text(
                            text = "${group.label} Practicals",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveStatusCards(snapshot: RoutineSnapshot) {
    if (snapshot.isHoliday) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("now_card"),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.size(46.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Weekend,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "HOLIDAY",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                        Text(
                            text = "Weekend Off",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "No scheduled classes on Saturday & Sunday",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            NextHighlightCard(snapshot = snapshot)
        }
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        NowDetailCard(snapshot = snapshot)
        NextHighlightCard(snapshot = snapshot)
    }
}

@Composable
private fun NowDetailCard(snapshot: RoutineSnapshot) {
    val current = snapshot.current
    val containerColor = if (current != null) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val contentColor = if (current != null) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("now_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = if (current == null) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        } else {
            null
        },
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(
                                if (current != null) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outline
                                },
                            ),
                    )
                    Text(
                        text = if (current != null) "NOW IN SESSION" else "CURRENT STATUS",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (current != null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }

                if (current != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primary,
                    ) {
                        Text(
                            text = current.slot.type.displayLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            when {
                current != null -> {
                    Text(
                        text = "${current.slot.subjectCode} — ${current.slot.subjectName}",
                        style = MaterialTheme.typography.titleLarge,
                        color = contentColor,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (current.slot.teacher.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Person,
                                        contentDescription = null,
                                        tint = contentColor.copy(alpha = 0.8f),
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = current.slot.teacher,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = contentColor.copy(alpha = 0.9f),
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AccessTime,
                                    contentDescription = null,
                                    tint = contentColor.copy(alpha = 0.8f),
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "${RoutineCalculator.formatTime(current.slot.startTime)}–${RoutineCalculator.formatTime(current.slot.endTime)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = contentColor.copy(alpha = 0.9f),
                                )
                            }
                        }

                        Text(
                            text = RoutineCalculator.formatDurationMinutesLeft(current.timeLeft),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    LinearProgressIndicator(
                        progress = { current.progressFraction.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.14f),
                    )
                }

                snapshot.isDuringBreak && snapshot.breakUntil != null -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Coffee,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                        )
                        Column {
                            Text(
                                text = "Break Time",
                                style = MaterialTheme.typography.titleMedium,
                                color = contentColor,
                            )
                            Text(
                                text = "Break until ${RoutineCalculator.formatTime(snapshot.breakUntil)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                snapshot.todayClasses.isNotEmpty() && snapshot.todayClasses.all { it.status == SlotStatus.FINISHED } -> {
                    Text(
                        text = "Classes Finished for Today",
                        style = MaterialTheme.typography.titleMedium,
                        color = contentColor,
                    )
                    Text(
                        text = "All ${snapshot.todayClasses.size} sessions completed",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                else -> {
                    Text(
                        text = "No Class Right Now",
                        style = MaterialTheme.typography.titleMedium,
                        color = contentColor,
                    )
                    Text(
                        text = "Morning classes start at 07:00",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun NextHighlightCard(snapshot: RoutineSnapshot) {
    val next = snapshot.next ?: return
    val headerLabel = if (next.isNextDayOrLater) {
        "UP NEXT • ${next.dayOfWeek.name.lowercase(Locale.US).replaceFirstChar { it.uppercase() }}"
    } else {
        "UP NEXT"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("next_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = headerLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.tertiary,
                ) {
                    Text(
                        text = "${RoutineCalculator.formatTime(next.slot.startTime)} • ${RoutineCalculator.formatStartsIn(next.startsIn)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            Text(
                text = "${next.slot.subjectCode} — ${next.slot.subjectName}",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val teacherAndType = buildString {
                    if (next.slot.teacher.isNotBlank()) {
                        append(next.slot.teacher)
                        append(" • ")
                    }
                    append(next.slot.type.displayLabel)
                    if (next.slot.group != SlotGroup.ALL) {
                        append(" (Group ${next.slot.group.name})")
                    }
                }
                Text(
                    text = teacherAndType,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.9f),
                )

                if (next.breakUntilTime != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                    ) {
                        Text(
                            text = "Break until ${RoutineCalculator.formatTime(next.breakUntilTime)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DaySelectorSection(
    selectedDay: DayOfWeek,
    todayDayOfWeek: DayOfWeek,
    onSelectDay: (DayOfWeek) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.CalendarToday,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "WEEKLY TIMETABLE",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            WEEKDAYS.forEachIndexed { index, day ->
                val isSelected = selectedDay == day
                val isToday = todayDayOfWeek == day
                SegmentedButton(
                    selected = isSelected,
                    onClick = { onSelectDay(day) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = WEEKDAYS.size),
                    modifier = Modifier.testTag("day_tab_${day.name.lowercase(Locale.US)}"),
                ) {
                    val label = RoutineCalculator.dayShortName(day)
                    Text(
                        text = if (isToday) "$label•" else label,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun ScheduleTimelineCard(
    selectedDay: DayOfWeek,
    snapshot: RoutineSnapshot,
    slots: List<RoutineSlot>,
) {
    val isViewingToday = selectedDay == snapshot.now.dayOfWeek && !snapshot.isHoliday
    val statusBySlot = if (isViewingToday) {
        snapshot.todayClasses.associate { it.slot to it.status }
    } else {
        emptyMap()
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${selectedDay.name.lowercase(Locale.US).replaceFirstChar { it.uppercase() }} Schedule",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "${slots.size} blocks • ${snapshot.group.label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            slots.forEachIndexed { index, slot ->
                if (index > 0) {
                    val prevEnd = slots[index - 1].endTime
                    if (slot.startTime.isAfter(prevEnd)) {
                        BreakDividerRow(start = prevEnd, end = slot.startTime)
                    } else {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 6.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                    }
                }
                val status = statusBySlot[slot] ?: SlotStatus.UPCOMING
                TimelineSlotRow(
                    slot = slot,
                    status = status,
                    showStatusState = isViewingToday,
                )
            }
        }
    }
}

@Composable
private fun BreakDividerRow(start: LocalTime, end: LocalTime) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.Coffee,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = "Break • ${RoutineCalculator.formatTime(start)}–${RoutineCalculator.formatTime(end)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TimelineSlotRow(
    slot: RoutineSlot,
    status: SlotStatus,
    showStatusState: Boolean,
) {
    val isCurrent = showStatusState && status == SlotStatus.CURRENT
    val isFinished = showStatusState && status == SlotStatus.FINISHED

    val rowModifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .background(
            if (isCurrent) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
            } else {
                MaterialTheme.colorScheme.surface
            },
        )
        .alpha(if (isFinished) 0.48f else 1f)
        .padding(horizontal = 10.dp, vertical = 10.dp)

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.width(64.dp)) {
            Text(
                text = RoutineCalculator.formatTime(slot.startTime),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = RoutineCalculator.formatTime(slot.endTime),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = slot.subjectCode,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (slot.subjectName != slot.subjectCode) {
                    Text(
                        text = slot.subjectName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            val subText = buildString {
                if (slot.teacher.isNotBlank()) {
                    append(slot.teacher)
                    append(" • ")
                }
                append(slot.type.displayLabel)
                if (slot.group != SlotGroup.ALL) {
                    append(" • Group ${slot.group.name}")
                }
            }
            Text(
                text = subText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        when {
            isCurrent -> {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primary,
                ) {
                    Text(
                        text = "NOW",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            isFinished -> {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = "Finished",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            else -> {
                val badgeBg = when (slot.type) {
                    ClassType.LECTURE -> MaterialTheme.colorScheme.secondaryContainer
                    ClassType.PRACTICAL -> MaterialTheme.colorScheme.tertiaryContainer
                    ClassType.ACTIVITY -> MaterialTheme.colorScheme.primaryContainer
                }
                val badgeFg = when (slot.type) {
                    ClassType.LECTURE -> MaterialTheme.colorScheme.onSecondaryContainer
                    ClassType.PRACTICAL -> MaterialTheme.colorScheme.onTertiaryContainer
                    ClassType.ACTIVITY -> MaterialTheme.colorScheme.onPrimaryContainer
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = badgeBg,
                ) {
                    Text(
                        text = slot.type.shortBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun WidgetPinCard(onPinWidget: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.AddToHomeScreen,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Home Screen Widget",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Supports 2×1 compact & 4×2+ full schedule with live NOW/NEXT updates.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(
                onClick = onPinWidget,
                modifier = Modifier.testTag("pin_widget_button"),
            ) {
                Text(text = "Add")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubjectLegendCard(subjects: Map<String, String>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Subject Key",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                subjects.forEach { (code, name) ->
                    AssistChip(
                        onClick = {},
                        label = {
                            Text(
                                text = if (code == name) code else "$code = $name",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        },
                    )
                }
            }
        }
    }
}

private fun requestPinRoutineWidget(context: Context): String {
    val appWidgetManager = AppWidgetManager.getInstance(context)
    val provider = ComponentName(context, RoutineWidgetReceiver::class.java)
    if (!appWidgetManager.isRequestPinAppWidgetSupported) {
        return "Long-press your home screen and select Widgets > Cosmos Routine."
    }
    val callbackIntent = Intent(context, RoutineWidgetReceiver::class.java)
    val successCallback = PendingIntent.getBroadcast(
        context,
        0,
        callbackIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val requested = appWidgetManager.requestPinAppWidget(provider, null, successCallback)
    return if (requested) {
        "Confirm adding the Cosmos Routine widget on your home screen."
    } else {
        "Long-press your home screen and select Widgets > Cosmos Routine."
    }
}

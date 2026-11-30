package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.RoutineCalculator
import com.example.model.ClassType
import com.example.model.RoutineConfig
import com.example.model.RoutineSlot
import com.example.model.SlotGroup
import java.time.DayOfWeek
import java.time.LocalTime
import java.util.Locale

private val EDITOR_WEEKDAYS = listOf(
    DayOfWeek.MONDAY,
    DayOfWeek.TUESDAY,
    DayOfWeek.WEDNESDAY,
    DayOfWeek.THURSDAY,
    DayOfWeek.FRIDAY,
)

private enum class EditorTab(val label: String) {
    CLASSES("Classes"),
    SUBJECTS("Subjects"),
    INFO("Info"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutineEditorSheet(
    config: RoutineConfig,
    initialDay: DayOfWeek,
    hasCustomEdits: Boolean,
    onDismiss: () -> Unit,
    onUpsertSlot: (dayOfWeek: DayOfWeek, originalSlot: RoutineSlot?, updatedSlot: RoutineSlot) -> Unit,
    onDeleteSlot: (dayOfWeek: DayOfWeek, slot: RoutineSlot) -> Unit,
    onUpsertSubject: (originalCode: String?, newCode: String, fullName: String) -> Unit,
    onDeleteSubject: (code: String) -> Unit,
    onUpdateMetadata: (college: String, semester: String, room: String, effectiveFrom: String) -> Unit,
    onResetToDefault: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableIntStateOf(0) }
    var editorDay by remember(initialDay) {
        mutableStateOf(if (initialDay in EDITOR_WEEKDAYS) initialDay else DayOfWeek.MONDAY)
    }

    var editingSlotPair by remember { mutableStateOf<Pair<Boolean, RoutineSlot?>?>(null) }
    var editingSubjectPair by remember { mutableStateOf<Pair<Boolean, Pair<String, String>?>?>(null) }
    var showResetConfirm by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LockOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(8.dp).size(18.dp),
                        )
                    }
                    Column {
                        Text(
                            text = "Routine Editor",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = if (hasCustomEdits) "Custom schedule active" else "Default Cosmos College schedule",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (hasCustomEdits) {
                        IconButton(
                            onClick = { showResetConfirm = true },
                            modifier = Modifier.testTag("editor_reset_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Restore,
                                contentDescription = "Reset to default routine",
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("editor_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close editor",
                        )
                    }
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                EditorTab.entries.forEachIndexed { index, tab ->
                    SegmentedButton(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = EditorTab.entries.size,
                        ),
                        modifier = Modifier.testTag("editor_tab_${tab.name.lowercase(Locale.US)}"),
                    ) {
                        Text(text = tab.label, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            when (EditorTab.entries[selectedTab]) {
                EditorTab.CLASSES -> {
                    ClassesEditorSection(
                        config = config,
                        selectedDay = editorDay,
                        onSelectDay = { editorDay = it },
                        onAddClass = { editingSlotPair = true to null },
                        onEditClass = { slot -> editingSlotPair = true to slot },
                        onDeleteClass = { slot -> onDeleteSlot(editorDay, slot) },
                    )
                }

                EditorTab.SUBJECTS -> {
                    SubjectsEditorSection(
                        subjects = config.subjects,
                        onAddSubject = { editingSubjectPair = true to null },
                        onEditSubject = { code, name -> editingSubjectPair = true to (code to name) },
                        onDeleteSubject = onDeleteSubject,
                    )
                }

                EditorTab.INFO -> {
                    MetadataEditorSection(
                        config = config,
                        onSave = onUpdateMetadata,
                    )
                }
            }
        }
    }

    editingSlotPair?.let { (_, slotToEdit) ->
        EditClassDialog(
            existingSlot = slotToEdit,
            subjects = config.subjects,
            onDismiss = { editingSlotPair = null },
            onSave = { updated ->
                onUpsertSlot(editorDay, slotToEdit, updated)
                editingSlotPair = null
            },
        )
    }

    editingSubjectPair?.let { (_, subjectEntry) ->
        EditSubjectDialog(
            existingEntry = subjectEntry,
            onDismiss = { editingSubjectPair = null },
            onSave = { newCode, fullName ->
                onUpsertSubject(subjectEntry?.first, newCode, fullName)
                editingSubjectPair = null
            },
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset routine?") },
            text = { Text("This restores the original Cosmos College Computer AB Semester 3 timetable and clears custom edits.") },
            confirmButton = {
                Button(
                    onClick = {
                        onResetToDefault()
                        showResetConfirm = false
                    },
                ) {
                    Text("Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClassesEditorSection(
    config: RoutineConfig,
    selectedDay: DayOfWeek,
    onSelectDay: (DayOfWeek) -> Unit,
    onAddClass: () -> Unit,
    onEditClass: (RoutineSlot) -> Unit,
    onDeleteClass: (RoutineSlot) -> Unit,
) {
    val slots = config.days[selectedDay].orEmpty().sortedBy { it.startTime }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            EDITOR_WEEKDAYS.forEachIndexed { index, day ->
                SegmentedButton(
                    selected = selectedDay == day,
                    onClick = { onSelectDay(day) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = EDITOR_WEEKDAYS.size,
                    ),
                ) {
                    Text(text = RoutineCalculator.dayShortName(day))
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${selectedDay.name.lowercase(Locale.US).replaceFirstChar { it.uppercase() }} (${slots.size} blocks)",
                style = MaterialTheme.typography.titleSmall,
            )
            FilledTonalButton(
                onClick = onAddClass,
                modifier = Modifier.testTag("editor_add_class_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text("Add Class")
            }
        }

        if (slots.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Text(
                    text = "No classes scheduled for this day. Tap Add Class to create one.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
            ) {
                items(
                    items = slots,
                    key = { "${it.startTime}_${it.endTime}_${it.subjectCode}_${it.group}" },
                ) { slot ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "${RoutineCalculator.formatTime(slot.startTime)}–${RoutineCalculator.formatTime(slot.endTime)}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                    ) {
                                        Text(
                                            text = when (slot.group) {
                                                SlotGroup.ALL -> "All"
                                                SlotGroup.A -> "Grp A"
                                                SlotGroup.B -> "Grp B"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = if (slot.subjectName == slot.subjectCode) {
                                        slot.subjectCode
                                    } else {
                                        "${slot.subjectCode} — ${slot.subjectName}"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val meta = buildString {
                                    if (slot.teacher.isNotBlank()) {
                                        append(slot.teacher)
                                        append(" • ")
                                    }
                                    append(slot.type.displayLabel)
                                }
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            IconButton(onClick = { onEditClass(slot) }) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = "Edit class ${slot.subjectCode}",
                                )
                            }
                            IconButton(onClick = { onDeleteClass(slot) }) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Delete class ${slot.subjectCode}",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubjectsEditorSection(
    subjects: Map<String, String>,
    onAddSubject: () -> Unit,
    onEditSubject: (code: String, name: String) -> Unit,
    onDeleteSubject: (code: String) -> Unit,
) {
    val entries = subjects.entries.toList().sortedBy { it.key }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Subject Key (${entries.size})",
                style = MaterialTheme.typography.titleSmall,
            )
            FilledTonalButton(onClick = onAddSubject) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text("Add Subject")
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 380.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 8.dp),
        ) {
            items(entries, key = { it.key }) { (code, name) ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = code, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onEditSubject(code, name) }) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = "Edit subject $code",
                            )
                        }
                        IconButton(onClick = { onDeleteSubject(code) }) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete subject $code",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetadataEditorSection(
    config: RoutineConfig,
    onSave: (college: String, semester: String, room: String, effectiveFrom: String) -> Unit,
) {
    var college by remember(config.college) { mutableStateOf(config.college) }
    var semester by remember(config.semester) { mutableStateOf(config.semester) }
    var room by remember(config.room) { mutableStateOf(config.room) }
    var effectiveFrom by remember(config.effectiveFrom) { mutableStateOf(config.effectiveFrom) }
    var savedBanner by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedTextField(
            value = college,
            onValueChange = {
                college = it
                savedBanner = false
            },
            label = { Text("College") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = semester,
            onValueChange = {
                semester = it
                savedBanner = false
            },
            label = { Text("Semester") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = room,
            onValueChange = {
                room = it
                savedBanner = false
            },
            label = { Text("Room") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = effectiveFrom,
            onValueChange = {
                effectiveFrom = it
                savedBanner = false
            },
            label = { Text("Effective From") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        if (savedBanner) {
            Text(
                text = "Details saved and synced with widget.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        Button(
            onClick = {
                onSave(college, semester, room, effectiveFrom)
                savedBanner = true
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("editor_save_info_button"),
        ) {
            Text("Save Details")
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditClassDialog(
    existingSlot: RoutineSlot?,
    subjects: Map<String, String>,
    onDismiss: () -> Unit,
    onSave: (RoutineSlot) -> Unit,
) {
    var startTime by remember { mutableStateOf(existingSlot?.startTime ?: LocalTime.of(7, 0)) }
    var endTime by remember { mutableStateOf(existingSlot?.endTime ?: LocalTime.of(8, 30)) }
    var subjectCode by remember { mutableStateOf(existingSlot?.subjectCode ?: "") }
    var subjectName by remember { mutableStateOf(existingSlot?.subjectName ?: "") }
    var teacher by remember { mutableStateOf(existingSlot?.teacher ?: "") }
    var type by remember { mutableStateOf(existingSlot?.type ?: ClassType.LECTURE) }
    var group by remember { mutableStateOf(existingSlot?.group ?: SlotGroup.ALL) }
    var errorText by remember { mutableStateOf<String?>(null) }

    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existingSlot == null) "Add Class" else "Edit Class") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { pickingStart = true },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Start: ${RoutineCalculator.formatTime(startTime)}")
                    }
                    OutlinedButton(
                        onClick = { pickingEnd = true },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("End: ${RoutineCalculator.formatTime(endTime)}")
                    }
                }

                if (subjects.isNotEmpty()) {
                    Text(
                        text = "Quick pick subject",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        subjects.forEach { (code, fullName) ->
                            FilterChip(
                                selected = subjectCode == code,
                                onClick = {
                                    subjectCode = code
                                    subjectName = fullName
                                    errorText = null
                                },
                                label = { Text(code) },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = subjectCode,
                    onValueChange = {
                        subjectCode = it
                        if (subjects.containsKey(it.trim())) {
                            subjectName = subjects[it.trim()].orEmpty()
                        }
                        errorText = null
                    },
                    label = { Text("Subject Code (e.g. DL, OS)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = subjectName,
                    onValueChange = { subjectName = it },
                    label = { Text("Full Subject Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = teacher,
                    onValueChange = { teacher = it },
                    label = { Text("Teacher (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                HorizontalDivider()

                Text(text = "Class Type", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ClassType.entries.forEach { entry ->
                        FilterChip(
                            selected = type == entry,
                            onClick = { type = entry },
                            label = { Text(entry.displayLabel) },
                        )
                    }
                }

                Text(text = "Group", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SlotGroup.entries.forEach { entry ->
                        FilterChip(
                            selected = group == entry,
                            onClick = { group = entry },
                            label = {
                                Text(
                                    when (entry) {
                                        SlotGroup.ALL -> "All"
                                        SlotGroup.A -> "Group A"
                                        SlotGroup.B -> "Group B"
                                    },
                                )
                            },
                        )
                    }
                }

                if (errorText != null) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val code = subjectCode.trim()
                    if (code.isEmpty()) {
                        errorText = "Enter a subject code."
                        return@Button
                    }
                    if (!endTime.isAfter(startTime)) {
                        errorText = "End time must be after start time."
                        return@Button
                    }
                    onSave(
                        RoutineSlot(
                            startTime = startTime,
                            endTime = endTime,
                            subjectCode = code,
                            subjectName = subjectName.trim().ifEmpty { code },
                            teacher = teacher.trim(),
                            type = type,
                            group = group,
                        ),
                    )
                },
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )

    if (pickingStart) {
        TimePickerModal(
            title = "Start Time",
            initialTime = startTime,
            onDismiss = { pickingStart = false },
            onConfirm = { picked ->
                startTime = picked
                errorText = null
                pickingStart = false
            },
        )
    }

    if (pickingEnd) {
        TimePickerModal(
            title = "End Time",
            initialTime = endTime,
            onDismiss = { pickingEnd = false },
            onConfirm = { picked ->
                endTime = picked
                errorText = null
                pickingEnd = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerModal(
    title: String,
    initialTime: LocalTime,
    onDismiss: () -> Unit,
    onConfirm: (LocalTime) -> Unit,
) {
    val state = rememberTimePickerState(
        initialHour = initialTime.hour,
        initialMinute = initialTime.minute,
        is24Hour = true,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(state = state) },
        confirmButton = {
            Button(onClick = { onConfirm(LocalTime.of(state.hour, state.minute)) }) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun EditSubjectDialog(
    existingEntry: Pair<String, String>?,
    onDismiss: () -> Unit,
    onSave: (code: String, name: String) -> Unit,
) {
    var code by remember { mutableStateOf(existingEntry?.first ?: "") }
    var name by remember { mutableStateOf(existingEntry?.second ?: "") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existingEntry == null) "Add Subject" else "Edit Subject") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = code,
                    onValueChange = {
                        code = it
                        errorText = null
                    },
                    label = { Text("Short Code (e.g. DL)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Full Name (e.g. Digital Logic)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (errorText != null) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedCode = code.trim()
                    if (trimmedCode.isEmpty()) {
                        errorText = "Subject code cannot be empty."
                        return@Button
                    }
                    onSave(trimmedCode, name.trim().ifEmpty { trimmedCode })
                },
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

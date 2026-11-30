package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.material3.ColorProviders
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.MainActivity
import com.example.R
import com.example.data.GroupPreferences
import com.example.data.RoutineRepository
import com.example.domain.RoutineCalculator
import com.example.model.DisplayClassItem
import com.example.model.RoutineSnapshot
import com.example.model.SlotStatus
import com.example.model.StudentGroup
import com.example.ui.theme.AppDarkColorScheme
import com.example.ui.theme.AppLightColorScheme
import java.time.ZonedDateTime

object RoutineWidgetColors {
    val colors = ColorProviders(
        light = AppLightColorScheme,
        dark = AppDarkColorScheme,
    )
}

class RoutineWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RoutineGlanceWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetUpdateScheduler.ensurePeriodicSafetyNet(context)
        WidgetUpdateScheduler.enqueueImmediateRefresh(context)
    }
}

suspend fun pushWidgetStateAndRefresh(context: Context) {
    val appContext = context.applicationContext
    val group = GroupPreferences.getGroup(appContext)
    val widget = RoutineGlanceWidget()
    val manager = GlanceAppWidgetManager(appContext)
    val glanceIds = manager.getGlanceIds(RoutineGlanceWidget::class.java)
    for (glanceId in glanceIds) {
        updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
            val mutable = prefs.toMutablePreferences()
            mutable[RoutineGlanceWidget.KEY_REVISION] =
                (prefs[RoutineGlanceWidget.KEY_REVISION] ?: 0) + 1
            mutable[RoutineGlanceWidget.KEY_GROUP] = group.name
            mutable
        }
        widget.update(appContext, glanceId)
    }
}

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        pushWidgetStateAndRefresh(context)
        WidgetUpdateScheduler.scheduleNextBoundary(context)
    }
}

class ToggleGroupWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val current = GroupPreferences.getGroup(context)
        val next = if (current == StudentGroup.A) StudentGroup.B else StudentGroup.A
        GroupPreferences.setGroup(context, next)
        pushWidgetStateAndRefresh(context)
        WidgetUpdateScheduler.scheduleNextBoundary(context)
    }
}

class RoutineGlanceWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override val sizeMode: SizeMode = SizeMode.Responsive(RESPONSIVE_BUCKETS)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appContext = context.applicationContext
        val initialGroup = GroupPreferences.getGroup(appContext)

        provideContent {
            val prefs = currentState<Preferences>()
            val revision = prefs[KEY_REVISION] ?: 0
            val groupName = prefs[KEY_GROUP] ?: initialGroup.name
            val activeGroup = runCatching { StudentGroup.valueOf(groupName) }.getOrDefault(initialGroup)

            val snapshot = remember(revision, activeGroup) {
                val routine = RoutineRepository.getRoutine(appContext)
                val now = ZonedDateTime.now(RoutineCalculator.KATHMANDU_ZONE)
                RoutineCalculator.getCurrentAndNext(now, activeGroup, routine)
            }

            GlanceTheme(colors = RoutineWidgetColors.colors) {
                RoutineWidgetRoot(snapshot = snapshot)
            }
        }
    }

    override fun onCompositionError(
        context: Context,
        glanceId: GlanceId,
        appWidgetId: Int,
        throwable: Throwable,
    ) {
        val fallback = RemoteViews(context.packageName, android.R.layout.simple_list_item_1).apply {
            setTextViewText(android.R.id.text1, "Tap to open Cosmos Routine")
        }
        AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
    }

    companion object {
        val KEY_REVISION = intPreferencesKey("routine_widget_revision")
        val KEY_GROUP = stringPreferencesKey("routine_widget_group")

        private val SMALL_SIZE = DpSize(110.dp, 40.dp)
        private val MEDIUM_SIZE = DpSize(220.dp, 100.dp)
        private val LARGE_SIZE = DpSize(220.dp, 185.dp)

        private val RESPONSIVE_BUCKETS = setOf(SMALL_SIZE, MEDIUM_SIZE, LARGE_SIZE)
    }
}

@Composable
private fun RoutineWidgetRoot(snapshot: RoutineSnapshot) {
    val size = LocalSize.current
    val isSmall = size.width < 200.dp || size.height < 95.dp
    val showTodayList = size.height >= 175.dp && size.width >= 200.dp

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
            .cornerRadius(16.dp)
            .clickable(actionStartActivity<MainActivity>())
            .padding(if (isSmall) 8.dp else 12.dp),
    ) {
        WidgetHeader(snapshot = snapshot, isCompact = isSmall)

        Spacer(modifier = GlanceModifier.height(if (isSmall) 4.dp else 8.dp))

        if (isSmall) {
            SmallWidgetContent(snapshot = snapshot)
        } else {
            NowAndNextSection(snapshot = snapshot)

            if (showTodayList && !snapshot.isHoliday && snapshot.todayClasses.isNotEmpty()) {
                Spacer(modifier = GlanceModifier.height(8.dp))
                Text(
                    text = "TODAY • ${snapshot.room.uppercase()}",
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Spacer(modifier = GlanceModifier.height(4.dp))
                TodayScheduleList(items = snapshot.todayClasses)
            }
        }
    }
}

@Composable
private fun WidgetHeader(snapshot: RoutineSnapshot, isCompact: Boolean) {
    val dateLabel = RoutineCalculator.formatHeaderDate(snapshot.now)

    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = dateLabel,
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurface,
                        fontSize = if (isCompact) 12.sp else 14.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
                if (snapshot.isHoliday) {
                    Spacer(modifier = GlanceModifier.width(6.dp))
                    Box(
                        modifier = GlanceModifier
                            .background(GlanceTheme.colors.tertiaryContainer)
                            .cornerRadius(6.dp)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "Holiday",
                            style = TextStyle(
                                color = GlanceTheme.colors.onTertiaryContainer,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                }
            }
            if (!isCompact) {
                Text(
                    text = "${snapshot.room} • ${snapshot.semester}",
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 10.sp,
                    ),
                    maxLines = 1,
                )
            }
        }

        Box(
            modifier = GlanceModifier
                .background(GlanceTheme.colors.secondaryContainer)
                .cornerRadius(8.dp)
                .clickable(actionRunCallback<ToggleGroupWidgetAction>())
                .padding(horizontal = 7.dp, vertical = 3.dp),
        ) {
            Text(
                text = if (snapshot.group == StudentGroup.A) "Grp A" else "Grp B",
                style = TextStyle(
                    color = GlanceTheme.colors.onSecondaryContainer,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }

        if (!isCompact) {
            Spacer(modifier = GlanceModifier.width(6.dp))
            Box(
                modifier = GlanceModifier
                    .size(26.dp)
                    .background(GlanceTheme.colors.surfaceVariant)
                    .cornerRadius(8.dp)
                    .clickable(actionRunCallback<RefreshWidgetAction>()),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_refresh),
                    contentDescription = "Refresh widget",
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant),
                    modifier = GlanceModifier.size(15.dp),
                )
            }
        }
    }
}

@Composable
private fun SmallWidgetContent(snapshot: RoutineSnapshot) {
    if (snapshot.isHoliday) {
        val next = snapshot.next
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.tertiaryContainer)
                .cornerRadius(10.dp)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Holiday • Weekend",
                style = TextStyle(
                    color = GlanceTheme.colors.onTertiaryContainer,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
            if (next != null) {
                Text(
                    text = "${RoutineCalculator.dayShortName(next.dayOfWeek)} ${RoutineCalculator.formatTime(next.slot.startTime)}: ${next.slot.subjectCode}",
                    style = TextStyle(
                        color = GlanceTheme.colors.onTertiaryContainer,
                        fontSize = 10.sp,
                    ),
                    maxLines = 1,
                )
            }
        }
        return
    }

    val current = snapshot.current
    val next = snapshot.next
    if (current != null) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.primaryContainer)
                .cornerRadius(10.dp)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "NOW • ${current.slot.subjectCode}",
                    style = TextStyle(
                        color = GlanceTheme.colors.onPrimaryContainer,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    modifier = GlanceModifier.defaultWeight(),
                    maxLines = 1,
                )
                Text(
                    text = RoutineCalculator.formatDurationMinutesLeft(current.timeLeft),
                    style = TextStyle(
                        color = GlanceTheme.colors.onPrimaryContainer,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                )
            }
            val meta = buildString {
                if (current.slot.teacher.isNotBlank()) append("${current.slot.teacher} • ")
                append(current.slot.type.displayLabel)
                if (next != null && !next.isNextDayOrLater) {
                    append(" • Next ${next.slot.subjectCode} ${RoutineCalculator.formatTime(next.slot.startTime)}")
                }
            }
            Text(
                text = meta,
                style = TextStyle(
                    color = GlanceTheme.colors.onPrimaryContainer,
                    fontSize = 10.sp,
                ),
                maxLines = 1,
            )
        }
    } else if (next != null) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.tertiaryContainer)
                .cornerRadius(10.dp)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val prefix = if (snapshot.isDuringBreak && snapshot.breakUntil != null) {
                "Break until ${RoutineCalculator.formatTime(snapshot.breakUntil)}"
            } else if (next.isNextDayOrLater) {
                "Next (${RoutineCalculator.dayShortName(next.dayOfWeek)})"
            } else {
                "NEXT • ${RoutineCalculator.formatTime(next.slot.startTime)}"
            }
            Text(
                text = prefix,
                style = TextStyle(
                    color = GlanceTheme.colors.onTertiaryContainer,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
            Text(
                text = "${next.slot.subjectCode} (${RoutineCalculator.formatStartsIn(next.startsIn)})",
                style = TextStyle(
                    color = GlanceTheme.colors.onTertiaryContainer,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun NowAndNextSection(snapshot: RoutineSnapshot) {
    if (snapshot.isHoliday) {
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            Column(
                modifier = GlanceModifier
                    .defaultWeight()
                    .background(GlanceTheme.colors.surfaceVariant)
                    .cornerRadius(12.dp)
                    .padding(10.dp),
            ) {
                Text(
                    text = "HOLIDAY",
                    style = TextStyle(
                        color = GlanceTheme.colors.primary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Spacer(modifier = GlanceModifier.height(2.dp))
                Text(
                    text = "Weekend Off",
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Text(
                    text = "No classes Sat–Sun",
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 11.sp,
                    ),
                )
            }
            Spacer(modifier = GlanceModifier.width(8.dp))
            NextClassCard(
                snapshot = snapshot,
                modifier = GlanceModifier.defaultWeight(),
            )
        }
        return
    }

    Row(modifier = GlanceModifier.fillMaxWidth()) {
        NowClassCard(
            snapshot = snapshot,
            modifier = GlanceModifier.defaultWeight(),
        )
        Spacer(modifier = GlanceModifier.width(8.dp))
        NextClassCard(
            snapshot = snapshot,
            modifier = GlanceModifier.defaultWeight(),
        )
    }
}

@Composable
private fun NowClassCard(snapshot: RoutineSnapshot, modifier: GlanceModifier = GlanceModifier) {
    val current = snapshot.current
    val bgColor = if (current != null) {
        GlanceTheme.colors.primaryContainer
    } else {
        GlanceTheme.colors.surfaceVariant
    }
    val titleColor = if (current != null) {
        GlanceTheme.colors.onPrimaryContainer
    } else {
        GlanceTheme.colors.onSurface
    }
    val subColor = if (current != null) {
        GlanceTheme.colors.onPrimaryContainer
    } else {
        GlanceTheme.colors.onSurfaceVariant
    }

    Column(
        modifier = modifier
            .background(bgColor)
            .cornerRadius(12.dp)
            .padding(10.dp),
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "NOW",
                style = TextStyle(
                    color = if (current != null) GlanceTheme.colors.primary else GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            if (current != null) {
                Text(
                    text = current.slot.type.displayLabel,
                    style = TextStyle(
                        color = subColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                )
            }
        }
        Spacer(modifier = GlanceModifier.height(3.dp))
        when {
            current != null -> {
                Text(
                    text = "${current.slot.subjectCode} • ${current.slot.subjectName}",
                    style = TextStyle(
                        color = titleColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
                val teacherText = if (current.slot.teacher.isNotBlank()) {
                    "${current.slot.teacher} • ${RoutineCalculator.formatDurationMinutesLeft(current.timeLeft)}"
                } else {
                    RoutineCalculator.formatDurationMinutesLeft(current.timeLeft)
                }
                Text(
                    text = teacherText,
                    style = TextStyle(
                        color = subColor,
                        fontSize = 11.sp,
                    ),
                    maxLines = 1,
                )
            }
            snapshot.isDuringBreak && snapshot.breakUntil != null -> {
                Text(
                    text = "Break Time",
                    style = TextStyle(
                        color = titleColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
                Text(
                    text = "Break until ${RoutineCalculator.formatTime(snapshot.breakUntil)}",
                    style = TextStyle(
                        color = subColor,
                        fontSize = 11.sp,
                    ),
                    maxLines = 1,
                )
            }
            snapshot.todayClasses.all { it.status == SlotStatus.FINISHED } && snapshot.todayClasses.isNotEmpty() -> {
                Text(
                    text = "All Done",
                    style = TextStyle(
                        color = titleColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
                Text(
                    text = "Classes finished today",
                    style = TextStyle(
                        color = subColor,
                        fontSize = 11.sp,
                    ),
                    maxLines = 1,
                )
            }
            else -> {
                Text(
                    text = "No Class Now",
                    style = TextStyle(
                        color = titleColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
                Text(
                    text = "Before first session",
                    style = TextStyle(
                        color = subColor,
                        fontSize = 11.sp,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun NextClassCard(snapshot: RoutineSnapshot, modifier: GlanceModifier = GlanceModifier) {
    val next = snapshot.next
    Column(
        modifier = modifier
            .background(GlanceTheme.colors.tertiaryContainer)
            .cornerRadius(12.dp)
            .padding(10.dp),
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (next?.isNextDayOrLater == true) {
                    "NEXT (${RoutineCalculator.dayShortName(next.dayOfWeek).uppercase()})"
                } else {
                    "NEXT"
                },
                style = TextStyle(
                    color = GlanceTheme.colors.tertiary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            if (next != null) {
                Text(
                    text = RoutineCalculator.formatTime(next.slot.startTime),
                    style = TextStyle(
                        color = GlanceTheme.colors.onTertiaryContainer,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
        }
        Spacer(modifier = GlanceModifier.height(3.dp))
        if (next != null) {
            val subjectLine = if (next.slot.teacher.isNotBlank()) {
                "${next.slot.subjectCode} (${next.slot.teacher})"
            } else {
                next.slot.subjectCode
            }
            Text(
                text = subjectLine,
                style = TextStyle(
                    color = GlanceTheme.colors.onTertiaryContainer,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
            val subLine = if (next.breakUntilTime != null) {
                "Break until ${RoutineCalculator.formatTime(next.breakUntilTime)}"
            } else {
                RoutineCalculator.formatStartsIn(next.startsIn)
            }
            Text(
                text = subLine,
                style = TextStyle(
                    color = GlanceTheme.colors.onTertiaryContainer,
                    fontSize = 11.sp,
                ),
                maxLines = 1,
            )
        } else {
            Text(
                text = "No upcoming",
                style = TextStyle(
                    color = GlanceTheme.colors.onTertiaryContainer,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Text(
                text = "Check full schedule",
                style = TextStyle(
                    color = GlanceTheme.colors.onTertiaryContainer,
                    fontSize = 11.sp,
                ),
            )
        }
    }
}

@Composable
private fun TodayScheduleList(items: List<DisplayClassItem>) {
    LazyColumn(
        modifier = GlanceModifier.fillMaxSize(),
    ) {
        items(
            items = items,
            itemId = { item -> "${item.slot.startTime}_${item.slot.subjectCode}_${item.slot.group}".hashCode().toLong() },
        ) { item ->
            TodayScheduleRow(item = item)
        }
    }
}

@Composable
private fun TodayScheduleRow(item: DisplayClassItem) {
    val isCurrent = item.status == SlotStatus.CURRENT
    val isFinished = item.status == SlotStatus.FINISHED

    val rowBg = when {
        isCurrent -> GlanceTheme.colors.primaryContainer
        else -> GlanceTheme.colors.surface
    }
    val primaryTextColor = when {
        isCurrent -> GlanceTheme.colors.onPrimaryContainer
        isFinished -> GlanceTheme.colors.onSurfaceVariant
        else -> GlanceTheme.colors.onSurface
    }
    val secondaryTextColor = when {
        isCurrent -> GlanceTheme.colors.onPrimaryContainer
        else -> GlanceTheme.colors.onSurfaceVariant
    }

    Box(modifier = GlanceModifier.padding(bottom = 3.dp)) {
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(rowBg)
                .cornerRadius(8.dp)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${RoutineCalculator.formatTime(item.slot.startTime)}–${RoutineCalculator.formatTime(item.slot.endTime)}",
                style = TextStyle(
                    color = secondaryTextColor,
                    fontSize = 10.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                ),
            )
            Spacer(modifier = GlanceModifier.width(8.dp))
            Text(
                text = if (isFinished) "${item.slot.subjectCode} ✓" else item.slot.subjectCode,
                style = TextStyle(
                    color = primaryTextColor,
                    fontSize = 11.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                ),
                modifier = GlanceModifier.defaultWeight(),
                maxLines = 1,
            )
            val rightText = buildString {
                if (item.slot.teacher.isNotBlank()) {
                    append(item.slot.teacher)
                    append(" • ")
                }
                append(item.slot.type.shortBadge)
                if (isCurrent) append(" • NOW")
            }
            Text(
                text = rightText,
                style = TextStyle(
                    color = if (isCurrent) GlanceTheme.colors.primary else secondaryTextColor,
                    fontSize = 10.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                ),
                maxLines = 1,
            )
        }
    }
}

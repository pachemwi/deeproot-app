package com.pcm.bibleapp.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pcm.bibleapp.AppViewModel
import com.pcm.bibleapp.Overlay
import com.pcm.bibleapp.data.PlanBuilder
import com.pcm.bibleapp.data.PlanDay
import com.pcm.bibleapp.data.PlanDef
import com.pcm.bibleapp.data.PlanProgress
import com.pcm.bibleapp.data.Plans
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val dayFormat = DateTimeFormatter.ofPattern("EEE d MMM yyyy")

private fun statusText(progress: PlanProgress, plan: PlanDef, today: LocalDate): String {
    val behind = progress.daysBehind(today, plan.days)
    return when {
        progress.done.size >= plan.days -> "Plan completed"
        behind == 1 -> "1 day behind"
        behind > 1 -> "$behind days behind"
        progress.dayOn(today) in progress.done -> "Today's reading is done"
        else -> "On track"
    }
}

private fun streakText(streak: Int): String = when (streak) {
    0 -> "No reading streak yet. Tick off a day to start one."
    1 -> "Reading streak: 1 day"
    else -> "Reading streak: $streak days in a row"
}

/** The Plans tab: plans in progress, then plans that can be started. */
@Composable
fun PlansScreen(vm: AppViewModel) {
    val today = LocalDate.now()
    val joined = Plans.all.filter { it.id in vm.planProgress }
    val available = Plans.all.filter { it.id !in vm.planProgress }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Reading plans", style = MaterialTheme.typography.headlineSmall)
            if (joined.isNotEmpty()) {
                Text(
                    text = streakText(vm.streak),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }

        if (joined.isNotEmpty()) {
            item { ListHeading("Your plans") }
            items(joined, key = { it.id }) { plan ->
                val progress = vm.planProgress.getValue(plan.id)
                val nextDay = progress.firstUnread(plan.days)
                val readings = nextDay?.let { vm.schedules[plan.id]?.getOrNull(it - 1) }
                PlanCard(onClick = { vm.showPlan(plan.id) }) {
                    Text(plan.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    ProgressLine(progress.done.size, plan.days)
                    Text(
                        text = statusText(progress, plan, today),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (progress.daysBehind(today, plan.days) > 0) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    if (nextDay != null && readings != null) {
                        val labels = PlanBuilder.groups(readings.passages, vm.books).joinToString("; ") { it.label }
                        Text(
                            text = "Next: Day $nextDay  ·  $labels",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }

        if (available.isNotEmpty()) {
            item { ListHeading(if (joined.isEmpty()) "Choose a plan" else "Start another plan") }
            items(available, key = { it.id }) { plan ->
                PlanCard(onClick = null) {
                    Text(plan.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = plan.blurb,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                    FilledTonalButton(
                        onClick = { vm.startPlan(plan) },
                        enabled = vm.schedules.isNotEmpty(),
                        modifier = Modifier.padding(top = 8.dp),
                    ) {
                        Text("Start today")
                    }
                }
            }
        }
    }
}

@Composable
private fun ListHeading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun PlanCard(onClick: (() -> Unit)?, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = shape,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Column(Modifier.padding(16.dp)) { content() }
    }
}

@Composable
private fun ProgressLine(done: Int, total: Int) {
    val fraction = if (total == 0) 0f else done.toFloat() / total
    LinearProgressIndicator(
        progress = { fraction },
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp),
    )
    Text(
        text = "$done of $total days read  ·  ${(fraction * 100).toInt()}%",
        style = MaterialTheme.typography.labelLarge,
    )
}

/** One plan: progress, catching up, and the full day-by-day schedule. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanScreen(vm: AppViewModel) {
    val plan = vm.openPlanId?.let { Plans.byId(it) }
    val progress = plan?.let { vm.planProgress[it.id] }
    val schedule = plan?.let { vm.schedules[it.id] }
    val close = { vm.overlays.remove(Overlay.Plan); Unit }
    var menuOpen by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<String?>(null) } // "restart" or "leave"

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(plan?.title ?: "Reading plan") },
                navigationIcon = {
                    IconButton(onClick = close) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (plan != null && progress != null) {
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Plan options")
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(text = { Text("Restart from Day 1") }, onClick = {
                                    menuOpen = false
                                    confirm = "restart"
                                })
                                DropdownMenuItem(text = { Text("Leave this plan") }, onClick = {
                                    menuOpen = false
                                    confirm = "leave"
                                })
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (plan == null || progress == null || schedule == null) {
            Text("Loading…", modifier = Modifier.padding(padding).padding(24.dp))
            return@Scaffold
        }

        val today = LocalDate.now()
        val todayDay = progress.dayOn(today)
        val behind = progress.daysBehind(today, plan.days)
        val firstUnread = progress.firstUnread(plan.days)
        // Open the list at the first unread day, with the day before it visible for context.
        val listState = rememberLazyListState(
            initialFirstVisibleItemIndex = ((firstUnread ?: plan.days) - 2).coerceIn(0, plan.days - 1)
        )

        Column(Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
                ProgressLine(progress.done.size, plan.days)
                Text(
                    text = statusText(progress, plan, today) + "  ·  " + streakText(vm.streak),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                if (behind > 0 && firstUnread != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text(
                                text = "You can read the missed days and tick them off, or move the " +
                                    "schedule so that Day $firstUnread becomes today's reading.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Button(onClick = { vm.catchUpPlan(plan) }, modifier = Modifier.padding(top = 8.dp)) {
                                Text("Move schedule to today")
                            }
                        }
                    }
                }
            }
            HorizontalDivider()
            LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
                items(schedule, key = { it.day }) { day ->
                    DayRow(
                        vm = vm,
                        plan = plan,
                        day = day,
                        date = progress.dateOf(day.day),
                        isToday = day.day == todayDay,
                        isMissed = day.day < todayDay && day.day !in progress.done,
                        done = day.day in progress.done,
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                }
            }
        }
    }

    val action = confirm
    if (action != null && plan != null) {
        val leaving = action == "leave"
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(if (leaving) "Leave this plan?" else "Restart this plan?") },
            text = {
                Text(
                    if (leaving) {
                        "Your progress in “${plan.title}” will be deleted."
                    } else {
                        "Your progress will be cleared and Day 1 will be today."
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    if (leaving) vm.leavePlan(plan) else vm.restartPlan(plan)
                }) {
                    Text(if (leaving) "Leave plan" else "Restart")
                }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayRow(
    vm: AppViewModel,
    plan: PlanDef,
    day: PlanDay,
    date: LocalDate,
    isToday: Boolean,
    isMissed: Boolean,
    done: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = buildString {
                    append("Day ${day.day}  ·  ")
                    append(if (isToday) "Today" else date.format(dayFormat))
                    if (isMissed) append("  ·  missed")
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                color = when {
                    isMissed -> MaterialTheme.colorScheme.error
                    isToday -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (group in PlanBuilder.groups(day.passages, vm.books)) {
                    AssistChip(
                        onClick = { vm.readFromPlan(plan.id, group.bookId, group.chapter, group.verse) },
                        label = { Text(group.label) },
                    )
                }
            }
        }
        Checkbox(checked = done, onCheckedChange = { vm.setPlanDayDone(plan.id, day.day, it) })
    }
}

package com.example.features.assistant

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.ActivityTaskEntity
import com.example.data.local.entity.ConversationSessionEntity
import com.example.data.local.entity.DailyReviewEntity
import com.example.data.local.entity.GoalEntity
import com.example.data.local.entity.HabitEntity
import com.example.data.local.entity.UserMemoryEntity
import com.example.data.local.entity.WeeklyReviewEntity
import com.example.data.preferences.AssistantPersonality
import com.example.domain.assistant.MemorySearchHit
import com.example.domain.assistant.ReviewEnergyLevel
import com.example.domain.assistant.ReviewObstacle
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DarkDivider
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.utilities.JalaliCalendar
import com.example.utilities.PersianTextUtils
import java.util.Calendar

private val memoryLevelLabels = listOf(
    "PROFILE" to "اطلاعات مهم",
    "PREFERENCE" to "ترجیحات",
    "CONSTRAINT" to "محدودیت زمانی",
    "GOAL_NOTE" to "یادداشت هدف"
)

@Composable
fun ConversationSessionsSheetContent(
    sessions: List<ConversationSessionEntity>,
    activeSessionId: Long,
    accentColor: Color,
    onStartNewSession: () -> Unit,
    onSelectSession: (Long) -> Unit,
    onRenameSession: (Long, String) -> Unit = { _, _ -> },
    onDeleteSession: (Long) -> Unit
) {
    var editingSessionId by remember { mutableStateOf<Long?>(null) }
    var editingTitleText by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 460.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "تاریخچه گفتگوها",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = onStartNewSession,
                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("sessions_new_chat_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("گفتگوی جدید")
            }
        }

        if (editingSessionId != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = editingTitleText,
                    onValueChange = { editingTitleText = it },
                    placeholder = { Text("عنوان جدید گفتگو...", color = TextMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accentColor,
                        unfocusedBorderColor = DarkDivider,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("rename_session_input")
                )
                Button(
                    onClick = {
                        val targetId = editingSessionId
                        val clean = editingTitleText.trim()
                        if (targetId != null && clean.isNotBlank()) {
                            onRenameSession(targetId, clean)
                            editingSessionId = null
                            editingTitleText = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("confirm_rename_session_button")
                ) {
                    Text("ذخیره")
                }
            }
        }

        if (sessions.isEmpty()) {
            Text(
                text = "گفتگویی ذخیره نشده است.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        } else {
            sessions.forEach { session ->
                val isSelected = session.id == activeSessionId
                val cal = Calendar.getInstance().apply {
                    timeInMillis = session.updatedAt.takeIf { it > 0 } ?: System.currentTimeMillis()
                }
                val dateLabel = JalaliCalendar.epochDayToJalali(JalaliCalendar.calendarToEpochDay(cal)).formatShort(true)
                val timeLabel = PersianTextUtils.formatTime(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))

                Surface(
                    onClick = { onSelectSession(session.id) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) accentColor.copy(alpha = 0.16f) else DarkSurfaceElevated,
                    border = if (isSelected) BorderStroke(1.dp, accentColor) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("conversation_session_card_${session.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = null,
                            tint = if (isSelected) accentColor else TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = session.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = TextPrimary
                            )
                            Text(
                                text = "$dateLabel • $timeLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                        IconButton(
                            onClick = {
                                editingSessionId = session.id
                                editingTitleText = session.title
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("rename_session_button_${session.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "تغییر عنوان گفتگو",
                                tint = TextSecondary
                            )
                        }
                        if (sessions.size > 1) {
                            IconButton(
                                onClick = { onDeleteSession(session.id) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("delete_session_button_${session.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "حذف گفتگو",
                                    tint = DangerRed.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
fun MemoryManagementSheetContent(
    memories: List<UserMemoryEntity>,
    searchResults: List<MemorySearchHit>,
    accentColor: Color,
    onSearchMemories: (String) -> Unit,
    onSaveMemory: (level: String, content: String) -> Unit,
    onUpdateMemory: (UserMemoryEntity) -> Unit,
    onDeleteMemory: (Long) -> Unit
) {
    var selectedLevel by remember { mutableStateOf("PREFERENCE") }
    var newMemoryText by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var editingMemory by remember { mutableStateOf<UserMemoryEntity?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 560.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Psychology, contentDescription = null, tint = accentColor)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "حافظه هوشمند سه‌سطحی",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
        }
        Text(
            text = "حافظه کوتاه‌مدت (مکالمه)، بلندمدت (ترجیحات با رضایت شما) و عملیاتی (کارها و اهداف) قابل جستجو، ویرایش و حذف هستند.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        // Multi-level Search bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = {
                searchQuery = it
                onSearchMemories(it)
            },
            placeholder = { Text("جستجو در هر ۳ سطح حافظه...", color = TextMuted) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "جستجو", tint = accentColor) },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = accentColor,
                unfocusedBorderColor = DarkDivider,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("memory_search_input")
        )

        if (searchQuery.isNotBlank()) {
            if (searchResults.isEmpty()) {
                Text(
                    text = "موردی برای «$searchQuery» در حافظه‌ها یافت نشد.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            } else {
                Text(
                    text = "نتایج جستجو (${PersianTextUtils.formatInt(searchResults.size)}):",
                    style = MaterialTheme.typography.labelMedium,
                    color = accentColor,
                    fontWeight = FontWeight.Bold
                )
                searchResults.take(8).forEach { hit ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = DarkSurfaceElevated,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = hit.levelLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor
                            )
                            Text(
                                text = hit.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimary
                            )
                            Text(
                                text = hit.content,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            memoryLevelLabels.forEach { (key, label) ->
                FilterChip(
                    selected = selectedLevel == key,
                    onClick = { selectedLevel = key },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accentColor.copy(alpha = 0.25f),
                        selectedLabelColor = TextPrimary
                    )
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = newMemoryText,
                onValueChange = { newMemoryText = it },
                placeholder = { Text("مثلاً: صبح‌ها ساعت ۸ تا ۱۰ تمرکز بالایی دارم", color = TextMuted) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accentColor,
                    unfocusedBorderColor = DarkDivider,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                ),
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    val trimmed = newMemoryText.trim()
                    if (trimmed.isNotBlank()) {
                        val targetEditing = editingMemory
                        if (targetEditing != null) {
                            onUpdateMemory(targetEditing.copy(level = selectedLevel, content = trimmed))
                            editingMemory = null
                        } else {
                            onSaveMemory(selectedLevel, trimmed)
                        }
                        newMemoryText = ""
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(if (editingMemory != null) "ذخیره" else "ثبت")
            }
        }

        if (editingMemory != null) {
            TextButton(onClick = {
                editingMemory = null
                newMemoryText = ""
            }) {
                Text("لغو ویرایش", color = TextSecondary)
            }
        }

        if (memories.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = DarkSurfaceElevated,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "هنوز اطلاعات یا محدودیتی در حافظه بلندمدت ذخیره نشده است.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            memories.forEach { mem ->
                val levelTitle = memoryLevelLabels.firstOrNull { it.first == mem.level }?.second ?: mem.level
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = DarkSurfaceElevated,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = levelTitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = mem.content,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (mem.consentGranted) TextPrimary else TextMuted
                            )
                        }
                        Switch(
                            checked = mem.consentGranted,
                            onCheckedChange = { checked ->
                                onUpdateMemory(mem.copy(consentGranted = checked))
                            }
                        )
                        IconButton(
                            onClick = {
                                editingMemory = mem
                                selectedLevel = mem.level
                                newMemoryText = mem.content
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = "ویرایش حافظه", tint = TextSecondary)
                        }
                        IconButton(
                            onClick = { onDeleteMemory(mem.id) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف حافظه", tint = DangerRed)
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
fun AssistantPersonalitySheetContent(
    selectedPersonality: AssistantPersonality,
    accentColor: Color,
    onSelectPersonality: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 480.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = accentColor)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "شخصیت و لحن دستیار",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
        }
        Text(
            text = "لحن گفتگو بر اساس انتخاب شما تنظیم می‌شود بدون آنکه دقت داده‌ها و آمار واقعی تغییر کند.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        AssistantPersonality.entries.forEach { preset ->
            val isSelected = preset == selectedPersonality
            Surface(
                onClick = { onSelectPersonality(preset.key) },
                shape = RoundedCornerShape(14.dp),
                color = if (isSelected) accentColor.copy(alpha = 0.16f) else DarkSurfaceElevated,
                border = if (isSelected) BorderStroke(1.2.dp, accentColor) else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("personality_option_${preset.key.lowercase()}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${preset.persianLabel} (${preset.englishLabel})",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = preset.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "فعال",
                            tint = accentColor
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
fun DailyAndWeeklyReviewSheetContent(
    todayTasks: List<ActivityTaskEntity>,
    todayMorningReview: DailyReviewEntity?,
    todayEveningReview: DailyReviewEntity?,
    latestWeeklyReview: WeeklyReviewEntity?,
    accentColor: Color,
    onSubmitMorningReview: (availableMinutes: Int, energy: ReviewEnergyLevel, obstacle: ReviewObstacle?, note: String) -> Unit,
    onSubmitEveningReview: (energy: ReviewEnergyLevel, obstacle: ReviewObstacle, note: String) -> Unit,
    onGenerateWeeklyReview: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var morningMinutes by remember { mutableIntStateOf(240) }
    var morningEnergy by remember { mutableStateOf(ReviewEnergyLevel.MEDIUM) }
    var morningObstacle by remember { mutableStateOf<ReviewObstacle?>(null) }
    var morningNote by remember { mutableStateOf("") }

    var eveningEnergy by remember { mutableStateOf(ReviewEnergyLevel.MEDIUM) }
    var eveningObstacle by remember { mutableStateOf(ReviewObstacle.TIME) }
    var eveningNote by remember { mutableStateOf("") }

    val completedCount = todayTasks.count { it.isCompleted }
    val pendingCount = todayTasks.count { !it.isCompleted }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 560.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.EventNote, contentDescription = null, tint = accentColor)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "مرور هوشمند روزانه و هفتگی",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("مرور صبح", "مرور شب", "مرور هفتگی").forEachIndexed { idx, label ->
                FilterChip(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accentColor.copy(alpha = 0.25f),
                        selectedLabelColor = TextPrimary
                    ),
                    modifier = Modifier.testTag("review_tab_$idx")
                )
            }
        }

        when (selectedTab) {
            0 -> {
                Text(
                    text = "اولویت‌های باز امروز: ${PersianTextUtils.formatInt(pendingCount)} مورد",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                if (todayMorningReview != null) {
                    Surface(shape = RoundedCornerShape(12.dp), color = DarkSurfaceElevated, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "آخرین چک‌پوینت صبح ثبت‌شده:\n${todayMorningReview.summaryText}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SuccessGreen,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                Text("زمان آزاد امروز (ساعت):", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(60 to "۱ ساعت", 120 to "۲ ساعت", 240 to "۴ ساعت", 360 to "۶ ساعت").forEach { (mins, label) ->
                        FilterChip(
                            selected = morningMinutes == mins,
                            onClick = { morningMinutes = mins },
                            label = { Text(label) }
                        )
                    }
                }
                Text("سطح انرژی فعلی:", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReviewEnergyLevel.entries.forEach { lvl ->
                        FilterChip(
                            selected = morningEnergy == lvl,
                            onClick = { morningEnergy = lvl },
                            label = { Text(lvl.persianLabel) }
                        )
                    }
                }
                Text("مانع احتمالی (اختیاری):", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReviewObstacle.entries.forEach { obs ->
                        FilterChip(
                            selected = morningObstacle == obs,
                            onClick = { morningObstacle = if (morningObstacle == obs) null else obs },
                            label = { Text(obs.persianLabel) }
                        )
                    }
                }
                OutlinedTextField(
                    value = morningNote,
                    onValueChange = { morningNote = it },
                    placeholder = { Text("یادداشت کوتاه صبحگاهی (اختیاری)", color = TextMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accentColor,
                        unfocusedBorderColor = DarkDivider,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { onSubmitMorningReview(morningMinutes, morningEnergy, morningObstacle, morningNote) },
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("submit_morning_review_button")
                ) {
                    Text("تنظیم و ذخیره چک‌پوینت صبحگاهی")
                }
            }

            1 -> {
                Surface(shape = RoundedCornerShape(12.dp), color = DarkSurfaceElevated, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "گزارش واقعی فعالیت‌های امروز:",
                            style = MaterialTheme.typography.labelMedium,
                            color = accentColor,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "انجام‌شده: ${PersianTextUtils.formatInt(completedCount)} • در انتظار / جاافتاده: ${PersianTextUtils.formatInt(pendingCount)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }
                }
                if (todayEveningReview != null) {
                    Surface(shape = RoundedCornerShape(12.dp), color = DarkSurfaceElevated, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "مرور شبانه امروز قبلاً ثبت شده:\nانرژی: ${todayEveningReview.energyLevel} | مانع: ${todayEveningReview.mainObstacle ?: "-"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SuccessGreen,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                Text("سطح انرژی امروز:", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReviewEnergyLevel.entries.forEach { lvl ->
                        FilterChip(
                            selected = eveningEnergy == lvl,
                            onClick = { eveningEnergy = lvl },
                            label = { Text(lvl.persianLabel) }
                        )
                    }
                }
                Text("مهم‌ترین مانع امروز:", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReviewObstacle.entries.forEach { obs ->
                        FilterChip(
                            selected = eveningObstacle == obs,
                            onClick = { eveningObstacle = obs },
                            label = { Text(obs.persianLabel) }
                        )
                    }
                }
                OutlinedTextField(
                    value = eveningNote,
                    onValueChange = { eveningNote = it },
                    placeholder = { Text("یادداشت اختیاری درباره امروز...", color = TextMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accentColor,
                        unfocusedBorderColor = DarkDivider,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { onSubmitEveningReview(eveningEnergy, eveningObstacle, eveningNote) },
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("submit_evening_review_button")
                ) {
                    Text("ثبت مرور شبانه و پیشنهاد برنامه فردا")
                }
            }

            2 -> {
                if (latestWeeklyReview != null) {
                    Surface(shape = RoundedCornerShape(12.dp), color = DarkSurfaceElevated, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "آخرین مرور هفتگی ثبت‌شده",
                                style = MaterialTheme.typography.labelMedium,
                                color = accentColor,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "انجام‌شده: ${PersianTextUtils.formatInt(latestWeeklyReview.completedTasks)} از ${PersianTextUtils.formatInt(latestWeeklyReview.totalTasks)} • استمرار عادت: ${PersianTextUtils.formatInt(latestWeeklyReview.habitConsistencyPercent)}٪",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary
                            )
                            Text(
                                text = latestWeeklyReview.trendSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                } else {
                    Text(
                        text = "هنوز مرور هفتگی ثبت نشده است. با دکمه زیر تمام وظایف، عادت‌ها، اهداف و موانع ۷ روز اخیر تحلیل می‌شود.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Button(
                    onClick = onGenerateWeeklyReview,
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("generate_weekly_review_button")
                ) {
                    Text("تحلیل جامع هفته و پیشنهاد برنامه هفته آینده")
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
fun PlannerAttachmentSheetContent(
    goals: List<GoalEntity>,
    todayTasks: List<ActivityTaskEntity>,
    habits: List<HabitEntity>,
    accentColor: Color,
    onSelectReference: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "پیوست از برنامه برای گفتگو",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
        )
        Text(
            text = "یک هدف، کار یا عادت را انتخاب کن تا مستقیم به پیام اضافه شود.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        if (goals.isEmpty() && todayTasks.isEmpty() && habits.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = DarkSurfaceElevated,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "هنوز هدف، فعالیت یا عادتی ثبت نشده است. می‌توانی همین‌جا از دستیار بخواهی برایت بسازد!",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            goals.take(5).forEach { goal ->
                AttachmentRowCard(
                    icon = Icons.Outlined.Flag,
                    label = "هدف: ${goal.title}",
                    tint = accentColor,
                    onClick = { onSelectReference("درباره هدف «${goal.title}» ") }
                )
            }
            todayTasks.take(5).forEach { task ->
                AttachmentRowCard(
                    icon = Icons.Outlined.CheckBox,
                    label = "کار امروز: ${task.title}",
                    tint = accentColor,
                    onClick = { onSelectReference("درباره کار «${task.title}» ") }
                )
            }
            habits.take(5).forEach { habit ->
                AttachmentRowCard(
                    icon = Icons.Filled.Repeat,
                    label = "عادت: ${habit.title}",
                    tint = accentColor,
                    onClick = { onSelectReference("درباره عادت «${habit.title}» ") }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun AttachmentRowCard(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = DarkSurfaceElevated,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Text(text = label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
        }
    }
}

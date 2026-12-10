package com.example.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.validation.Tak1UserDataValidator
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.LocalAccentTheme
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun PlanYarDrawerSheet(
    userName: String,
    userBio: String,
    onClose: () -> Unit,
    onUpdateProfile: (String, String) -> Unit,
    onOpenRoutines: () -> Unit,
    onOpenAssistant: () -> Unit,
    onOpenOfflineAiSetup: () -> Unit = {},
    onOpenStats: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenThemeCustomization: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenPurchaseHistory: () -> Unit = {},
    onOpenDrawerSupport: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onExitApp: () -> Unit
) {
    val accent = LocalAccentTheme.current
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showExitDialog by remember { mutableStateOf(false) }

    ModalDrawerSheet(
        drawerContainerColor = DarkSurface,
        modifier = Modifier.width(305.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            // Top bar with close arrow at left end (in RTL, end is left!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "بستن منو",
                        tint = accent.primary
                    )
                }
            }

            // Profile Avatar + Edit Pencil + Name
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(modifier = Modifier.size(92.dp)) {
                    Image(
                        painter = painterResource(id = R.drawable.img_default_avatar_1795788416160),
                        contentDescription = "تصویر پروفایل",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(92.dp)
                            .clip(CircleShape)
                    )
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .align(Alignment.BottomStart)
                            .clip(CircleShape)
                            .background(accent.primary)
                            .clickable { showEditProfileDialog = true }
                            .testTag("edit_profile_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "ویرایش پروفایل",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = userName,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                if (userBio.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = userBio,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            DrawerMenuRow(
                icon = Icons.Filled.Loop,
                label = "روتین‌های شخصی",
                onClick = onOpenRoutines,
                testTag = "drawer_routines"
            )
            DrawerMenuRow(
                icon = Icons.AutoMirrored.Filled.Chat,
                label = "گفتگو با دستیار هوشمند",
                onClick = onOpenAssistant,
                testTag = "drawer_assistant"
            )
            DrawerMenuRow(
                icon = Icons.Filled.BarChart,
                label = "گزارش عملکرد",
                onClick = onOpenStats,
                testTag = "drawer_stats"
            )
            DrawerMenuRow(
                icon = Icons.Filled.HelpOutline,
                label = "راهنمای برنامه",
                onClick = onOpenGuide,
                testTag = "drawer_guide"
            )
            DrawerMenuRow(
                icon = Icons.Filled.ReceiptLong,
                label = "سوابق خرید",
                onClick = onOpenPurchaseHistory,
                testTag = "drawer_purchase_history"
            )
            DrawerMenuRow(
                icon = Icons.Filled.Settings,
                label = "تنظیمات",
                onClick = onOpenSettings,
                testTag = "drawer_settings"
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Exit row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { showExitDialog = true }
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                    contentDescription = null,
                    tint = DangerRed,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Text(
                    text = "خداحافظ فعلاً 👋",
                    style = MaterialTheme.typography.bodyLarge,
                    color = DangerRed,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.weight(1f))
            Spacer(modifier = Modifier.height(18.dp))

            val supportLabel = stringResource(R.string.drawer_support_button)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    onClick = onOpenDrawerSupport,
                    shape = CircleShape,
                    color = DarkSurfaceElevated,
                    border = BorderStroke(1.5.dp, accent.primary.copy(alpha = 0.45f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .size(80.dp)
                        .semantics(mergeDescendants = true) {
                            contentDescription = supportLabel
                        }
                        .testTag("drawer_footer_support_button")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SupportAgent,
                            contentDescription = null,
                            tint = accent.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = supportLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }

    if (showEditProfileDialog) {
        EditProfileDialog(
            initialName = userName,
            initialBio = userBio,
            onSave = { name, bio ->
                onUpdateProfile(name, bio)
                showEditProfileDialog = false
            },
            onDismiss = { showEditProfileDialog = false }
        )
    }

    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            containerColor = DarkSurfaceElevated,
            title = { Text("خروج از همراه تک1", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "تمامی برنامه‌ها، هدف‌ها و عادت‌های شما به‌صورت محلی روی گوشی ذخیره شده‌اند. آیا می‌خواهید از برنامه خارج شوید؟",
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showExitDialog = false
                    onExitApp()
                }) {
                    Text("خروج", color = DangerRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitDialog = false }) {
                    Text("بمانم", color = TextPrimary)
                }
            }
        )
    }
}

@Composable
private fun DrawerMenuRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TextPrimary.copy(alpha = 0.9f),
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = TextPrimary,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun EditProfileDialog(
    initialName: String,
    initialBio: String,
    onSave: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val accent = LocalAccentTheme.current
    var name by remember { mutableStateOf(initialName) }
    var bio by remember { mutableStateOf(initialBio) }
    var nameError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkSurfaceElevated,
        title = { Text("ویرایش پروفایل محلی", color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FormOutlinedInput(
                    value = name,
                    onValueChange = {
                        name = it
                        nameError = null
                    },
                    label = "نام نمایشی",
                    testTag = "profile_name_input"
                )
                nameError?.let { err ->
                    Text(
                        text = err,
                        color = DangerRed,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("profile_name_error")
                    )
                }
                FormOutlinedInput(
                    value = bio,
                    onValueChange = { bio = it },
                    label = "شعار یا توضیح کوتاه",
                    testTag = "profile_bio_input"
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val validation = Tak1UserDataValidator.validatePersianName(name)
                if (!validation.isValid) {
                    nameError = validation.errorMessage
                } else {
                    onSave(validation.normalizedValue, bio.trim())
                }
            }) {
                Text("ذخیره", color = accent.primary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف", color = TextSecondary)
            }
        }
    )
}

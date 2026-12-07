package com.example.features.drawer

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.components.FormOutlinedInput
import com.example.components.SubScreenTopBar
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkDivider
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.LocalAccentTheme
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun DrawerSupportScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val accent = LocalAccentTheme.current
    BackHandler(onBack = onBack)

    var selectedTab by remember { mutableStateOf(0) } // 0: Report Issue, 1: Free AI Unlock

    // Report Issue Form State
    var reportName by remember { mutableStateOf("") }
    var reportPhone by remember { mutableStateOf("") }
    var reportProblem by remember { mutableStateOf("") }
    var reportError by remember { mutableStateOf<String?>(null) }

    // Free AI Unlock Form State
    var unlockName by remember { mutableStateOf("") }
    var unlockPhone by remember { mutableStateOf("") }
    var unlockError by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .testTag("drawer_support_screen")
    ) {
        SubScreenTopBar(title = "پشتیبانی همراه تک۱", onBack = onBack)

        // Tabs Toggle Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SupportTabButton(
                title = "ثبت مشکل",
                icon = Icons.Filled.BugReport,
                isSelected = selectedTab == 0,
                accentColor = accent.primary,
                onClick = { selectedTab = 0 },
                modifier = Modifier.weight(1f).testTag("tab_report_issue")
            )
            SupportTabButton(
                title = "بازگشایی رایگان هوش مصنوعی",
                icon = Icons.Filled.LockOpen,
                isSelected = selectedTab == 1,
                accentColor = accent.primary,
                onClick = { selectedTab = 1 },
                modifier = Modifier.weight(1f).testTag("tab_free_ai_unlock")
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (selectedTab == 0) {
                // Option 1: Report Issue Form
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = DarkSurface,
                        border = BorderStroke(1.dp, DarkDivider),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = "گزارش مشکل یا خطای برنامه",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "لطفاً اطلاعات زیر را به‌صورت دستی وارد کنید تا ایمیل گزارش مشکل آماده شود.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )

                            FormOutlinedInput(
                                value = reportName,
                                onValueChange = { reportName = it },
                                label = "نام و نام خانوادگی",
                                testTag = "report_name_input"
                            )

                            FormOutlinedInput(
                                value = reportPhone,
                                onValueChange = { reportPhone = it },
                                label = "شماره تماس",
                                testTag = "report_phone_input"
                            )

                            FormOutlinedInput(
                                value = reportProblem,
                                onValueChange = { reportProblem = it },
                                label = "شرح مشکل (چندخطی)",
                                singleLine = false,
                                minLines = 4,
                                testTag = "report_problem_input"
                            )

                            if (reportError != null) {
                                Text(
                                    text = reportError!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DangerRed
                                )
                            }

                            Button(
                                onClick = {
                                    if (reportName.isBlank() || reportPhone.isBlank() || reportProblem.isBlank()) {
                                        reportError = "لطفاً تمامی فیلدها را پر کنید."
                                    } else {
                                        reportError = null
                                        val subject = Uri.encode("گزارش مشکل کاربر همراه تک۱")
                                        val body = Uri.encode(
                                            "نام و نام خانوادگی: $reportName\n" +
                                                "شماره تماس: $reportPhone\n\n" +
                                                "شرح مشکل:\n$reportProblem"
                                        )
                                        val intent = Intent(Intent.ACTION_SENDTO).apply {
                                            data = Uri.parse("mailto:twshdhndganbazytk@gmail.com?subject=$subject&body=$body")
                                        }
                                        try {
                                            context.startActivity(intent)
                                        } catch (e: Exception) {
                                            reportError = "برنامه ایمیلی روی دستگاه یافت نشد."
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accent.primary,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("report_submit_button")
                            ) {
                                Text("ارسال", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            } else {
                // Option 2: Free AI Unlock Form
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = DarkSurface,
                        border = BorderStroke(1.dp, DarkDivider),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = "درخواست بازگشایی رایگان هوش مصنوعی",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "لطفاً نام و شماره تماسی را وارد کنید که با آن در برنامه همراه تک۱ ثبت‌نام کرده‌اید.",
                                style = MaterialTheme.typography.bodySmall,
                                color = accent.primary,
                                fontWeight = FontWeight.Medium
                            )

                            FormOutlinedInput(
                                value = unlockName,
                                onValueChange = { unlockName = it },
                                label = "نام و نام خانوادگی",
                                testTag = "unlock_name_input"
                            )

                            FormOutlinedInput(
                                value = unlockPhone,
                                onValueChange = { unlockPhone = it },
                                label = "شماره تماس ثبت‌نام‌شده",
                                testTag = "unlock_phone_input"
                            )

                            if (unlockError != null) {
                                Text(
                                    text = unlockError!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DangerRed
                                )
                            }

                            Button(
                                onClick = {
                                    if (unlockName.isBlank() || unlockPhone.isBlank()) {
                                        unlockError = "لطفاً هر دو فیلد را پر کنید."
                                    } else {
                                        unlockError = null
                                        val subject = Uri.encode("درخواست بازگشایی رایگان هوش مصنوعی همراه تک۱")
                                        val body = Uri.encode(
                                            "سلام، درخواست بازگشایی رایگان هوش مصنوعی در برنامه همراه تک۱ را دارم.\n\n" +
                                                "نام کاربر: $unlockName\n" +
                                                "شماره تماس ثبت‌نام‌شده: $unlockPhone\n\n" +
                                                "لطفاً درخواست من را بررسی کنید."
                                        )
                                        val intent = Intent(Intent.ACTION_SENDTO).apply {
                                            data = Uri.parse("mailto:twshdhndganbazytk@gmail.com?subject=$subject&body=$body")
                                        }
                                        try {
                                            context.startActivity(intent)
                                        } catch (e: Exception) {
                                            unlockError = "برنامه ایمیلی روی دستگاه یافت نشد."
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accent.primary,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("unlock_submit_button")
                            ) {
                                Text("ارسال درخواست", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SupportTabButton(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isSelected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) accentColor.copy(alpha = 0.18f) else DarkSurfaceElevated,
        border = BorderStroke(1.dp, if (isSelected) accentColor else DarkDivider),
        modifier = modifier.height(64.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) accentColor else TextSecondary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isSelected) TextPrimary else TextSecondary,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1
            )
        }
    }
}

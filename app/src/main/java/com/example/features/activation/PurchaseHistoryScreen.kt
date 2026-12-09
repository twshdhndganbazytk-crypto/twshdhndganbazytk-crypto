package com.example.features.activation

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.domain.activation.Tak1VerifiedPurchaseReceipt
import com.example.ui.theme.DangerRed
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.Tak1LuxuryColors

@Composable
fun PurchaseHistoryScreen(
    receipts: List<Tak1VerifiedPurchaseReceipt>,
    isRestoring: Boolean = false,
    statusMessage: String? = null,
    isStatusError: Boolean = false,
    usePersianDigits: Boolean = true,
    onOpenReceipt: (Tak1VerifiedPurchaseReceipt) -> Unit,
    onRestoreFromMyket: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    BackHandler(onBack = onBack)

    var pendingSafReceipt by remember { mutableStateOf<Tak1VerifiedPurchaseReceipt?>(null) }
    var localNotice by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    val safLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        val rec = pendingSafReceipt ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            val ok = Tak1ReceiptImageRenderer.writeReceiptToSafUri(context, uri, rec, usePersianDigits)
            localNotice = if (ok) {
                "تصویر رسید با موفقیت ذخیره شد ✓" to false
            } else {
                "ذخیره تصویر رسید ناموفق بود." to true
            }
        }
        pendingSafReceipt = null
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Tak1LuxuryColors.DeepObsidian,
                            Color(0xFF0E1018),
                            Tak1LuxuryColors.DeepObsidian
                        )
                    )
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("purchase_history_screen"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ReceiptLong,
                        contentDescription = null,
                        tint = Tak1LuxuryColors.GoldPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "سوابق خرید",
                        style = MaterialTheme.typography.titleMedium,
                        color = Tak1LuxuryColors.SilverPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("purchase_history_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "بازگشت",
                        tint = Tak1LuxuryColors.SilverPrimary
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .weight(1f)
                    .testTag("purchase_history_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    OutlinedButton(
                        onClick = onRestoreFromMyket,
                        enabled = !isRestoring,
                        border = BorderStroke(1.dp, Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("history_restore_purchases_button")
                    ) {
                        if (isRestoring) {
                            CircularProgressIndicator(
                                color = Tak1LuxuryColors.GoldBright,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                tint = Tak1LuxuryColors.GoldBright,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isRestoring) "در حال استعلام از مایکت..." else "بازیابی خریدهای قبلی از مایکت",
                            color = Tak1LuxuryColors.GoldBright,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                val noticeToDisplay = localNotice ?: statusMessage?.let { it to isStatusError }
                if (noticeToDisplay != null) {
                    val (msg, err) = noticeToDisplay
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (err) DangerRed.copy(alpha = 0.15f) else SuccessGreen.copy(alpha = 0.15f),
                            border = BorderStroke(
                                1.dp,
                                if (err) DangerRed.copy(alpha = 0.45f) else SuccessGreen.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (err) DangerRed else SuccessGreen,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                if (receipts.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = Tak1LuxuryColors.ObsidianCard,
                            border = BorderStroke(1.dp, Tak1LuxuryColors.HairlineBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("purchase_history_empty_state")
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ReceiptLong,
                                    contentDescription = null,
                                    tint = Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.75f),
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = "هنوز خرید تأییدشده‌ای ثبت نشده است.",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Tak1LuxuryColors.SilverPrimary,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "اگر قبلاً نسخه دائمی همراه تک۱ را در مایکت خریداری کرده‌اید، از دکمه «بازیابی خریدهای قبلی از مایکت» استفاده کنید.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Tak1LuxuryColors.SilverMuted,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(receipts, key = { it.uniquePurchaseKey }) { itemReceipt ->
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = Tak1LuxuryColors.ObsidianCard,
                            border = BorderStroke(1.dp, Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("purchase_history_item_${itemReceipt.uniquePurchaseKey}")
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Verified,
                                            contentDescription = null,
                                            tint = Tak1LuxuryColors.GoldBright,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column {
                                            Text(
                                                text = itemReceipt.productName,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = Tak1LuxuryColors.SilverPrimary,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${itemReceipt.purchaseTypeLabel} • ${itemReceipt.storeName}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Tak1LuxuryColors.SilverMuted
                                            )
                                        }
                                    }

                                    itemReceipt.amountWithCurrencyDisplay?.let { price ->
                                        Text(
                                            text = price,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = Tak1LuxuryColors.GoldBright,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                HorizontalDivider(color = Tak1LuxuryColors.HairlineBorder, thickness = 0.8.dp)

                                itemReceipt.formattedJalaliDateTimePersian(usePersianDigits)?.let { dt ->
                                    HistoryMetaLine("تاریخ و ساعت", dt)
                                }
                                HistoryMetaLine("شناسه رسید تک۱", itemReceipt.effectiveInternalReceiptId)
                                itemReceipt.orderId?.takeIf { it.isNotBlank() }?.let { ord ->
                                    HistoryMetaLine("شماره سفارش مایکت", ord)
                                }
                                itemReceipt.purchaseToken?.takeIf { it.isNotBlank() }?.let { token ->
                                    HistoryMetaLine("شناسه تراکنش مایکت", token)
                                }
                                HistoryMetaLine("وضعیت پرداخت", itemReceipt.statusLabel)
                                HistoryMetaLine("وضعیت دسترسی", itemReceipt.accessStatusLabel)

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { onOpenReceipt(itemReceipt) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Tak1LuxuryColors.GoldPrimary,
                                            contentColor = Tak1LuxuryColors.DeepObsidian
                                        ),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("history_open_receipt_button")
                                    ) {
                                        Text("مشاهده رسید", fontWeight = FontWeight.Bold, maxLines = 1)
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            when (val res = Tak1ReceiptImageRenderer.saveReceiptToMediaStore(context, itemReceipt, usePersianDigits)) {
                                                is ReceiptSaveOutcome.SavedToGallery -> {
                                                    localNotice = "رسید در گالری ذخیره شد ✓" to false
                                                }
                                                is ReceiptSaveOutcome.RequiresSafDestination -> {
                                                    pendingSafReceipt = itemReceipt
                                                    safLauncher.launch(res.suggestedFileName)
                                                }
                                                is ReceiptSaveOutcome.Failed -> {
                                                    localNotice = res.reason to true
                                                }
                                            }
                                        },
                                        border = BorderStroke(1.dp, Tak1LuxuryColors.HairlineBorder),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("history_save_receipt_button")
                                    ) {
                                        Icon(
                                            Icons.Filled.Download,
                                            contentDescription = "ذخیره رسید",
                                            tint = Tak1LuxuryColors.SilverPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            runCatching {
                                                val intent = Tak1ReceiptImageRenderer.prepareShareReceiptIntent(context, itemReceipt, usePersianDigits)
                                                context.startActivity(Intent.createChooser(intent, "اشتراک‌گذاری رسید"))
                                            }.onFailure {
                                                localNotice = "امکان اشتراک‌گذاری رسید فراهم نشد." to true
                                            }
                                        },
                                        border = BorderStroke(1.dp, Tak1LuxuryColors.HairlineBorder),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("history_share_receipt_button")
                                    ) {
                                        Icon(
                                            Icons.Filled.Share,
                                            contentDescription = "اشتراک‌گذاری رسید",
                                            tint = Tak1LuxuryColors.SilverPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryMetaLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = Tak1LuxuryColors.SilverMuted
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = Tak1LuxuryColors.SilverPrimary,
            fontWeight = FontWeight.Medium
        )
    }
}

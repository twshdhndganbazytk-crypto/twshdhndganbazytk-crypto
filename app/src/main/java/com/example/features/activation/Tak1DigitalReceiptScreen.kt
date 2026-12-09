package com.example.features.activation

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.activation.Tak1VerifiedPurchaseReceipt
import com.example.ui.theme.DangerRed
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.Tak1LuxuryColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI

@Composable
fun Tak1DigitalReceiptScreen(
    receipt: Tak1VerifiedPurchaseReceipt?,
    usePersianDigits: Boolean = true,
    onBack: () -> Unit,
    onReturnToApp: () -> Unit = onBack
) {
    val context = LocalContext.current
    BackHandler(onBack = onBack)

    var actionFeedback by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    val safCreateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { targetUri ->
        val activeReceipt = receipt ?: return@rememberLauncherForActivityResult
        if (targetUri != null) {
            val ok = Tak1ReceiptImageRenderer.writeReceiptToSafUri(context, targetUri, activeReceipt, usePersianDigits)
            actionFeedback = if (ok) {
                "تصویر رسید با موفقیت ذخیره شد ✓" to false
            } else {
                "ذخیره تصویر رسید ناموفق بود." to true
            }
        }
    }

    val animationsEnabled = remember(context) {
        val scale = runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
        }.getOrDefault(1f)
        scale > 0f
    }

    // 10-stage finite sequenced Compose animations (energy-efficient; respects reduced motion)
    val screenFade = remember { Animatable(if (animationsEnabled) 0f else 1f) }
    val centerGlowAlpha = remember { Animatable(if (animationsEnabled) 0f else 1f) }
    val ringSweepProgress = remember { Animatable(if (animationsEnabled) 0f else 1f) }
    val checkPathProgress = remember { Animatable(if (animationsEnabled) 0f else 1f) }
    val particlesAlpha = remember { Animatable(if (animationsEnabled) 0f else 1f) }
    val shimmerPulse = remember { Animatable(0f) }

    var showTitleAndSubtitle by remember { mutableStateOf(!animationsEnabled) }
    var showCardContainer by remember { mutableStateOf(!animationsEnabled) }
    var visibleRowCount by remember { mutableIntStateOf(if (animationsEnabled) 0 else 64) }
    var showSealStamp by remember { mutableStateOf(!animationsEnabled) }
    var showActionButtons by remember { mutableStateOf(!animationsEnabled) }

    val rows = remember(receipt, usePersianDigits) {
        if (receipt == null) emptyList() else Tak1ReceiptDisplayRows.buildRows(receipt, usePersianDigits)
    }

    LaunchedEffect(receipt?.uniquePurchaseKey, animationsEnabled) {
        if (!animationsEnabled) {
            screenFade.snapTo(1f)
            centerGlowAlpha.snapTo(1f)
            ringSweepProgress.snapTo(1f)
            checkPathProgress.snapTo(1f)
            particlesAlpha.snapTo(1f)
            showTitleAndSubtitle = true
            showCardContainer = true
            visibleRowCount = rows.size
            showSealStamp = true
            showActionButtons = true
            return@LaunchedEffect
        }

        // 1. Dark-screen fade-in
        screenFade.animateTo(1f, animationSpec = tween(240, easing = FastOutSlowInEasing))
        // 2. Golden light appears in center
        centerGlowAlpha.animateTo(1f, animationSpec = tween(220, easing = FastOutSlowInEasing))
        // 3. Glowing circular gold success ring forms
        ringSweepProgress.animateTo(1f, animationSpec = tween(280, easing = FastOutSlowInEasing))
        // 4. Green checkmark draws into view
        checkPathProgress.animateTo(1f, animationSpec = tween(300, easing = FastOutSlowInEasing))
        // 5. Fine golden particles appear around the success symbol + gentle finite settle pulse
        particlesAlpha.animateTo(1f, animationSpec = tween(200))
        launch {
            shimmerPulse.animateTo(
                targetValue = (2 * PI).toFloat(),
                animationSpec = tween(durationMillis = 1600, easing = LinearEasing)
            )
        }
        // 6. Success title & subtitle slide/fade into view
        showTitleAndSubtitle = true
        delay(90)
        // 7. Receipt card smoothly rises from bottom
        showCardContainer = true
        delay(90)
        // 8. Receipt information rows appear sequentially
        for (i in 1..rows.size) {
            delay(40)
            visibleRowCount = i
        }
        delay(70)
        // 9. Golden permanent-purchase confirmation seal appears
        showSealStamp = true
        delay(70)
        // 10. Final action buttons animate into view
        showActionButtons = true
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Tak1LuxuryColors.DeepObsidian,
                            Color(0xFF0E111A),
                            Tak1LuxuryColors.DeepObsidian
                        )
                    )
                )
                .alpha(screenFade.value)
        ) {
            // Subtle background sweeping gold ribbons (static GPU-friendly Canvas)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = Stroke(width = 2.dp.toPx())
                drawArc(
                    brush = Brush.linearGradient(
                        listOf(Color.Transparent, Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.25f), Color.Transparent)
                    ),
                    startAngle = 195f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(-size.width * 0.2f, -40.dp.toPx()),
                    size = Size(size.width * 1.4f, 180.dp.toPx()),
                    style = stroke
                )
                drawArc(
                    brush = Brush.linearGradient(
                        listOf(Color.Transparent, Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.22f), Color.Transparent)
                    ),
                    startAngle = 15f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(-size.width * 0.2f, size.height - 130.dp.toPx()),
                    size = Size(size.width * 1.4f, 170.dp.toPx()),
                    style = stroke
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .testTag("digital_receipt_screen"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Tak1StudioBrandHeader(
                    onBack = onBack,
                    modifier = Modifier.widthIn(max = 600.dp)
                )

                if (receipt == null) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = Tak1LuxuryColors.ObsidianCard,
                            border = BorderStroke(1.dp, Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.35f))
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "رسید خرید تأییدشده‌ای برای نمایش وجود ندارد.",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Tak1LuxuryColors.SilverPrimary,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "پس از خرید موفق یا بازیابی خرید قبلی از مایکت، رسید دیجیتال اختصاصی همراه تک۱ اینجا نمایش داده می‌شود.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Tak1LuxuryColors.SilverMuted,
                                    textAlign = TextAlign.Center
                                )
                                OutlinedButton(
                                    onClick = onReturnToApp,
                                    border = BorderStroke(1.dp, Tak1LuxuryColors.GoldPrimary),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("بازگشت به برنامه", color = Tak1LuxuryColors.GoldBright)
                                }
                            }
                        }
                    }
                    return@CompositionLocalProvider
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("receipt_scroll_container"),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Tak1SuccessCelebrationHero(
                        centerGlowAlpha = centerGlowAlpha.value,
                        ringSweepProgress = ringSweepProgress.value,
                        checkPathProgress = checkPathProgress.value,
                        particlesAlpha = particlesAlpha.value,
                        shimmerPulse = shimmerPulse.value
                    )

                    AnimatedVisibility(
                        visible = showTitleAndSubtitle,
                        enter = fadeIn(tween(260)) + slideInVertically { it / 3 }
                    ) {
                        Tak1SuccessBannerPill()
                    }

                    AnimatedVisibility(
                        visible = showCardContainer,
                        enter = fadeIn(tween(300)) + slideInVertically { it / 3 }
                    ) {
                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = Tak1LuxuryColors.ObsidianCard,
                            border = BorderStroke(
                                1.25.dp,
                                Brush.linearGradient(
                                    colors = listOf(
                                        Tak1LuxuryColors.GoldBright.copy(alpha = 0.8f),
                                        Tak1LuxuryColors.GoldDeep.copy(alpha = 0.5f),
                                        Tak1LuxuryColors.SilverPrimary.copy(alpha = 0.4f)
                                    )
                                )
                            ),
                            shadowElevation = 12.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("receipt_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                // Receipt Card Top Header: Emblem + Official Receipt Title + Laurel Confirmation Seal
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = Tak1LuxuryColors.DeepObsidian,
                                        border = BorderStroke(1.2.dp, Tak1LuxuryColors.GoldPrimary)
                                    ) {
                                        Image(
                                            painter = painterResource(id = R.drawable.ic_planyar_foreground_1795788398189),
                                            contentDescription = "لوگوی همراه تک۱",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(54.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .testTag("receipt_brand_logo")
                                        )
                                    }

                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 8.dp)
                                    ) {
                                        Text(
                                            text = "رسید دیجیتال خرید دائمی همراه تک۱",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = Tak1LuxuryColors.SilverPrimary,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center
                                        )
                                        Text(
                                            text = "تراکنش تأییدشده مایکت",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Tak1LuxuryColors.GoldBright,
                                            fontWeight = FontWeight.SemiBold,
                                            textAlign = TextAlign.Center
                                        )
                                    }

                                    AnimatedVisibility(
                                        visible = showSealStamp,
                                        enter = scaleIn(
                                            initialScale = 0.72f,
                                            animationSpec = spring(dampingRatio = 0.65f)
                                        ) + fadeIn()
                                    ) {
                                        Tak1GoldenLaurelSeal()
                                    }
                                }

                                // Inner Black-and-Gold Details Table
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = Tak1LuxuryColors.DeepObsidian.copy(alpha = 0.85f),
                                    border = BorderStroke(1.dp, Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.3f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("receipt_rows_card")
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        rows.forEachIndexed { idx, row ->
                                            AnimatedVisibility(
                                                visible = idx < visibleRowCount,
                                                enter = fadeIn(tween(180)) + slideInVertically { it / 2 }
                                            ) {
                                                Column {
                                                    Tak1ReceiptInfoRowItem(row = row)
                                                    if (idx < rows.lastIndex) {
                                                        HorizontalDivider(
                                                            color = Tak1LuxuryColors.HairlineBorder,
                                                            thickness = 0.7.dp
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                HorizontalDivider(
                                    color = Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.25f),
                                    thickness = 1.dp
                                )

                                // Required Bottom Confirmation Footer
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = "از اعتماد شما به همراه تک۱ سپاسگزاریم.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Tak1LuxuryColors.SilverPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = "خرید شما با موفقیت تأیید شد.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Tak1LuxuryColors.GoldBright,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }

                    if (actionFeedback != null) {
                        val (msg, isError) = actionFeedback!!
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isError) DangerRed.copy(alpha = 0.16f) else SuccessGreen.copy(alpha = 0.16f),
                            border = BorderStroke(
                                1.dp,
                                if (isError) DangerRed.copy(alpha = 0.5f) else SuccessGreen.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("receipt_action_feedback")
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isError) DangerRed else SuccessGreen,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }

                    // Stage 10: Bottom 3 Luxury Action Buttons (Return / Save [Gold Centerpiece] / Share)
                    AnimatedVisibility(
                        visible = showActionButtons,
                        enter = fadeIn(tween(240)) + slideInVertically { it / 2 }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, bottom = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onReturnToApp,
                                border = BorderStroke(1.dp, Tak1LuxuryColors.SilverPrimary.copy(alpha = 0.35f)),
                                shape = RoundedCornerShape(24.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("receipt_return_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Home,
                                    contentDescription = null,
                                    tint = Tak1LuxuryColors.SilverPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "بازگشت به برنامه",
                                    color = Tak1LuxuryColors.SilverPrimary,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }

                            Button(
                                onClick = {
                                    when (val saveOutcome = Tak1ReceiptImageRenderer.saveReceiptToMediaStore(context, receipt, usePersianDigits)) {
                                        is ReceiptSaveOutcome.SavedToGallery -> {
                                            actionFeedback = "رسید با موفقیت در گالری ذخیره شد (${saveOutcome.displayPath}) ✓" to false
                                        }
                                        is ReceiptSaveOutcome.RequiresSafDestination -> {
                                            safCreateLauncher.launch(saveOutcome.suggestedFileName)
                                        }
                                        is ReceiptSaveOutcome.Failed -> {
                                            actionFeedback = saveOutcome.reason to true
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Tak1LuxuryColors.GoldPrimary,
                                    contentColor = Tak1LuxuryColors.DeepObsidian
                                ),
                                shape = RoundedCornerShape(24.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier
                                    .weight(1.1f)
                                    .height(50.dp)
                                    .testTag("receipt_save_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "ذخیره رسید",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        val intent = Tak1ReceiptImageRenderer.prepareShareReceiptIntent(context, receipt, usePersianDigits)
                                        context.startActivity(Intent.createChooser(intent, "اشتراک‌گذاری رسید دیجیتال همراه تک۱"))
                                    }.onFailure {
                                        actionFeedback = "امکان اشتراک‌گذاری فایل رسید فراهم نشد." to true
                                    }
                                },
                                border = BorderStroke(1.dp, Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.65f)),
                                shape = RoundedCornerShape(24.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("receipt_share_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = null,
                                    tint = Tak1LuxuryColors.GoldBright,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "اشتراک‌گذاری",
                                    color = Tak1LuxuryColors.GoldBright,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

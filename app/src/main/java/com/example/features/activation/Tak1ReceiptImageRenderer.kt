package com.example.features.activation

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.domain.activation.Tak1VerifiedPurchaseReceipt
import java.io.File
import java.io.FileOutputStream

enum class ReceiptRowIconKind {
    STATUS_CHECK,
    PRODUCT,
    PURCHASE_TYPE,
    AMOUNT,
    CURRENCY,
    STORE,
    DATE,
    TIME,
    PRODUCT_ID,
    RECEIPT_ID,
    ORDER_ID,
    TRANSACTION_ID,
    ACCESS_SHIELD
}

enum class ReceiptValueTone {
    NORMAL,
    GOLD,
    GREEN
}

data class ReceiptDisplayRow(
    val label: String,
    val value: String,
    val iconKind: ReceiptRowIconKind = ReceiptRowIconKind.PRODUCT,
    val valueTone: ReceiptValueTone = ReceiptValueTone.NORMAL
) {
    val isHighlighted: Boolean
        get() = valueTone != ReceiptValueTone.NORMAL
}

object Tak1ReceiptDisplayRows {
    fun buildRows(
        receipt: Tak1VerifiedPurchaseReceipt,
        usePersianDigits: Boolean = true
    ): List<ReceiptDisplayRow> = buildList {
        add(
            ReceiptDisplayRow(
                label = "وضعیت پرداخت:",
                value = receipt.statusLabel.ifBlank { Tak1VerifiedPurchaseReceipt.DEFAULT_STATUS_LABEL },
                iconKind = ReceiptRowIconKind.STATUS_CHECK,
                valueTone = ReceiptValueTone.GREEN
            )
        )
        add(
            ReceiptDisplayRow(
                label = "نام محصول:",
                value = receipt.productName.ifBlank { Tak1VerifiedPurchaseReceipt.DEFAULT_PRODUCT_NAME },
                iconKind = ReceiptRowIconKind.PRODUCT
            )
        )
        add(
            ReceiptDisplayRow(
                label = "نوع خرید:",
                value = receipt.purchaseTypeLabel.ifBlank { Tak1VerifiedPurchaseReceipt.DEFAULT_PURCHASE_TYPE },
                iconKind = ReceiptRowIconKind.PURCHASE_TYPE
            )
        )
        receipt.amountDisplay?.takeIf { it.isNotBlank() }?.let { amount ->
            add(
                ReceiptDisplayRow(
                    label = "مبلغ پرداختی:",
                    value = amount,
                    iconKind = ReceiptRowIconKind.AMOUNT,
                    valueTone = ReceiptValueTone.GOLD
                )
            )
        }
        receipt.currencyDisplay?.takeIf { it.isNotBlank() }?.let { currency ->
            add(
                ReceiptDisplayRow(
                    label = "واحد پول:",
                    value = currency,
                    iconKind = ReceiptRowIconKind.CURRENCY
                )
            )
        }
        add(
            ReceiptDisplayRow(
                label = "فروشگاه پرداخت:",
                value = receipt.storeName.ifBlank { Tak1VerifiedPurchaseReceipt.DEFAULT_STORE_NAME },
                iconKind = ReceiptRowIconKind.STORE
            )
        )
        receipt.formattedJalaliDatePersian(usePersianDigits)?.let { date ->
            add(
                ReceiptDisplayRow(
                    label = "تاریخ خرید:",
                    value = date,
                    iconKind = ReceiptRowIconKind.DATE
                )
            )
        }
        receipt.formattedTimePersian(usePersianDigits)?.let { time ->
            add(
                ReceiptDisplayRow(
                    label = "ساعت خرید:",
                    value = time,
                    iconKind = ReceiptRowIconKind.TIME
                )
            )
        }
        add(
            ReceiptDisplayRow(
                label = "شناسه محصول:",
                value = receipt.productId,
                iconKind = ReceiptRowIconKind.PRODUCT_ID
            )
        )
        add(
            ReceiptDisplayRow(
                label = "شناسه رسید تک۱:",
                value = receipt.effectiveInternalReceiptId,
                iconKind = ReceiptRowIconKind.RECEIPT_ID,
                valueTone = ReceiptValueTone.GOLD
            )
        )
        receipt.orderId?.takeIf { it.isNotBlank() }?.let { order ->
            add(
                ReceiptDisplayRow(
                    label = "شماره سفارش مایکت:",
                    value = order,
                    iconKind = ReceiptRowIconKind.ORDER_ID
                )
            )
        }
        receipt.purchaseToken?.takeIf { it.isNotBlank() }?.let { token ->
            add(
                ReceiptDisplayRow(
                    label = "شناسه تراکنش مایکت:",
                    value = token,
                    iconKind = ReceiptRowIconKind.TRANSACTION_ID
                )
            )
        }
        add(
            ReceiptDisplayRow(
                label = "وضعیت دسترسی:",
                value = receipt.accessStatusLabel.ifBlank { Tak1VerifiedPurchaseReceipt.DEFAULT_ACCESS_STATUS_LABEL },
                iconKind = ReceiptRowIconKind.ACCESS_SHIELD,
                valueTone = ReceiptValueTone.GREEN
            )
        )
    }
}

sealed interface ReceiptSaveOutcome {
    data class SavedToGallery(val uri: Uri, val displayPath: String) : ReceiptSaveOutcome
    data class RequiresSafDestination(val suggestedFileName: String) : ReceiptSaveOutcome
    data class Failed(val reason: String) : ReceiptSaveOutcome
}

object Tak1ReceiptImageRenderer {

    private const val WIDTH_PX = 1080
    private const val HEIGHT_PX = 1680

    fun renderReceiptBitmap(
        context: Context,
        receipt: Tak1VerifiedPurchaseReceipt,
        usePersianDigits: Boolean = true
    ): Bitmap {
        val rows = Tak1ReceiptDisplayRows.buildRows(receipt, usePersianDigits)
        val bitmap = Bitmap.createBitmap(WIDTH_PX, HEIGHT_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val typefaceRegular = runCatching {
            ResourcesCompat.getFont(context, R.font.vazirmatn)
        }.getOrNull() ?: Typeface.SANS_SERIF
        val typefaceBold = Typeface.create(typefaceRegular, Typeface.BOLD)

        // 1. Deep obsidian black background
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, WIDTH_PX.toFloat(), HEIGHT_PX.toFloat(),
                intArrayOf(0xFF06070B.toInt(), 0xFF0E111A.toInt(), 0xFF050609.toInt()),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, WIDTH_PX.toFloat(), HEIGHT_PX.toFloat(), bgPaint)

        // Sweeping golden light accent arcs in background
        val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.argb(65, 217, 174, 86)
        }
        canvas.drawArc(RectF(-180f, -60f, WIDTH_PX + 180f, 290f), 190f, 160f, false, arcPaint)
        canvas.drawArc(RectF(-140f, HEIGHT_PX - 170f, WIDTH_PX + 140f, HEIGHT_PX + 110f), 10f, 160f, false, arcPaint)

        // 2. Studio & App Top Header: "TAK1 Game Studio | همراه تک۱"
        val studioPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF5D88B.toInt()
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC)
            textSize = 42f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("TAK1", 230f, 92f, studioPaint)
        val subStudioPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFD9AE56.toInt()
            typeface = typefaceBold
            textSize = 22f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Game Studio", 230f, 122f, subStudioPaint)

        val vSepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x80D9AE56.toInt()
            strokeWidth = 2f
        }
        canvas.drawLine(395f, 52f, 395f, 132f, vSepPaint)

        val appTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF3F5FA.toInt()
            typeface = typefaceBold
            textSize = 40f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("همراه تک۱", 720f, 92f, appTitlePaint)
        val sloganPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFC5CAD6.toInt()
            typeface = typefaceRegular
            textSize = 23f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("هوش مصنوعی، همیشه همراه شما", 720f, 126f, sloganPaint)

        // 3. Central Glowing Gold Ring + Green Checkmark
        val heroCx = WIDTH_PX / 2f
        val heroCy = 225f
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                heroCx, heroCy, 120f,
                intArrayOf(Color.argb(110, 245, 216, 139), Color.argb(0, 217, 174, 86)),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(heroCx, heroCy, 120f, haloPaint)

        val innerHeroFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0A0C12.toInt() }
        canvas.drawCircle(heroCx, heroCy, 56f, innerHeroFill)

        val heroGoldRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 5f
            shader = LinearGradient(
                heroCx - 60f, heroCy - 60f, heroCx + 60f, heroCy + 60f,
                intArrayOf(0xFFF5D88B.toInt(), 0xFFD9AE56.toInt(), 0xFF8C6924.toInt(), 0xFFF5D88B.toInt()),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(heroCx, heroCy, 58f, heroGoldRing)

        val checkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 10f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = 0xFF49C78A.toInt()
        }
        val checkPath = Path().apply {
            moveTo(heroCx - 24f, heroCy + 4f)
            lineTo(heroCx - 6f, heroCy + 22f)
            lineTo(heroCx + 28f, heroCy - 20f)
        }
        canvas.drawPath(checkPath, checkPaint)

        // 4. Success Banner Pill ("پرداخت با موفقیت انجام شد")
        val bannerRect = RectF(175f, 304f, WIDTH_PX - 175f, 404f)
        val bannerFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF10131C.toInt() }
        val bannerStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = 0xFFD9AE56.toInt()
        }
        canvas.drawRoundRect(bannerRect, 28f, 28f, bannerFill)
        canvas.drawRoundRect(bannerRect, 28f, 28f, bannerStroke)

        val sideLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = 2f
            color = 0x99D9AE56.toInt()
        }
        canvas.drawLine(64f, 349f, 155f, 349f, sideLinePaint)
        canvas.drawLine(64f, 359f, 155f, 359f, sideLinePaint)
        canvas.drawLine(WIDTH_PX - 155f, 349f, WIDTH_PX - 64f, 349f, sideLinePaint)
        canvas.drawLine(WIDTH_PX - 155f, 359f, WIDTH_PX - 64f, 359f, sideLinePaint)

        val successHeadlinePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF3F5FA.toInt()
            typeface = typefaceBold
            textSize = 31f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("پرداخت با موفقیت انجام شد", WIDTH_PX / 2f, 347f, successHeadlinePaint)

        val successSubPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF5D88B.toInt()
            typeface = typefaceBold
            textSize = 22f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("خرید دائمی شما با موفقیت تأیید شد", WIDTH_PX / 2f, 386f, successSubPaint)

        // 5. Rounded Metallic-Gold Receipt Card
        val cardRect = RectF(58f, 430f, WIDTH_PX - 58f, HEIGHT_PX - 58f)
        val cardFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
                intArrayOf(0xFF141722.toInt(), 0xFF0E1018.toInt()),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(cardRect, 42f, 42f, cardFillPaint)

        val goldBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            shader = LinearGradient(
                cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
                intArrayOf(0xFFF5D88B.toInt(), 0xFFD9AE56.toInt(), 0xFF8C6924.toInt(), 0xFFE4E7EE.toInt()),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(cardRect, 42f, 42f, goldBorderPaint)

        // Card Top Header: Left App Emblem | Center Receipt Title | Right Gold Seal
        val logoCenterX = 160f
        val logoCenterY = 515f
        val logoRadius = 46f
        val logoBitmap = runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.ic_planyar_foreground_1795788398189)
        }.getOrNull()
        if (logoBitmap != null) {
            canvas.save()
            val clipPath = Path().apply {
                addCircle(logoCenterX, logoCenterY, logoRadius, Path.Direction.CW)
            }
            canvas.clipPath(clipPath)
            val dst = Rect(
                (logoCenterX - logoRadius).toInt(),
                (logoCenterY - logoRadius).toInt(),
                (logoCenterX + logoRadius).toInt(),
                (logoCenterY + logoRadius).toInt()
            )
            canvas.drawBitmap(logoBitmap, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            canvas.restore()
            logoBitmap.recycle()
        }
        canvas.drawCircle(
            logoCenterX,
            logoCenterY,
            logoRadius + 2f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3f
                color = 0xFFD9AE56.toInt()
            }
        )

        val cardTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE4E7EE.toInt()
            typeface = typefaceBold
            textSize = 27f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("رسید دیجیتال خرید دائمی همراه تک۱", WIDTH_PX / 2f, 505f, cardTitlePaint)

        val cardGoldTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF5D88B.toInt()
            typeface = typefaceBold
            textSize = 22f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("✓  خرید دائمی تأیید شد", WIDTH_PX / 2f, 545f, cardGoldTitlePaint)

        // Seal Pill on Right Side of Header
        val sealBox = RectF(WIDTH_PX - 235f, 476f, WIDTH_PX - 92f, 554f)
        canvas.drawRoundRect(
            sealBox,
            24f,
            24f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(38, 217, 174, 86) }
        )
        canvas.drawRoundRect(
            sealBox,
            24f,
            24f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = 0xFFD9AE56.toInt()
            }
        )
        val sealMiniPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF5D88B.toInt()
            typeface = typefaceBold
            textSize = 20f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("خرید دائمی", sealBox.centerX(), sealBox.centerY() - 4f, sealMiniPaint)
        canvas.drawText("تأیید شد", sealBox.centerX(), sealBox.centerY() + 24f, sealMiniPaint)

        // Inner Table Frame
        val tableTop = 582f
        val tableBottom = 1465f
        val tableRect = RectF(96f, tableTop, WIDTH_PX - 96f, tableBottom)
        canvas.drawRoundRect(
            tableRect,
            24f,
            24f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0E1017.toInt() }
        )
        canvas.drawRoundRect(
            tableRect,
            24f,
            24f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
                color = Color.argb(70, 217, 174, 86)
            }
        )

        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFA9B0C0.toInt()
            typeface = typefaceRegular
            textSize = 23f
            textAlign = Paint.Align.RIGHT
        }
        val valuePaintNormal = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE4E7EE.toInt()
            typeface = typefaceBold
            textSize = 23f
            textAlign = Paint.Align.LEFT
        }
        val valuePaintGold = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF5D88B.toInt()
            typeface = typefaceBold
            textSize = 24f
            textAlign = Paint.Align.LEFT
        }
        val valuePaintGreen = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF49C78A.toInt()
            typeface = typefaceBold
            textSize = 24f
            textAlign = Paint.Align.LEFT
        }
        val rowSepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(30, 228, 231, 238)
            strokeWidth = 1.2f
        }

        val availableHeight = tableBottom - tableTop - 32f
        val rowStep = (availableHeight / rows.size.coerceAtLeast(1)).coerceAtMost(74f)
        var cursorY = tableTop + 48f
        rows.forEachIndexed { index, row ->
            canvas.drawText(row.label, WIDTH_PX - 126f, cursorY, labelPaint)
            val valPaint = when (row.valueTone) {
                ReceiptValueTone.GOLD -> valuePaintGold
                ReceiptValueTone.GREEN -> valuePaintGreen
                ReceiptValueTone.NORMAL -> valuePaintNormal
            }
            val displayVal = ellipsizeToWidth(row.value, valPaint, WIDTH_PX - 520f)
            canvas.drawText(displayVal, 126f, cursorY, valPaint)
            if (index < rows.lastIndex) {
                val sepY = cursorY + (rowStep * 0.36f)
                canvas.drawLine(126f, sepY, WIDTH_PX - 126f, sepY, rowSepPaint)
            }
            cursorY += rowStep
        }

        // 6. Footer Thank-you & Confirmation
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = 2f
            shader = LinearGradient(
                110f, 0f, WIDTH_PX - 110f, 0f,
                intArrayOf(0x00D9AE56, 0xFFD9AE56.toInt(), 0x00D9AE56),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawLine(110f, 1498f, WIDTH_PX - 110f, 1498f, dividerPaint)

        val footerPaint1 = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE4E7EE.toInt()
            typeface = typefaceBold
            textSize = 26f
            textAlign = Paint.Align.CENTER
        }
        val footerPaint2 = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF5D88B.toInt()
            typeface = typefaceRegular
            textSize = 22f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("از اعتماد شما به همراه تک۱ سپاسگزاریم.", WIDTH_PX / 2f, 1548f, footerPaint1)
        canvas.drawText("خرید شما با موفقیت تأیید شد.", WIDTH_PX / 2f, 1588f, footerPaint2)

        return bitmap
    }

    private fun ellipsizeToWidth(text: String, paint: TextPaint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 4 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }

    fun buildSuggestedFileName(receipt: Tak1VerifiedPurchaseReceipt): String {
        val cleanKey = receipt.effectiveInternalReceiptId.replace(Regex("[^A-Za-z0-9_-]"), "").take(20)
            .ifBlank { System.currentTimeMillis().toString() }
        return "TAK1-Permanent-Purchase-Receipt-$cleanKey.png"
    }

    fun saveReceiptToMediaStore(
        context: Context,
        receipt: Tak1VerifiedPurchaseReceipt,
        usePersianDigits: Boolean = true
    ): ReceiptSaveOutcome {
        val fileName = buildSuggestedFileName(receipt)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return ReceiptSaveOutcome.RequiresSafDestination(fileName)
        }

        val bitmap = renderReceiptBitmap(context, receipt, usePersianDigits)
        return try {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/TAK1")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return ReceiptSaveOutcome.Failed("امکان ایجاد فایل تصویر در گالری وجود ندارد.")

            resolver.openOutputStream(uri)?.use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    return ReceiptSaveOutcome.Failed("ذخیره تصویر PNG رسید با خطا مواجه شد.")
                }
            } ?: return ReceiptSaveOutcome.Failed("امکان نوشتن تصویر رسید در حافظه دستگاه فراهم نشد.")

            val publishValues = ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }
            resolver.update(uri, publishValues, null, null)
            ReceiptSaveOutcome.SavedToGallery(uri, "${Environment.DIRECTORY_PICTURES}/TAK1/$fileName")
        } catch (ex: Throwable) {
            ReceiptSaveOutcome.Failed("ذخیره رسید ناموفق بود: ${ex.localizedMessage ?: "خطای نامشخص"}")
        } finally {
            bitmap.recycle()
        }
    }

    fun writeReceiptToSafUri(
        context: Context,
        uri: Uri,
        receipt: Tak1VerifiedPurchaseReceipt,
        usePersianDigits: Boolean = true
    ): Boolean {
        val bitmap = renderReceiptBitmap(context, receipt, usePersianDigits)
        return try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            } ?: false
        } catch (_: Throwable) {
            false
        } finally {
            bitmap.recycle()
        }
    }

    fun createShareableReceiptPngFile(
        context: Context,
        receipt: Tak1VerifiedPurchaseReceipt,
        usePersianDigits: Boolean = true
    ): File {
        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val file = File(dir, buildSuggestedFileName(receipt))
        val bitmap = renderReceiptBitmap(context, receipt, usePersianDigits)
        try {
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } finally {
            bitmap.recycle()
        }
        return file
    }

    fun prepareShareReceiptIntent(
        context: Context,
        receipt: Tak1VerifiedPurchaseReceipt,
        usePersianDigits: Boolean = true
    ): Intent {
        val pngFile = createShareableReceiptPngFile(context, receipt, usePersianDigits)
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pngFile
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_SUBJECT, "رسید دیجیتال خرید دائمی همراه تک۱")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}

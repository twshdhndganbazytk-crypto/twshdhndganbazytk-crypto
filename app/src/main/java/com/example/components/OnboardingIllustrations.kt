package com.example.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

@Composable
fun OnboardingIllustration(
    pageIndex: Int,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.size(260.dp),
        contentAlignment = Alignment.Center
    ) {
        when (pageIndex) {
            0 -> RabbitTurtleIllustration(accentColor)
            1 -> MindClutterIllustration(accentColor)
            2 -> OrganizedStudyIllustration(accentColor)
            else -> MountainFlagIllustration(accentColor)
        }
    }
}

@Composable
private fun RabbitTurtleIllustration(accentColor: Color) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val barY = h * 0.64f
        val barH = 26f

        // Left track (Rabbit)
        val leftBarX = w * 0.05f
        val leftBarW = w * 0.41f
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(leftBarX, barY),
            size = Size(leftBarW, barH),
            cornerRadius = CornerRadius(14f, 14f)
        )
        drawRoundRect(
            color = accentColor,
            topLeft = Offset(leftBarX + 4f, barY + 4f),
            size = Size(leftBarW * 0.86f, barH - 8f),
            cornerRadius = CornerRadius(10f, 10f)
        )

        // Pink bushes behind rabbit
        drawCircle(accentColor.copy(alpha = 0.85f), radius = w * 0.045f, center = Offset(w * 0.14f, barY - 6f))
        drawCircle(accentColor.copy(alpha = 0.85f), radius = w * 0.03f, center = Offset(w * 0.19f, barY - 2f))

        // Stylized white rabbit
        val rx = w * 0.29f
        val ry = barY - 22f
        drawOval(
            color = Color.White,
            topLeft = Offset(rx - 28f, ry - 14f),
            size = Size(56f, 32f)
        )
        // Rabbit head
        drawCircle(color = Color.White, radius = 15f, center = Offset(rx + 26f, ry - 16f))
        // Rabbit ears
        drawOval(
            color = accentColor,
            topLeft = Offset(rx + 6f, ry - 48f),
            size = Size(12f, 30f)
        )
        drawOval(
            color = Color.White,
            topLeft = Offset(rx + 14f, ry - 46f),
            size = Size(11f, 28f)
        )
        // Rabbit tail
        drawCircle(color = Color.White, radius = 8f, center = Offset(rx - 30f, ry - 6f))
        // Motion lines & lightning
        drawArc(
            color = accentColor,
            startAngle = 140f,
            sweepAngle = 220f,
            useCenter = false,
            topLeft = Offset(rx - 52f, ry - 40f),
            size = Size(26f, 22f),
            style = Stroke(width = 3f, cap = StrokeCap.Round)
        )

        // Right track (Turtle)
        val rightBarX = w * 0.54f
        val rightBarW = w * 0.41f
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(rightBarX, barY),
            size = Size(rightBarW, barH),
            cornerRadius = CornerRadius(14f, 14f)
        )
        drawRoundRect(
            color = accentColor,
            topLeft = Offset(rightBarX + 4f, barY + 4f),
            size = Size(rightBarW * 0.22f, barH - 8f),
            cornerRadius = CornerRadius(10f, 10f)
        )

        // Pink bushes behind turtle
        drawCircle(accentColor.copy(alpha = 0.85f), radius = w * 0.04f, center = Offset(w * 0.84f, barY - 6f))
        drawCircle(accentColor.copy(alpha = 0.85f), radius = w * 0.025f, center = Offset(w * 0.79f, barY - 2f))

        // Stylized turtle
        val tx = w * 0.67f
        val ty = barY - 10f
        // Shell arc
        drawArc(
            color = accentColor,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(tx - 34f, ty - 34f),
            size = Size(68f, 64f)
        )
        drawArc(
            color = Color(0xFF1A1820),
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(tx - 34f, ty - 34f),
            size = Size(68f, 64f),
            style = Stroke(width = 3f)
        )
        // Turtle head & legs
        drawCircle(color = Color.White, radius = 12f, center = Offset(tx + 40f, ty - 16f))
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(tx - 24f, ty - 2f),
            size = Size(14f, 14f),
            cornerRadius = CornerRadius(6f, 6f)
        )
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(tx + 12f, ty - 2f),
            size = Size(14f, 14f),
            cornerRadius = CornerRadius(6f, 6f)
        )
    }
}

@Composable
private fun MindClutterIllustration(accentColor: Color) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.48f

        // Shoulders
        val shoulderPath = Path().apply {
            moveTo(cx - w * 0.22f, h * 0.88f)
            quadraticTo(cx, h * 0.70f, cx + w * 0.26f, h * 0.88f)
            close()
        }
        drawPath(shoulderPath, color = Color(0xFF0B0A0E))

        // Neck & Head profile
        drawRect(
            color = Color.White,
            topLeft = Offset(cx - 18f, cy + 32f),
            size = Size(34f, 44f)
        )
        drawCircle(
            color = Color.White,
            radius = w * 0.16f,
            center = Offset(cx - 4f, cy + 6f)
        )

        // Pink hair
        val hairPath = Path().apply {
            moveTo(cx - w * 0.19f, cy - 10f)
            cubicTo(cx - w * 0.18f, cy - 82f, cx + w * 0.20f, cy - 86f, cx + w * 0.22f, cy - 16f)
            cubicTo(cx + w * 0.24f, cy + 28f, cx + w * 0.12f, cy + 48f, cx + 8f, cy + 44f)
            quadraticTo(cx + 22f, cy - 4f, cx - w * 0.19f, cy - 10f)
            close()
        }
        drawPath(hairPath, color = accentColor)

        // Tangled black mind scribble
        val scribbleCenter = Offset(cx + 24f, cy - 34f)
        for (i in 0 until 7) {
            drawCircle(
                color = Color(0xFF141218),
                radius = 14f + (i % 3) * 6f,
                center = Offset(scribbleCenter.x + (i - 3) * 3f, scribbleCenter.y + ((i % 2) - 0.5f) * 6f),
                style = Stroke(width = 3f)
            )
        }

        // Tear drop
        drawOval(
            color = accentColor,
            topLeft = Offset(cx - 24f, cy + 10f),
            size = Size(12f, 18f)
        )

        // Stress squiggles
        for (i in 0..3) {
            val sx = cx - 44f + i * 28f
            drawLine(
                color = accentColor,
                start = Offset(sx, cy - 82f),
                end = Offset(sx + 6f, cy - 98f),
                strokeWidth = 3f,
                cap = StrokeCap.Round
            )
        }
        drawArc(
            color = accentColor,
            startAngle = -60f,
            sweepAngle = 220f,
            useCenter = false,
            topLeft = Offset(cx + w * 0.20f, cy - 75f),
            size = Size(34f, 44f),
            style = Stroke(width = 3f, cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun OrganizedStudyIllustration(accentColor: Color) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Pink screen / open binder on left
        val leftBook = Path().apply {
            moveTo(w * 0.10f, h * 0.30f)
            lineTo(w * 0.32f, h * 0.25f)
            lineTo(w * 0.32f, h * 0.62f)
            lineTo(w * 0.10f, h * 0.58f)
            close()
        }
        drawPath(leftBook, color = accentColor)

        // White open page right of pink cover
        val rightPage = Path().apply {
            moveTo(w * 0.32f, h * 0.25f)
            lineTo(w * 0.56f, h * 0.18f)
            lineTo(w * 0.52f, h * 0.56f)
            lineTo(w * 0.32f, h * 0.62f)
            close()
        }
        drawPath(rightPage, color = Color.White)

        // Lines on white page
        for (i in 0..3) {
            val y = h * (0.28f + i * 0.06f)
            drawLine(
                color = accentColor,
                start = Offset(w * 0.37f, y),
                end = Offset(w * 0.47f, y - 6f),
                strokeWidth = 3f,
                cap = StrokeCap.Round
            )
        }

        // Person torso (white sweater)
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(w * 0.40f, h * 0.46f),
            size = Size(w * 0.42f, h * 0.28f),
            cornerRadius = CornerRadius(42f, 42f)
        )
        // Dark pants/lower body
        drawRoundRect(
            color = Color(0xFF0A090D),
            topLeft = Offset(w * 0.42f, h * 0.68f),
            size = Size(w * 0.42f, h * 0.16f),
            cornerRadius = CornerRadius(24f, 24f)
        )
        // Person head
        drawCircle(
            color = Color.White,
            radius = 22f,
            center = Offset(w * 0.63f, h * 0.34f)
        )
        // Glasses
        drawCircle(
            color = accentColor,
            radius = 6f,
            center = Offset(w * 0.59f, h * 0.34f),
            style = Stroke(width = 2.5f)
        )
        // Curly flourish
        drawArc(
            color = accentColor,
            startAngle = 190f,
            sweepAngle = 200f,
            useCenter = false,
            topLeft = Offset(w * 0.42f, h * 0.14f),
            size = Size(44f, 64f),
            style = Stroke(width = 3.5f, cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun MountainFlagIllustration(accentColor: Color) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Mountain base
        val mountain = Path().apply {
            moveTo(w * 0.08f, h * 0.86f)
            lineTo(w * 0.30f, h * 0.64f)
            lineTo(w * 0.42f, h * 0.54f)
            lineTo(w * 0.58f, h * 0.54f)
            lineTo(w * 0.88f, h * 0.86f)
            close()
        }
        drawPath(mountain, color = Color.White)

        // Pink summit cap
        val cap = Path().apply {
            moveTo(w * 0.34f, h * 0.62f)
            lineTo(w * 0.46f, h * 0.52f)
            lineTo(w * 0.56f, h * 0.52f)
            lineTo(w * 0.68f, h * 0.64f)
            quadraticTo(w * 0.50f, h * 0.68f, w * 0.34f, h * 0.62f)
            close()
        }
        drawPath(cap, color = accentColor)

        // Flag pole
        drawLine(
            color = Color(0xFF423E4B),
            start = Offset(w * 0.55f, h * 0.54f),
            end = Offset(w * 0.55f, h * 0.14f),
            strokeWidth = 4f
        )
        // White waving flag
        val flag = Path().apply {
            moveTo(w * 0.55f, h * 0.16f)
            quadraticTo(w * 0.72f, h * 0.10f, w * 0.86f, h * 0.18f)
            lineTo(w * 0.80f, h * 0.34f)
            quadraticTo(w * 0.68f, h * 0.28f, w * 0.55f, h * 0.34f)
            close()
        }
        drawPath(flag, color = Color.White)

        // Hiker legs
        drawLine(
            color = Color(0xFF0B0A0E),
            start = Offset(w * 0.46f, h * 0.42f),
            end = Offset(w * 0.39f, h * 0.56f),
            strokeWidth = 14f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color(0xFF0B0A0E),
            start = Offset(w * 0.49f, h * 0.42f),
            end = Offset(w * 0.49f, h * 0.57f),
            strokeWidth = 14f,
            cap = StrokeCap.Round
        )

        // Hiker torso & pink backpack
        drawRoundRect(
            color = accentColor,
            topLeft = Offset(w * 0.38f, h * 0.26f),
            size = Size(w * 0.12f, h * 0.14f),
            cornerRadius = CornerRadius(14f, 14f)
        )
        // Raised victory arm
        drawLine(
            color = Color.White,
            start = Offset(w * 0.42f, h * 0.28f),
            end = Offset(w * 0.41f, h * 0.14f),
            strokeWidth = 9f,
            cap = StrokeCap.Round
        )
        // Head
        drawCircle(color = Color.White, radius = 12f, center = Offset(w * 0.45f, h * 0.22f))
    }
}

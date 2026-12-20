package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.random.Random

private const val CAPTCHA_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789"

fun generateCaptchaCode(length: Int = 6): String = buildString {
    repeat(length) {
        append(CAPTCHA_CHARS[Random.nextInt(CAPTCHA_CHARS.length)])
    }
}

@Composable
fun CaptchaRowBox(
    captchaCode: String,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    // Deterministic decorative noise per generated code
    val noiseSeed = remember(captchaCode) { captchaCode.hashCode() }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color(0xFFFAFDFD),
            border = BorderStroke(1.dp, Color(0xFFD0DFDD)),
            modifier = Modifier
                .width(136.dp)
                .height(48.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .fillMaxHeight()
                ) {
                    val rng = Random(noiseSeed)
                    // Subtle interference dots
                    repeat(28) {
                        val dotColor = if (rng.nextBoolean()) Color(0xFF0E7490).copy(alpha = 0.35f)
                        else Color(0xFF1F2937).copy(alpha = 0.25f)
                        drawCircle(
                            color = dotColor,
                            radius = rng.nextFloat() * 2.2f + 1f,
                            center = Offset(
                                x = rng.nextFloat() * size.width,
                                y = rng.nextFloat() * size.height
                            )
                        )
                    }
                    // Two light diagonal lines
                    repeat(2) {
                        drawLine(
                            color = Color(0xFF0F766E).copy(alpha = 0.24f),
                            start = Offset(0f, rng.nextFloat() * size.height),
                            end = Offset(size.width, rng.nextFloat() * size.height),
                            strokeWidth = 2f
                        )
                    }

                    val stepX = size.width / (captchaCode.length + 1)
                    captchaCode.forEachIndexed { idx, ch ->
                        val layout = textMeasurer.measure(
                            text = ch.toString(),
                            style = TextStyle(
                                color = if (idx % 2 == 0) Color(0xFF111827) else Color(0xFF0B4F4A),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        )
                        val cx = stepX * (idx + 0.8f)
                        val cy = size.height / 2f + (rng.nextFloat() - 0.5f) * 10f
                        val angle = (rng.nextFloat() - 0.5f) * 24f
                        rotate(degrees = angle, pivot = Offset(cx, cy)) {
                            drawText(
                                textLayoutResult = layout,
                                topLeft = Offset(
                                    x = cx - layout.size.width / 2f,
                                    y = cy - layout.size.height / 2f
                                )
                            )
                        }
                    }
                }
            }
        }

        IconButton(
            onClick = onRefresh,
            modifier = Modifier.testTag("refresh_captcha_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = "Refresh captcha",
                tint = Color(0xFF0284C7)
            )
        }
    }
}

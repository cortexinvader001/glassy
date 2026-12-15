package com.glass.launcher.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glass.launcher.data.GlassWallpaper
import kotlin.math.roundToInt

val LocalGlassWallpaper = compositionLocalOf<GlassWallpaper?> { null }
val LocalRootSize = compositionLocalOf { IntSize.Zero }

val SoftShadow = Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 1f), 6f)

/**
 * Frosted "liquid glass" surface. It draws a pre-blurred copy of the wallpaper aligned to the
 * screen behind itself (so it really looks like frosted glass over the wallpaper), then adds a
 * light gradient tint, a specular edge and a soft shadow.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    strength: Float = 1f,
    elevation: Dp = 16.dp,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    val wallpaper = LocalGlassWallpaper.current
    val rootSize = LocalRootSize.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    val borderBrush = remember {
        Brush.linearGradient(listOf(Color.White.copy(0.65f), Color.White.copy(0.06f), Color.White.copy(0.30f)))
    }
    val vibrance = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.5f) }) }

    Box(
        modifier = modifier
            .onGloballyPositioned { origin = it.positionInRoot() }
            .then(
                if (elevation > 0.dp) Modifier.shadow(elevation, shape, clip = false, ambientColor = Color.Black.copy(0.30f), spotColor = Color.Black.copy(0.30f))
                else Modifier,
            )
            .clip(shape)
            .drawBehind {
                if (wallpaper != null && rootSize.width > 0 && rootSize.height > 0) {
                    val rw = rootSize.width.toFloat()
                    val rh = rootSize.height.toFloat()
                    val cw: Float
                    val ch: Float
                    if (rw / rh > wallpaper.aspect) {
                        cw = rw; ch = rw / wallpaper.aspect
                    } else {
                        ch = rh; cw = rh * wallpaper.aspect
                    }
                    translate(left = -origin.x + (rw - cw) / 2f, top = -origin.y + (rh - ch) / 2f) {
                        drawImage(
                            image = wallpaper.blurred,
                            dstSize = IntSize(cw.roundToInt(), ch.roundToInt()),
                            colorFilter = vibrance,
                            filterQuality = FilterQuality.High,
                        )
                    }
                    drawRect(Color.Black.copy(alpha = 0.10f * strength))
                } else {
                    // No wallpaper access: fall back to a darker translucent tint for contrast.
                    drawRect(Color.Black.copy(alpha = 0.22f * strength))
                }
                drawRect(Brush.verticalGradient(listOf(Color.White.copy(0.26f * strength), Color.White.copy(0.08f * strength))))
            }
            .border(0.9.dp, borderBrush, shape),
        contentAlignment = contentAlignment,
        content = content,
    )
}

/** Miniature "small caps" typography: lowercase letters become smaller capitals (ᴠɪᴘ-style). */
@Composable
fun MiniText(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 11.sp,
    color: Color = Color.White,
    weight: FontWeight = FontWeight.Medium,
    letterSpacing: TextUnit = 0.8.sp,
) {
    val annotated = remember(text, size) {
        buildAnnotatedString {
            text.forEach { ch ->
                if (ch.isLowerCase()) {
                    withStyle(SpanStyle(fontSize = size * 0.8f)) { append(ch.uppercaseChar()) }
                } else {
                    append(ch)
                }
            }
        }
    }
    Text(
        text = annotated,
        modifier = modifier,
        color = color,
        fontSize = size,
        fontWeight = weight,
        letterSpacing = letterSpacing,
        maxLines = 1,
        style = TextStyle(shadow = SoftShadow),
    )
}

@Composable
fun GlassText(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 14.sp,
    color: Color = Color.White,
    weight: FontWeight = FontWeight.Normal,
    maxLines: Int = 1,
) {
    Text(
        text = text,
        modifier = modifier,
        color = color,
        fontSize = size,
        fontWeight = weight,
        maxLines = maxLines,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        style = TextStyle(shadow = SoftShadow),
    )
}

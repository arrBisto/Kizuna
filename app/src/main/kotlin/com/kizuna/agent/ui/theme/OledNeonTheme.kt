package com.kizuna.agent.ui.theme

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.kizuna.agent.state.NeonAccentPreset

val OledPureBlack = Color(0xFF000000)
val OledGlassFill = Color(0x9E0B111A)
val OledGlassFillElevated = Color(0xBD0E1622)
val OledTextPrimary = Color(0xFFF5F9FC)
val OledTextSecondary = Color(0xFFA9B9C8)
val OledDangerRed = Color(0xFFFF3B30)
val OledSuccessGreen = Color(0xFF2EE67D)

// Signature KIZUNA palette hints for multi-tinted HD frosted tabs
val NeonEmerald = Color(0xFF00FF9D)
val NeonCyan = Color(0xFF00F0FF)
val NeonMagenta = Color(0xFFFF2BD6)
val NeonViolet = Color(0xFFA855F7)
val NeonAmber = Color(0xFFFFB800)
val NeonBlue = Color(0xFF3B82F6)
val NeonCrimson = Color(0xFFFF3860)
val NeonTeal = Color(0xFF14F1D9)
val NeonLime = Color(0xFF7BFF00)
val NeonSky = Color(0xFF38BDF8)
val NeonOrange = Color(0xFFFF6E2E)
val NeonGold = Color(0xFFFFD166)
val NeonRose = Color(0xFFFF4D94)
val NeonIndigo = Color(0xFF7C83FF)

val KizunaDisplayFont = FontFamily(
    Font(R.font.orbitron, FontWeight.Normal),
    Font(R.font.orbitron, FontWeight.Medium),
    Font(R.font.orbitron, FontWeight.SemiBold),
    Font(R.font.orbitron, FontWeight.Bold)
)

val KizunaBodyFont = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Normal),
    Font(R.font.space_grotesk, FontWeight.Medium),
    Font(R.font.space_grotesk, FontWeight.SemiBold),
    Font(R.font.space_grotesk, FontWeight.Bold)
)

val KizunaMonoFont = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.Bold)
)

data class KizunaAccentColors(
    val label: String,
    val primary: Color,
    val secondary: Color
)

data class KizunaVisualConfig(
    val glassOpacity: Float = 0.62f,
    val glowIntensity: Float = 0.72f,
    val auroraIntensity: Float = 0.24f,
    val showGrid: Boolean = true,
    val compactChat: Boolean = false
)

val LocalKizunaAccent = staticCompositionLocalOf {
    KizunaAccentColors(
        NeonAccentPreset.CYBER_CYAN.label,
        NeonAccentPreset.CYBER_CYAN.primary,
        NeonAccentPreset.CYBER_CYAN.secondary
    )
}
val LocalKizunaVisuals = staticCompositionLocalOf { KizunaVisualConfig() }

private val KizunaTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = KizunaDisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        letterSpacing = 4.sp,
        color = OledTextPrimary
    ),
    headlineSmall = TextStyle(
        fontFamily = KizunaDisplayFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        letterSpacing = 1.6.sp,
        color = OledTextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = KizunaBodyFont,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        letterSpacing = 0.3.sp,
        color = OledTextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = KizunaBodyFont,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = OledTextPrimary
    ),
    bodySmall = TextStyle(
        fontFamily = KizunaBodyFont,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = OledTextSecondary
    ),
    labelMedium = TextStyle(
        fontFamily = KizunaMonoFont,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.6.sp,
        color = OledTextPrimary
    ),
    labelSmall = TextStyle(
        fontFamily = KizunaMonoFont,
        fontWeight = FontWeight.Normal,
        fontSize = 10.sp,
        letterSpacing = 0.5.sp,
        color = OledTextSecondary
    )
)

private val KizunaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun KizunaOledNeonTheme(
    accentPreset: NeonAccentPreset,
    customPrimary: Color? = null,
    customSecondary: Color? = null,
    visualConfig: KizunaVisualConfig = KizunaVisualConfig(),
    content: @Composable () -> Unit
) {
    val activePrimary = customPrimary ?: accentPreset.primary
    val activeSecondary = customSecondary ?: accentPreset.secondary
    val activeColors = KizunaAccentColors(
        label = if (customPrimary != null) "Custom" else accentPreset.label,
        primary = activePrimary,
        secondary = activeSecondary
    )
    val scheme = darkColorScheme(
        primary = activePrimary,
        onPrimary = OledPureBlack,
        primaryContainer = activePrimary.copy(alpha = 0.18f),
        onPrimaryContainer = activePrimary,
        secondary = activeSecondary,
        onSecondary = OledPureBlack,
        secondaryContainer = activeSecondary.copy(alpha = 0.18f),
        onSecondaryContainer = activeSecondary,
        background = OledPureBlack,
        onBackground = OledTextPrimary,
        surface = OledPureBlack,
        onSurface = OledTextPrimary,
        surfaceVariant = OledGlassFillElevated,
        onSurfaceVariant = OledTextSecondary,
        outline = activePrimary.copy(alpha = 0.65f),
        outlineVariant = Color(0x2EFFFFFF),
        error = OledDangerRed,
        onError = OledTextPrimary
    )

    CompositionLocalProvider(
        LocalKizunaAccent provides activeColors,
        LocalKizunaVisuals provides visualConfig
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = KizunaTypography,
            shapes = KizunaShapes,
            content = content
        )
    }
}

/**
 * Pure #000000 OLED atmospheric backdrop with multi-color API 31+ RenderEffect-blurred
 * neon auroras and an ultra-faint cyberpunk grid so frosted glass panels visibly pick up glow.
 */
@Composable
fun KizunaOledBackdrop(
    modifier: Modifier = Modifier,
    ambientIntensity: Float = 0.24f,
    showSubtleGrid: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val accent = LocalKizunaAccent.current
    val visuals = LocalKizunaVisuals.current
    val effectiveAmbient = (ambientIntensity * (visuals.auroraIntensity / 0.24f)).coerceIn(0f, 0.55f)
    val effectiveGrid = showSubtleGrid && visuals.showGrid
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(OledPureBlack)
    ) {
        val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Modifier.graphicsLayer {
                renderEffect = RenderEffect.createBlurEffect(
                    150f,
                    150f,
                    Shader.TileMode.CLAMP
                ).asComposeRenderEffect()
            }
        } else {
            Modifier
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(blurModifier)
        ) {
            Box(
                modifier = Modifier
                    .size(300.dp)
                    .align(Alignment.TopEnd)
                    .offset(x = 80.dp, y = (-70).dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                accent.primary.copy(alpha = effectiveAmbient),
                                Color.Transparent
                            )
                        ),
                        shape = CircleShape
                    )
            )
            Box(
                modifier = Modifier
                    .size(320.dp)
                    .align(Alignment.CenterStart)
                    .offset(x = (-120).dp, y = (-20).dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                NeonEmerald.copy(alpha = effectiveAmbient * 0.55f),
                                Color.Transparent
                            )
                        ),
                        shape = CircleShape
                    )
            )
            Box(
                modifier = Modifier
                    .size(320.dp)
                    .align(Alignment.BottomEnd)
                    .offset(x = 60.dp, y = 90.dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                accent.secondary.copy(alpha = effectiveAmbient * 0.85f),
                                Color.Transparent
                            )
                        ),
                        shape = CircleShape
                    )
            )
        }

        if (effectiveGrid) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = 44.dp.toPx()
                val lineColor = accent.primary.copy(alpha = 0.045f)
                var x = 0f
                while (x < size.width) {
                    drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                    x += step
                }
                var y = 0f
                while (y < size.height) {
                    drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    y += step
                }
            }
        }

        content()
    }
}

/**
 * HD frosted-glass OLED card with distinct neon color tint, diagonal specular sheen,
 * beveled top highlight lip, and radiant gradient neon rim border.
 */
@Composable
fun FrostedNeonCard(
    modifier: Modifier = Modifier,
    borderColor: Color = LocalKizunaAccent.current.primary.copy(alpha = 0.72f),
    tintColor: Color = borderColor,
    fillColor: Color = OledGlassFill,
    shape: Shape = RoundedCornerShape(20.dp),
    borderWidth: Dp = 1.25.dp,
    tintStrength: Float = 0.14f,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val visuals = LocalKizunaVisuals.current
    val resolvedFill = if (fillColor == OledGlassFill) {
        fillColor.copy(alpha = visuals.glassOpacity.coerceIn(0.28f, 0.96f))
    } else fillColor
    val glowScale = (visuals.glowIntensity / 0.72f).coerceIn(0.35f, 1.45f)
    val resolvedBorder = borderColor.copy(alpha = (borderColor.alpha * glowScale).coerceIn(0.18f, 1f))
    val clickableMod = if (onClick != null) {
        Modifier.clickable(onClick = onClick)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .clip(shape)
            // Deep frosted glass base
            .background(resolvedFill)
            // Neon color tint diffusing diagonally across the glass
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        tintColor.copy(alpha = (tintStrength * 1.45f * glowScale).coerceAtMost(0.45f)),
                        Color.White.copy(alpha = 0.055f),
                        tintColor.copy(alpha = (tintStrength * 0.45f * glowScale).coerceAtMost(0.22f)),
                        Color.Transparent
                    ),
                    start = Offset.Zero,
                    end = Offset(700f, 520f)
                )
            )
            // Subtle inner glass reflection & beveled top lip
            .drawBehind {
                drawLine(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.28f),
                            tintColor.copy(alpha = 0.55f),
                            Color.Transparent
                        )
                    ),
                    start = Offset(size.width * 0.08f, 1.5f),
                    end = Offset(size.width * 0.92f, 1.5f),
                    strokeWidth = 2f
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            tintColor.copy(alpha = tintStrength * 1.35f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.18f, size.height * 0.12f),
                        radius = size.maxDimension * 0.72f
                    ),
                    radius = size.maxDimension * 0.72f,
                    center = Offset(size.width * 0.18f, size.height * 0.12f)
                )
            }
            .border(
                border = BorderStroke(
                    width = borderWidth,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            resolvedBorder.copy(alpha = (resolvedBorder.alpha + 0.18f).coerceAtMost(1f)),
                            Color.White.copy(alpha = 0.24f),
                            resolvedBorder.copy(alpha = resolvedBorder.alpha * 0.52f),
                            resolvedBorder.copy(alpha = resolvedBorder.alpha * 0.92f)
                        ),
                        start = Offset.Zero,
                        end = Offset(600f, 450f)
                    )
                ),
                shape = shape
            )
            .then(clickableMod),
        content = content
    )
}

/**
 * Shared top navigation bar for all secondary screens with top-left Home button.
 */
@Composable
fun KizunaTopBar(
    title: String,
    onHomeClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailingActions: @Composable RowScope.() -> Unit = {}
) {
    val accent = LocalKizunaAccent.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding(),
        color = OledPureBlack.copy(alpha = 0.68f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .padding(horizontal = 10.dp)
        ) {
            IconButton(
                onClick = onHomeClick,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .minimumInteractiveComponentSize()
                    .testTag("top_bar_home_button")
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(accent.primary.copy(alpha = 0.20f), accent.secondary.copy(alpha = 0.10f))
                        )
                    )
                    .border(1.dp, accent.primary.copy(alpha = 0.65f), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Home,
                    contentDescription = "Return to Home launcher",
                    tint = accent.primary
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 64.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = KizunaDisplayFont,
                        letterSpacing = 2.4.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = OledTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent.primary.copy(alpha = 0.92f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                content = trailingActions
            )
        }
    }
}

@Composable
fun NeonPillBadge(
    text: String,
    color: Color = LocalKizunaAccent.current.primary,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(
                Brush.horizontalGradient(
                    listOf(color.copy(alpha = 0.22f), color.copy(alpha = 0.10f))
                )
            )
            .border(1.dp, color.copy(alpha = 0.62f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

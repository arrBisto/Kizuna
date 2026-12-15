package com.kizuna.agent.ui.theme

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Home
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kizuna.agent.state.NeonAccentPreset

val OledPureBlack = Color(0xFF000000)
val OledGlassFill = Color(0xB8090D12)
val OledGlassFillElevated = Color(0xCC0D131B)
val OledDivider = Color(0x33FFFFFF)
val OledTextPrimary = Color(0xFFF3F7FA)
val OledTextSecondary = Color(0xFF9FB0BE)
val OledDangerRed = Color(0xFFFF3B30)
val OledSuccessGreen = Color(0xFF34C759)

val LocalKizunaAccent = staticCompositionLocalOf { NeonAccentPreset.CYBER_CYAN }

private val KizunaTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        letterSpacing = 3.sp,
        color = OledTextPrimary
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        letterSpacing = 1.sp,
        color = OledTextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        letterSpacing = 0.4.sp,
        color = OledTextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = OledTextPrimary
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = OledTextSecondary
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.8.sp,
        color = OledTextPrimary
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 10.sp,
        letterSpacing = 0.6.sp,
        color = OledTextSecondary
    )
)

private val KizunaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun KizunaOledNeonTheme(
    accentPreset: NeonAccentPreset,
    content: @Composable () -> Unit
) {
    val scheme = darkColorScheme(
        primary = accentPreset.primary,
        onPrimary = OledPureBlack,
        primaryContainer = accentPreset.primary.copy(alpha = 0.16f),
        onPrimaryContainer = accentPreset.primary,
        secondary = accentPreset.secondary,
        onSecondary = OledPureBlack,
        secondaryContainer = accentPreset.secondary.copy(alpha = 0.16f),
        onSecondaryContainer = accentPreset.secondary,
        background = OledPureBlack,
        onBackground = OledTextPrimary,
        surface = OledPureBlack,
        onSurface = OledTextPrimary,
        surfaceVariant = OledGlassFillElevated,
        onSurfaceVariant = OledTextSecondary,
        outline = accentPreset.primary.copy(alpha = 0.55f),
        outlineVariant = Color(0x28FFFFFF),
        error = OledDangerRed,
        onError = OledTextPrimary
    )

    CompositionLocalProvider(LocalKizunaAccent provides accentPreset) {
        MaterialTheme(
            colorScheme = scheme,
            typography = KizunaTypography,
            shapes = KizunaShapes,
            content = content
        )
    }
}

/**
 * Pure #000000 OLED backdrop with subtle API 31+ RenderEffect-blurred ambient neon orbs
 * so frosted glass cards pick up real depth without wasting OLED pixels.
 */
@Composable
fun KizunaOledBackdrop(
    modifier: Modifier = Modifier,
    ambientIntensity: Float = 0.16f,
    content: @Composable BoxScope.() -> Unit
) {
    val accent = LocalKizunaAccent.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(OledPureBlack)
    ) {
        val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Modifier.graphicsLayer {
                renderEffect = RenderEffect.createBlurEffect(
                    130f,
                    130f,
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
                    .size(260.dp)
                    .align(Alignment.TopEnd)
                    .offset(x = 70.dp, y = (-60).dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                accent.primary.copy(alpha = ambientIntensity),
                                Color.Transparent
                            )
                        ),
                        shape = CircleShape
                    )
            )
            Box(
                modifier = Modifier
                    .size(280.dp)
                    .align(Alignment.BottomStart)
                    .offset(x = (-80).dp, y = 80.dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                accent.secondary.copy(alpha = ambientIntensity * 0.85f),
                                Color.Transparent
                            )
                        ),
                        shape = CircleShape
                    )
            )
        }

        content()
    }
}

/**
 * Signature frosted glass OLED container with crisp 1.dp dynamic neon border
 * and subtle top reflective sheen.
 */
@Composable
fun FrostedNeonCard(
    modifier: Modifier = Modifier,
    borderColor: Color = LocalKizunaAccent.current.primary.copy(alpha = 0.58f),
    fillColor: Color = OledGlassFill,
    shape: Shape = RoundedCornerShape(18.dp),
    borderWidth: Dp = 1.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val clickableMod = if (onClick != null) {
        Modifier.clickable(onClick = onClick)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        fillColor.copy(alpha = (fillColor.alpha + 0.08f).coerceAtMost(0.95f)),
                        fillColor
                    )
                )
            )
            .border(
                border = BorderStroke(
                    width = borderWidth,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            borderColor,
                            borderColor.copy(alpha = borderColor.alpha * 0.45f),
                            borderColor.copy(alpha = borderColor.alpha * 0.8f)
                        )
                    )
                ),
                shape = shape
            )
            .then(clickableMod),
        content = content
    )
}

/**
 * Shared top navigation bar for all secondary screens.
 * Includes the mandatory top-left Home navigation button (>=48.dp touch target)
 * and centered screen title.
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
        color = OledPureBlack.copy(alpha = 0.72f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = 8.dp)
        ) {
            IconButton(
                onClick = onHomeClick,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .minimumInteractiveComponentSize()
                    .testTag("top_bar_home_button")
                    .clip(CircleShape)
                    .background(accent.primary.copy(alpha = 0.10f))
                    .border(1.dp, accent.primary.copy(alpha = 0.45f), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Filled.Home,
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
                        letterSpacing = 1.6.sp,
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
                        color = accent.primary.copy(alpha = 0.9f),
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
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(50))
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

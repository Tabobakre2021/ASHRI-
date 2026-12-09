package com.example.ui.components

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.AshriBurgundy
import com.example.ui.theme.AshriChampagneGold
import com.example.ui.theme.AshriDustyRose
import com.example.ui.theme.LocalAshriGlass

@Composable
fun LiquidGlassBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalAshriGlass.current
    val infinite = rememberInfiniteTransition(label = "ambientGlass")
    val drift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orbDrift"
    )

    val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.blur(54.dp)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.backgroundBase)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(blurModifier)
        ) {
            val w = size.width
            val h = size.height
            val c1 = Offset(w * (0.14f + 0.06f * drift), h * (0.14f + 0.04f * drift))
            val c2 = Offset(w * (0.86f - 0.05f * drift), h * (0.24f + 0.06f * drift))
            val c3 = Offset(w * (0.50f + 0.05f * drift), h * (0.85f - 0.05f * drift))

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.ambientBlobPrimary, Color.Transparent),
                    center = c1,
                    radius = size.maxDimension * 0.46f
                ),
                center = c1,
                radius = size.maxDimension * 0.46f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.ambientBlobGold, Color.Transparent),
                    center = c2,
                    radius = size.maxDimension * 0.42f
                ),
                center = c2,
                radius = size.maxDimension * 0.42f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.ambientBlobBlush, Color.Transparent),
                    center = c3,
                    radius = size.maxDimension * 0.50f
                ),
                center = c3,
                radius = size.maxDimension * 0.50f
            )
        }
        content()
    }
}

@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    tinted: Boolean = false,
    strong: Boolean = false,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalAshriGlass.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && onClick != null) 0.98f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 480f),
        label = "liquidGlassScale"
    )

    val bgColor = when {
        tinted -> palette.glassTinted
        strong -> palette.glassSurfaceStrong
        else -> palette.glassSurface
    }
    val glassFillBrush = Brush.verticalGradient(
        colors = listOf(
            palette.glassSheen,
            bgColor,
            bgColor.copy(alpha = (bgColor.alpha * 0.92f).coerceIn(0f, 1f))
        )
    )
    val rimBorderBrush = Brush.linearGradient(
        colors = listOf(
            palette.glassBorderHighlight,
            palette.glassBorderSubtle,
            palette.glassBorderHighlight.copy(alpha = 0.55f)
        )
    )

    Surface(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (palette.isDark) 14.dp else 16.dp,
                shape = shape,
                ambientColor = palette.shadowColor,
                spotColor = palette.shadowColor
            )
            .clip(shape)
            .background(glassFillBrush)
            .drawBehind {
                // Specular top gloss refraction band
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(palette.glassSheen, Color.Transparent),
                        startY = 0f,
                        endY = size.height * 0.36f
                    )
                )
            }
            .border(width = 1.25.dp, brush = rimBorderBrush, shape = shape)
            .animateContentSize(spring(dampingRatio = 0.85f, stiffness = 400f))
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.material3.ripple(color = palette.accentPrimary),
                        onClick = onClick
                    )
                } else Modifier
            ),
        color = Color.Transparent,
        shape = shape
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun AshriOfficialLogoBadge(
    modifier: Modifier = Modifier,
    cornerRadius: Int = 18
) {
    val shape = RoundedCornerShape(cornerRadius.dp)
    Surface(
        modifier = modifier
            .shadow(8.dp, shape, ambientColor = AshriBurgundy.copy(alpha = 0.18f)),
        shape = shape,
        color = Color.White,
        border = BorderStroke(1.2.dp, AshriChampagneGold.copy(alpha = 0.55f))
    ) {
        Image(
            painter = painterResource(id = R.drawable.ashri_official_logo),
            contentDescription = "ASHRI BOUTIQUE Official Logo",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp)
        )
    }
}

@Composable
fun StatGlassCard(
    title: String,
    value: String,
    subtitle: String? = null,
    icon: ImageVector,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val palette = LocalAshriGlass.current
    LiquidGlassCard(
        modifier = modifier,
        onClick = onClick,
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(accentColor.copy(alpha = 0.24f), accentColor.copy(alpha = 0.08f))
                        )
                    )
                    .border(1.dp, palette.glassBorderHighlight.copy(alpha = 0.65f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun GlassFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAshriGlass.current
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else palette.glassSurfaceStrong,
        animationSpec = tween(200),
        label = "chipBg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else palette.textPrimary,
        animationSpec = tween(200),
        label = "chipFg"
    )
    val borderColor = if (selected) palette.glassBorderHighlight else palette.glassBorderSubtle

    Surface(
        onClick = onClick,
        modifier = modifier.height(40.dp),
        shape = RoundedCornerShape(50),
        color = bg,
        border = BorderStroke(1.1.dp, borderColor),
        shadowElevation = if (selected) 6.dp else 2.dp
    ) {
        Box(
            modifier = Modifier
                .background(
                    if (selected) {
                        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.18f), Color.Transparent))
                    } else {
                        Brush.verticalGradient(listOf(palette.glassSheen, Color.Transparent))
                    }
                )
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = fg,
                maxLines = 1
            )
        }
    }
}

@Composable
fun GlassBadge(
    text: String,
    color: Color,
    backgroundColor: Color = color.copy(alpha = 0.15f),
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(backgroundColor)
            .border(1.dp, color.copy(alpha = 0.30f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = color,
            maxLines = 1
        )
    }
}

@Composable
fun EmptyGlassState(
    icon: ImageVector,
    title: String,
    subtitle: String = "",
    modifier: Modifier = Modifier
) {
    val palette = LocalAshriGlass.current
    LiquidGlassCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(32.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(AshriChampagneGold.copy(alpha = 0.18f))
                    .border(1.dp, AshriChampagneGold.copy(alpha = 0.4f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = AshriChampagneGold, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.height(12.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
            }
        }
    }
}

@Composable
fun ToastOverlayBanner(
    message: String?,
    isError: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalAshriGlass.current
    AnimatedVisibility(
        visible = message != null,
        enter = fadeIn(tween(200)) + scaleIn(initialScale = 0.92f, animationSpec = spring(dampingRatio = 0.72f, stiffness = 450f)),
        exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.94f),
        modifier = modifier
    ) {
        if (message != null) {
            val accent = if (isError) MaterialTheme.colorScheme.error else AshriBurgundy
            Surface(
                shape = RoundedCornerShape(50),
                color = palette.glassSurfaceStrong,
                border = BorderStroke(1.2.dp, accent.copy(alpha = 0.55f)),
                shadowElevation = 12.dp
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.labelLarge,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 11.dp)
                )
            }
        }
    }
}

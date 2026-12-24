package com.example.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val SpecularGlassRimBrush = Brush.linearGradient(
    colors = listOf(
        GlassRimTop,
        GlassRimMid,
        Color(0x0DFFFFFF),
        GlassRimBottom
    ),
    start = Offset.Zero,
    end = Offset(0f, Float.POSITIVE_INFINITY)
)

val ActiveGoldRimBrush = Brush.linearGradient(
    colors = listOf(
        LiquidGold.copy(alpha = 0.85f),
        LiquidGold.copy(alpha = 0.25f),
        LiquidGold.copy(alpha = 0.65f)
    )
)

fun Modifier.liquidGlassSurface(
    shape: Shape = RoundedCornerShape(24.dp),
    fillColor: Color = GlassSurfaceFrosted,
    active: Boolean = false,
    rimWidth: Dp = 0.9.dp
): Modifier = this
    .clip(shape)
    .background(
        brush = Brush.verticalGradient(
            colors = if (active) {
                listOf(
                    Color(0xB82E2E30),
                    Color(0xCC1E1E20)
                )
            } else {
                listOf(
                    fillColor.copy(alpha = (fillColor.alpha * 0.92f).coerceIn(0f, 1f)),
                    fillColor
                )
            }
        ),
        shape = shape
    )
    .drawBehind {
        // Subtle inner top specular reflection sheen characteristic of Liquid Glass
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (active) 0.14f else 0.08f),
                    Color.Transparent
                ),
                startY = 0f,
                endY = size.height * 0.42f
            )
        )
    }
    .border(
        width = rimWidth,
        brush = if (active) ActiveGoldRimBrush else SpecularGlassRimBrush,
        shape = shape
    )

@Composable
fun GlassCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    visualSize: Dp = 44.dp,
    active: Boolean = false,
    fillColor: Color = GlassPillFill,
    contentDescription: String? = null,
    testTag: String? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.91f else 1f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 500f),
        label = "glass_btn_scale"
    )

    // Outer container guarantees minimum 48dp accessible touch target
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .then(
                if (contentDescription != null) {
                    Modifier.semantics { this.contentDescription = contentDescription }
                } else Modifier
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = false, radius = 28.dp, color = Color.White),
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(visualSize)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .liquidGlassSurface(
                    shape = CircleShape,
                    fillColor = fillColor,
                    active = active,
                    rimWidth = if (active) 1.2.dp else 0.9.dp
                ),
            contentAlignment = Alignment.Center,
            content = content
        )
    }
}

@Composable
fun GlassPill(
    modifier: Modifier = Modifier,
    active: Boolean = false,
    fillColor: Color = GlassPillFill,
    onClick: (() -> Unit)? = null,
    testTag: String? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && onClick != null) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 480f),
        label = "glass_pill_scale"
    )

    val shape = RoundedCornerShape(percent = 50)
    val baseModifier = modifier
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)

    if (onClick != null) {
        Box(
            modifier = baseModifier
                .defaultMinSize(minHeight = 48.dp)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = false, color = Color.White),
                    role = Role.Button,
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .liquidGlassSurface(shape = shape, fillColor = fillColor, active = active)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
                content = content
            )
        }
    } else {
        Box(
            modifier = baseModifier.liquidGlassSurface(
                shape = shape,
                fillColor = fillColor,
                active = active
            ),
            contentAlignment = Alignment.Center,
            content = content
        )
    }
}

@Composable
fun GlassDrawerCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 32.dp,
    fillColor: Color = Color(0xCC18181A),
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.liquidGlassSurface(
            shape = RoundedCornerShape(cornerRadius),
            fillColor = fillColor,
            rimWidth = 1.dp
        ),
        content = content
    )
}

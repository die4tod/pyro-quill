package com.pyroquill.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.pyroquill.app.ui.theme.PyroColors

@Composable
fun shimmerBrush(isDark: Boolean): Brush {
    val shimmerColors = if (isDark) {
        listOf(
            Color(0xFF1E253D),
            Color(0xFF2E3859),
            Color(0xFF1E253D)
        )
    } else {
        listOf(
            Color(0xFFEBE3DC),
            Color(0xFFFAF7F4),
            Color(0xFFEBE3DC)
        )
    }

    val transition = rememberInfiniteTransition(label = "skeletonShimmer")
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1200f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerOffset"
    )

    return Brush.linearGradient(
        colors = shimmerColors,
        start = Offset(x = translateAnim - 400f, y = 0f),
        end = Offset(x = translateAnim, y = 300f)
    )
}

@Composable
fun SkeletonBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    brush: Brush
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(brush)
    )
}

@Composable
fun HomeSkeletonScreen(isDark: Boolean) {
    val brush = shimmerBrush(isDark = isDark)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(PyroColors.Background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        userScrollEnabled = false
    ) {
        // Header row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SkeletonBox(
                        modifier = Modifier
                            .width(130.dp)
                            .height(26.dp),
                        shape = RoundedCornerShape(8.dp),
                        brush = brush
                    )
                    SkeletonBox(
                        modifier = Modifier
                            .width(95.dp)
                            .height(14.dp),
                        shape = RoundedCornerShape(6.dp),
                        brush = brush
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SkeletonBox(
                        modifier = Modifier.size(36.dp),
                        shape = CircleShape,
                        brush = brush
                    )
                    SkeletonBox(
                        modifier = Modifier
                            .width(108.dp)
                            .height(32.dp),
                        shape = RoundedCornerShape(50),
                        brush = brush
                    )
                }
            }
        }

        // Section label
        item {
            SkeletonBox(
                modifier = Modifier
                    .width(150.dp)
                    .height(14.dp),
                shape = RoundedCornerShape(6.dp),
                brush = brush
            )
        }

        // Hero scan card + 2 compact cards + 2 action buttons
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SkeletonBox(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(88.dp),
                    shape = RoundedCornerShape(20.dp),
                    brush = brush
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SkeletonBox(
                        modifier = Modifier
                            .weight(1f)
                            .height(118.dp),
                        shape = RoundedCornerShape(18.dp),
                        brush = brush
                    )
                    SkeletonBox(
                        modifier = Modifier
                            .weight(1f)
                            .height(118.dp),
                        shape = RoundedCornerShape(18.dp),
                        brush = brush
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SkeletonBox(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = RoundedCornerShape(14.dp),
                        brush = brush
                    )
                    SkeletonBox(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = RoundedCornerShape(14.dp),
                        brush = brush
                    )
                }
            }
        }

        // Tip banner
        item {
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(14.dp),
                brush = brush
            )
        }

        // Recent activity header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SkeletonBox(
                    modifier = Modifier
                        .width(130.dp)
                        .height(14.dp),
                    shape = RoundedCornerShape(6.dp),
                    brush = brush
                )
                SkeletonBox(
                    modifier = Modifier
                        .width(72.dp)
                        .height(14.dp),
                    shape = RoundedCornerShape(6.dp),
                    brush = brush
                )
            }
        }

        // 3 recent receipt row skeletons
        items(3) {
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp),
                shape = RoundedCornerShape(14.dp),
                brush = brush
            )
        }
    }
}

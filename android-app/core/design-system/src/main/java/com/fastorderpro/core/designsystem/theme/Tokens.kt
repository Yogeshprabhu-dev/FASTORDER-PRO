package com.fastorderpro.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/**
 * 4dp-based spacing scale for consistent one-handed mobile ergonomics.
 */
object FastOrderSpacing {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 20.dp
    val xl = 24.dp
    val xxl = 32.dp
    val minTouchTarget = 48.dp
}

/**
 * Shape tokens matching the FASTORDER PRO design system.
 */
object FastOrderShapes {
    val small = RoundedCornerShape(10.dp)
    val input = RoundedCornerShape(12.dp)
    val card = RoundedCornerShape(16.dp)
    val container = RoundedCornerShape(20.dp)
    val pill = RoundedCornerShape(999.dp)
}

/**
 * Restrained elevation tokens.
 */
object FastOrderElevation {
    val none = 0.dp
    val subtle = 1.dp
    val card = 2.dp
    val modal = 6.dp
}

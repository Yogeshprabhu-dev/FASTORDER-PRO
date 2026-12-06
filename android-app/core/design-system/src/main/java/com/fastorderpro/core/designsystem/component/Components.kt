package com.fastorderpro.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fastorderpro.core.designsystem.theme.FastOrderColors
import com.fastorderpro.core.designsystem.theme.FastOrderElevation
import com.fastorderpro.core.designsystem.theme.FastOrderShapes
import com.fastorderpro.core.designsystem.theme.FastOrderSpacing

enum class BadgeTone {
    SUCCESS,
    WARNING,
    ERROR,
    NEUTRAL,
    TEAL
}

@Composable
fun FastOrderCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    if (onClick != null) {
        Card(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = FastOrderShapes.card,
            colors = CardDefaults.cardColors(containerColor = FastOrderColors.Surface),
            elevation = CardDefaults.cardElevation(defaultElevation = FastOrderElevation.none),
            border = BorderStroke(1.dp, FastOrderColors.SurfaceBorder)
        ) {
            Column(
                modifier = Modifier.padding(FastOrderSpacing.md),
                content = content
            )
        }
    } else {
        Card(
            modifier = modifier.fillMaxWidth(),
            shape = FastOrderShapes.card,
            colors = CardDefaults.cardColors(containerColor = FastOrderColors.Surface),
            elevation = CardDefaults.cardElevation(defaultElevation = FastOrderElevation.none),
            border = BorderStroke(1.dp, FastOrderColors.SurfaceBorder)
        ) {
            Column(
                modifier = Modifier.padding(FastOrderSpacing.md),
                content = content
            )
        }
    }
}

@Composable
fun FastOrderElevatedCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = FastOrderShapes.container,
        colors = CardDefaults.cardColors(containerColor = FastOrderColors.SurfaceElevated),
        elevation = CardDefaults.cardElevation(defaultElevation = FastOrderElevation.subtle),
        border = BorderStroke(1.dp, FastOrderColors.SurfaceBorder)
    ) {
        Column(
            modifier = Modifier.padding(FastOrderSpacing.lg),
            content = content
        )
    }
}

@Composable
fun FastOrderPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        shape = FastOrderShapes.small,
        contentPadding = PaddingValues(horizontal = FastOrderSpacing.md, vertical = FastOrderSpacing.sm),
        colors = ButtonDefaults.buttonColors(
            containerColor = FastOrderColors.PrimaryTeal,
            contentColor = FastOrderColors.OnPrimary,
            disabledContainerColor = FastOrderColors.SurfaceElevated,
            disabledContentColor = FastOrderColors.TextMuted
        ),
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = FastOrderSpacing.minTouchTarget)
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = FastOrderColors.OnPrimary
            )
            Spacer(modifier = Modifier.width(FastOrderSpacing.xs))
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(FastOrderSpacing.xs))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun FastOrderSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    isDestructive: Boolean = false
) {
    val contentTint = if (isDestructive) FastOrderColors.Error else FastOrderColors.PrimaryTeal
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = FastOrderShapes.small,
        contentPadding = PaddingValues(horizontal = FastOrderSpacing.md, vertical = FastOrderSpacing.sm),
        border = BorderStroke(
            1.dp,
            if (enabled) contentTint.copy(alpha = 0.55f) else FastOrderColors.SurfaceBorder
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = contentTint,
            disabledContentColor = FastOrderColors.TextMuted
        ),
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = FastOrderSpacing.minTouchTarget)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(FastOrderSpacing.xs))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun FastOrderTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    enabled: Boolean = true,
    isError: Boolean = false,
    supportingText: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: @Composable (() -> Unit)? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = singleLine,
        enabled = enabled,
        isError = isError,
        supportingText = supportingText?.let { msg ->
            {
                Text(
                    text = msg,
                    color = if (isError) FastOrderColors.Error else FastOrderColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        trailingIcon = trailingIcon,
        shape = FastOrderShapes.input,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = FastOrderColors.PrimaryTeal,
            unfocusedBorderColor = FastOrderColors.SurfaceBorder,
            errorBorderColor = FastOrderColors.Error,
            focusedLabelColor = FastOrderColors.PrimaryTeal,
            unfocusedLabelColor = FastOrderColors.TextSecondary,
            cursorColor = FastOrderColors.PrimaryTeal,
            focusedTextColor = FastOrderColors.TextMain,
            unfocusedTextColor = FastOrderColors.TextMain
        ),
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
fun StatusBadge(
    text: String,
    tone: BadgeTone,
    modifier: Modifier = Modifier
) {
    val (tint, icon) = when (tone) {
        BadgeTone.SUCCESS -> FastOrderColors.Success to Icons.Rounded.CheckCircle
        BadgeTone.WARNING -> FastOrderColors.Warning to Icons.Rounded.Schedule
        BadgeTone.ERROR -> FastOrderColors.Error to Icons.Rounded.ErrorOutline
        BadgeTone.TEAL -> FastOrderColors.PrimaryTeal to Icons.Rounded.Bolt
        BadgeTone.NEUTRAL -> FastOrderColors.TextSecondary to Icons.Rounded.Info
    }
    Surface(
        modifier = modifier,
        shape = FastOrderShapes.pill,
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.42f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = tint,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun FastOrderScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    trailingAction: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = FastOrderSpacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FastOrderSpacing.xs)
    ) {
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.defaultMinSize(
                    minWidth = FastOrderSpacing.minTouchTarget,
                    minHeight = FastOrderSpacing.minTouchTarget
                )
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Navigate back",
                    tint = FastOrderColors.TextMain
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = FastOrderColors.TextMain,
                modifier = Modifier.semantics { heading() }
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = FastOrderColors.TextSecondary
                )
            }
        }
        if (trailingAction != null) {
            trailingAction()
        }
    }
}

@Composable
fun FastOrderSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = FastOrderColors.TextMain,
            modifier = Modifier.semantics { heading() }
        )
        if (actionLabel != null && onAction != null) {
            TextButton(
                onClick = onAction,
                modifier = Modifier.defaultMinSize(minHeight = FastOrderSpacing.minTouchTarget)
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = FastOrderColors.PrimaryTeal
                )
            }
        }
    }
}

@Composable
fun FastOrderEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    FastOrderCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = FastOrderSpacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(FastOrderSpacing.xs)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(FastOrderShapes.card)
                    .background(FastOrderColors.SurfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = FastOrderColors.PrimaryTeal,
                    modifier = Modifier.size(24.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = FastOrderColors.TextMain,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = FastOrderColors.TextSecondary,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(FastOrderSpacing.xxs))
                FastOrderSecondaryButton(text = actionLabel, onClick = onAction)
            }
        }
    }
}

@Composable
fun FastOrderErrorBanner(
    message: String,
    modifier: Modifier = Modifier,
    retryLabel: String? = null,
    onRetry: (() -> Unit)? = null
) {
    AnimatedVisibility(
        visible = message.isNotBlank(),
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = FastOrderShapes.card,
            color = FastOrderColors.Error.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, FastOrderColors.Error.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier.padding(FastOrderSpacing.md),
                verticalArrangement = Arrangement.spacedBy(FastOrderSpacing.xs)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(FastOrderSpacing.xs)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = "Error",
                        tint = FastOrderColors.Error,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = FastOrderColors.TextMain,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (retryLabel != null && onRetry != null) {
                    TextButton(
                        onClick = onRetry,
                        modifier = Modifier.defaultMinSize(minHeight = FastOrderSpacing.minTouchTarget)
                    ) {
                        Text(retryLabel, color = FastOrderColors.PrimaryTeal)
                    }
                }
            }
        }
    }
}

@Composable
fun FastOrderLoadingState(
    message: String = "Loading...",
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(FastOrderSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FastOrderSpacing.sm)
    ) {
        CircularProgressIndicator(color = FastOrderColors.PrimaryTeal)
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = FastOrderColors.TextSecondary
        )
    }
}

@Composable
fun FastOrderConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    isDestructive: Boolean = false
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FastOrderColors.Surface,
        titleContentColor = FastOrderColors.TextMain,
        textContentColor = FastOrderColors.TextSecondary,
        shape = FastOrderShapes.container,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.defaultMinSize(minHeight = FastOrderSpacing.minTouchTarget)
            ) {
                Text(
                    text = confirmLabel,
                    color = if (isDestructive) FastOrderColors.Error else FastOrderColors.PrimaryTeal,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = FastOrderSpacing.minTouchTarget)
            ) {
                Text("Cancel", color = FastOrderColors.TextSecondary)
            }
        }
    )
}

@Composable
fun FastOrderBrandMark(
    modifier: Modifier = Modifier,
    subtitle: String = "Captain Command Center"
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(FastOrderShapes.input)
                .background(FastOrderColors.PrimaryTeal.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Bolt,
                contentDescription = "FASTORDER PRO Logo",
                tint = FastOrderColors.PrimaryTeal,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(modifier = Modifier.width(FastOrderSpacing.sm))
        Column {
            Text(
                text = "FASTORDER PRO",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = FastOrderColors.TextMain
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = FastOrderColors.TextSecondary
            )
        }
    }
}

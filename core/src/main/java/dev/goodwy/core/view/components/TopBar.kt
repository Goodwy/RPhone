package dev.goodwy.core.view.components

import androidx.compose.animation.core.Spring
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.goodwy.core.controller.util.doHapticIfNeed

/** Icon button with a satisfying spring press scale. */
@Composable
fun SpringIconButton(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    content: @Composable () -> Unit) {
    val src     = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale   by animateFloatAsState(
        targetValue   = if (pressed) 0.88f else 1f,
        animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
        label         = "sibScale"
    )
    IconButton(
        onClick           = onClick,
        interactionSource = src,
        colors = IconButtonDefaults.iconButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.96f),
            containerColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.08f)
        ),
        modifier          = modifier.graphicsLayer(scaleX = scale, scaleY = scale)
    ) { content() }
}

@Composable
fun NavigationIcon(
    onClick: () -> Unit,
    modifier: Modifier = Modifier.padding(start = 12.dp, end = 10.dp)
) {
    val context = LocalContext.current
    SpringIconButton(
        modifier = modifier,
        onClick = {
            doHapticIfNeed(context)
            onClick()
        }
    ) {
        Icon(
            Icons.AutoMirrored.Rounded.ArrowBack, stringResource(dev.goodwy.core.R.string.back),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun Title(
    text: String,
    bold: Boolean = true
) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        lineHeight = MaterialTheme.typography.titleMedium.lineHeight,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
fun TitleLight(
    text: String,
    bold: Boolean = false
) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp),
        lineHeight = MaterialTheme.typography.titleSmall.lineHeight,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )
}

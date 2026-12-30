// Based on RivoPhoneApp by user-grinch (© 2025-2026 RivoPhone Project / user-grinch), GPL-3.0.
// Modified by Goodwy on 2026-11-12.
package dev.goodwy.core.modal.data

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DoNotDisturb
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import dev.goodwy.core.R
import dev.goodwy.core.controller.util.PreferenceManager
import dev.goodwy.core.view.theme.customColors

enum class SwipeActionType(
    val id: Int,
    val titleRes: Int
) {
    NONE(
        id = PreferenceManager.SWIPE_ACTION_NONE,
        titleRes = R.string.swipe_action_none,
    ),
    CALL(
        id = PreferenceManager.SWIPE_ACTION_CALL,
        titleRes = R.string.call,
    ),
    MESSAGE(
        id = PreferenceManager.SWIPE_ACTION_MESSAGE,
        titleRes = R.string.message,
    ),
    VIDEO_CALL(
        id = PreferenceManager.SWIPE_ACTION_VIDEO_CALL,
        titleRes = R.string.video_call,
    ),
    WHATSAPP(
        id = PreferenceManager.SWIPE_ACTION_WHATSAPP,
        titleRes = R.string.whatsapp,
    ),
    COPY_NUMBER(
        id = PreferenceManager.SWIPE_ACTION_COPY_NUMBER,
        titleRes = R.string.swipe_action_copy_number,
    ),
    DELETE(
        id = PreferenceManager.SWIPE_ACTION_DELETE,
        titleRes = R.string.delete,
    ),
    TELEGRAM(
        id = PreferenceManager.SWIPE_ACTION_TELEGRAM,
        titleRes = R.string.telegram,
    ),
    SELECT(
        id = PreferenceManager.SWIPE_ACTION_SELECT,
        titleRes = R.string.select,
    ),
    VIEW(
        id = PreferenceManager.SWIPE_ACTION_VIEW,
        titleRes = R.string.details,
    ),
    SHARE(
        id = PreferenceManager.SWIPE_ACTION_SHARE,
        titleRes = R.string.share,
    ),
    BLOCK(
        id = PreferenceManager.SWIPE_ACTION_BLOCK,
        titleRes = R.string.action_block,
    ),
    FAVORITE(
        id = PreferenceManager.SWIPE_ACTION_FAVORITE,
        titleRes = R.string.add_to_favorites,
    );

    @Composable
    fun icon(): ImageVector = when (this) {
        NONE -> Icons.Default.DoNotDisturb
        CALL -> Icons.Outlined.Call
        MESSAGE -> ImageVector.vectorResource(id = R.drawable.ic_message_outline)
        VIDEO_CALL -> ImageVector.vectorResource(id = R.drawable.ic_video_camera)
        WHATSAPP -> ImageVector.vectorResource(id = R.drawable.ic_whatsapp)
        COPY_NUMBER -> Icons.Rounded.ContentCopy
        DELETE -> ImageVector.vectorResource(id = R.drawable.ic_delete)
        TELEGRAM -> ImageVector.vectorResource(id = R.drawable.ic_telegram_icon)
        SELECT -> Icons.Outlined.CheckCircle
        VIEW -> Icons.Outlined.Info
        SHARE -> Icons.Default.Share
        BLOCK -> Icons.Outlined.Block
        FAVORITE -> Icons.Default.Favorite
    }

    @Composable
    fun containerColor(): Color = when (this) {
        NONE -> MaterialTheme.colorScheme.surfaceContainerHigh
        CALL -> MaterialTheme.colorScheme.customColors.colorGreen
        MESSAGE -> MaterialTheme.colorScheme.customColors.colorBlue
        VIDEO_CALL -> MaterialTheme.colorScheme.customColors.colorPurple
        WHATSAPP -> Color(0xFF27D366)
        COPY_NUMBER -> MaterialTheme.colorScheme.secondaryContainer
        DELETE -> MaterialTheme.colorScheme.customColors.colorRed
        TELEGRAM -> Color(0xFF2FA3DD)
        SELECT -> MaterialTheme.colorScheme.customColors.colorOliva
        VIEW -> MaterialTheme.colorScheme.customColors.colorAmber
        SHARE -> MaterialTheme.colorScheme.customColors.colorIndigo
        BLOCK -> MaterialTheme.colorScheme.customColors.colorRed
        FAVORITE -> MaterialTheme.colorScheme.customColors.colorOrange
    }

    @Composable
    fun contentColor(): Color = when (this) {
        NONE -> MaterialTheme.colorScheme.onSurfaceVariant
        CALL -> MaterialTheme.colorScheme.customColors.colorDarkGreen
        MESSAGE -> MaterialTheme.colorScheme.customColors.colorDarkBlue
        VIDEO_CALL -> MaterialTheme.colorScheme.customColors.colorDarkPurple
        WHATSAPP -> Color.White
        COPY_NUMBER -> MaterialTheme.colorScheme.onSecondaryContainer
        DELETE -> MaterialTheme.colorScheme.customColors.colorDarkRed
        TELEGRAM -> Color.White
        SELECT -> MaterialTheme.colorScheme.customColors.colorDarkOliva
        VIEW -> MaterialTheme.colorScheme.customColors.colorDarkAmber
        SHARE -> MaterialTheme.colorScheme.customColors.colorDarkIndigo
        BLOCK -> MaterialTheme.colorScheme.customColors.colorDarkRed
        FAVORITE -> MaterialTheme.colorScheme.customColors.colorDarkOrange
    }

    companion object {
        fun fromId(id: Int): SwipeActionType {
            return entries.firstOrNull { it.id == id } ?: NONE
        }
    }
}

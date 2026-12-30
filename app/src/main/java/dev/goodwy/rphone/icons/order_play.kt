package dev.goodwy.rphone.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

@Suppress("CheckReturnValue")
public val order_play: ImageVector
    get() {
        if (_order_play != null) {
            return _order_play!!
        }
        _order_play =
            ImageVector.Builder(
                name = "order_play",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            )
                .apply {
                    path(
                        fill = SolidColor(Color.Black),
                        fillAlpha = 1f,
                        stroke = null,
                        strokeAlpha = 1f,
                        strokeLineWidth = 1f,
                        strokeLineCap = StrokeCap.Butt,
                        strokeLineJoin = StrokeJoin.Bevel,
                        strokeLineMiter = 1f,
                        pathFillType = PathFillType.Companion.NonZero,
                    ) {
                        moveTo(17.53f, 20.02f)
                        lineToRelative(2.55f, -1.6f)
                        quadTo(20.33f, 18.27f, 20.33f, 18f)
                        reflectiveQuadTo(20.08f, 17.58f)
                        lineToRelative(-2.55f, -1.6f)
                        quadTo(17.28f, 15.83f, 17.01f, 15.96f)
                        reflectiveQuadTo(16.75f, 16.4f)
                        verticalLineToRelative(3.2f)
                        quadToRelative(0f, 0.3f, 0.26f, 0.44f)
                        quadToRelative(0.26f, 0.14f, 0.51f, -0.01f)
                        close()
                        moveTo(17f, 9f)
                        quadToRelative(0.43f, 0f, 0.71f, -0.29f)
                        reflectiveQuadTo(18f, 8f)
                        quadTo(18f, 7.57f, 17.71f, 7.29f)
                        reflectiveQuadTo(17f, 7f)
                        horizontalLineTo(7f)
                        quadTo(6.58f, 7f, 6.29f, 7.29f)
                        reflectiveQuadTo(6f, 8f)
                        quadTo(6f, 8.42f, 6.29f, 8.71f)
                        reflectiveQuadTo(7f, 9f)
                        horizontalLineTo(17f)
                        close()
                        moveToRelative(1f, 14f)
                        quadToRelative(-2.07f, 0f, -3.54f, -1.46f)
                        reflectiveQuadTo(13f, 18f)
                        reflectiveQuadToRelative(1.46f, -3.54f)
                        reflectiveQuadTo(18f, 13f)
                        reflectiveQuadToRelative(3.54f, 1.46f)
                        reflectiveQuadTo(23f, 18f)
                        reflectiveQuadToRelative(-1.46f, 3.54f)
                        reflectiveQuadTo(18f, 23f)
                        close()
                        moveTo(5f, 3f)
                        horizontalLineTo(19f)
                        quadToRelative(0.83f, 0f, 1.41f, 0.59f)
                        reflectiveQuadTo(21f, 5f)
                        verticalLineToRelative(6.67f)
                        quadTo(20.3f, 11.33f, 19.54f, 11.16f)
                        reflectiveQuadTo(18f, 11f)
                        horizontalLineTo(7f)
                        quadTo(6.58f, 11f, 6.29f, 11.29f)
                        reflectiveQuadTo(6f, 12f)
                        reflectiveQuadToRelative(0.29f, 0.71f)
                        reflectiveQuadTo(7f, 13f)
                        horizontalLineToRelative(6.1f)
                        quadToRelative(-0.43f, 0.42f, -0.79f, 0.92f)
                        reflectiveQuadTo(11.68f, 15f)
                        horizontalLineTo(7f)
                        quadTo(6.58f, 15f, 6.29f, 15.29f)
                        reflectiveQuadTo(6f, 16f)
                        reflectiveQuadToRelative(0.29f, 0.71f)
                        reflectiveQuadTo(7f, 17f)
                        horizontalLineToRelative(4.08f)
                        quadToRelative(-0.05f, 0.25f, -0.06f, 0.49f)
                        reflectiveQuadTo(11f, 18f)
                        quadToRelative(0f, 1.05f, 0.29f, 2.01f)
                        reflectiveQuadToRelative(0.86f, 1.84f)
                        quadToRelative(-0.13f, 0.02f, -0.26f, -0.04f)
                        reflectiveQuadTo(11.65f, 21.65f)
                        lineTo(10.5f, 20.5f)
                        lineTo(9.35f, 21.65f)
                        quadTo(9.2f, 21.8f, 9f, 21.8f)
                        reflectiveQuadTo(8.65f, 21.65f)
                        lineTo(7.5f, 20.5f)
                        lineTo(6.35f, 21.65f)
                        quadTo(6.2f, 21.8f, 6f, 21.8f)
                        reflectiveQuadTo(5.65f, 21.65f)
                        lineTo(4.5f, 20.5f)
                        lineTo(3.35f, 21.65f)
                        quadToRelative(0f, 0f, -0.35f, 0.23f)
                        verticalLineTo(5f)
                        quadTo(3f, 4.17f, 3.59f, 3.59f)
                        reflectiveQuadTo(5f, 3f)
                        close()
                    }
                }
                .build()
        return _order_play!!
    }

private var _order_play: ImageVector? = null
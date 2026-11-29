package dev.goodwy.rphone.controller.util

import androidx.annotation.FontRes
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import dev.goodwy.rphone.R
import java.util.Locale

/** Font presets available for the contact name on a calling card (bundled under OFL 1.1). */
enum class CallingCardFont(
    val id: String,
    @StringRes val labelRes: Int,
    @FontRes val fontRes: Int? = null,
    val minWeight: Int = 100,
    val maxWeight: Int = 900
) {
    System("system", R.string.calling_card_font_system),
    Inter("inter", R.string.calling_card_font_inter, R.font.calling_card_inter, 300, 800),
    Lora("lora", R.string.calling_card_font_lora, R.font.calling_card_lora, 400, 700),
    Playfair("playfair", R.string.calling_card_font_playfair, R.font.calling_card_playfair, 400, 800),
    Mono("mono", R.string.calling_card_font_mono, R.font.calling_card_mono, 300, 800),
    Caveat("caveat", R.string.calling_card_font_caveat, R.font.calling_card_caveat, 400, 700);

    @OptIn(ExperimentalTextApi::class)
    val family: FontFamily by lazy {
        when (this) {
            System -> FontFamily.Default

            Inter -> FontFamily(
                Font(R.font.calling_card_inter, FontWeight.Light, variationSettings = FontVariation.Settings(FontVariation.weight(300))),
                Font(R.font.calling_card_inter, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
                Font(R.font.calling_card_inter, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
                Font(R.font.calling_card_inter, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
                Font(R.font.calling_card_inter, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
                Font(R.font.calling_card_inter, FontWeight.ExtraBold, variationSettings = FontVariation.Settings(FontVariation.weight(800)))
            )

            Lora -> FontFamily(
                Font(R.font.calling_card_lora, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
                Font(R.font.calling_card_lora, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
                Font(R.font.calling_card_lora, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
                Font(R.font.calling_card_lora, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
            )

            Playfair -> FontFamily(
                Font(R.font.calling_card_playfair, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
                Font(R.font.calling_card_playfair, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
                Font(R.font.calling_card_playfair, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
                Font(R.font.calling_card_playfair, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
                Font(R.font.calling_card_playfair, FontWeight.ExtraBold, variationSettings = FontVariation.Settings(FontVariation.weight(800)))
            )

            Mono -> FontFamily(
                Font(R.font.calling_card_mono, FontWeight.Light, variationSettings = FontVariation.Settings(FontVariation.weight(300))),
                Font(R.font.calling_card_mono, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
                Font(R.font.calling_card_mono, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
                Font(R.font.calling_card_mono, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
                Font(R.font.calling_card_mono, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
                Font(R.font.calling_card_mono, FontWeight.ExtraBold, variationSettings = FontVariation.Settings(FontVariation.weight(800))),
            )

            Caveat -> FontFamily(
                Font(R.font.calling_card_caveat, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
                Font(R.font.calling_card_caveat, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
                Font(R.font.calling_card_caveat, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
                Font(R.font.calling_card_caveat, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700)))
            )
        }
    }

    companion object {
        fun fromId(id: String?): CallingCardFont =
            entries.firstOrNull { it.id == id } ?: System
    }
}

/** Per-contact or global calling card appearance; null textColorArgb uses the app theme color. */
data class CallingCardStyle(
    val font: CallingCardFont = CallingCardFont.System,
    val fontWeight: Int = DEFAULT_WEIGHT,
    val fontSizeSp: Int = DEFAULT_FONT_SIZE_SP,
    val textColorArgb: Int? = null,
    val blurRadiusDp: Int = 0,
    val bgScale: Float = DEFAULT_BG_SCALE,
    val bgOffsetX: Float = 0f,
    val bgOffsetY: Float = 0f
) {
    val hasCustomBackgroundTransform: Boolean
        get() = kotlin.math.abs(bgScale - DEFAULT_BG_SCALE) > TRANSFORM_EPSILON ||
                kotlin.math.abs(bgOffsetX) > TRANSFORM_EPSILON ||
                kotlin.math.abs(bgOffsetY) > TRANSFORM_EPSILON

    val wallpaperTransform: WallpaperTransform
        get() = WallpaperTransform(
            scale = bgScale,
            offsetX = bgOffsetX,
            offsetY = bgOffsetY
        )

    fun withWallpaperTransform(transform: WallpaperTransform): CallingCardStyle = copy(
        bgScale = CallingCardTransformMath.normalizeZero(CallingCardTransformMath.sanitizeScale(transform.scale)),
        bgOffsetX = CallingCardTransformMath.normalizeZero(CallingCardTransformMath.sanitizeOffset(transform.offsetX)),
        bgOffsetY = CallingCardTransformMath.normalizeZero(CallingCardTransformMath.sanitizeOffset(transform.offsetY))
    )

    fun resetBackgroundTransform(): CallingCardStyle = copy(
        bgScale = DEFAULT_BG_SCALE,
        bgOffsetX = 0f,
        bgOffsetY = 0f
    )

    val isThemeDefault: Boolean
        get() = font == CallingCardFont.System &&
                fontWeight == DEFAULT_WEIGHT &&
                fontSizeSp == DEFAULT_FONT_SIZE_SP &&
                textColorArgb == null &&
                blurRadiusDp == 0 &&
                !hasCustomBackgroundTransform

    val textColor: Color?
        get() = textColorArgb?.let { Color(it) }
    val weight: FontWeight
        get() = FontWeight(fontWeight.coerceIn(100, 900))

    companion object {
        val ThemeDefault = CallingCardStyle()
        const val MAX_BLUR_DP = 25
        const val DEFAULT_WEIGHT = 500
        const val WEIGHT_STEP = 100
        const val DEFAULT_FONT_SIZE_SP = 24
        const val MIN_FONT_SIZE_SP = 14
        const val MAX_FONT_SIZE_SP = 56
        const val DEFAULT_BG_SCALE = 1f
        const val MIN_BG_SCALE = 1f
        const val MAX_BG_SCALE = 4f
        const val MAX_BG_OFFSET = 20f
        const val TRANSFORM_EPSILON = 0.001f
    }
}

/** Serializes CallingCardStyle to fontId|weight|fontSize|AARRGGBB|blur with optional transform fields. */
object CallingCardStyleCodec {

    private const val SEPARATOR = "|"

    fun encode(style: CallingCardStyle): String = buildString {
        append(style.font.id).append(SEPARATOR)
        append(style.fontWeight).append(SEPARATOR)
        append(style.fontSizeSp).append(SEPARATOR)
        append(style.textColorArgb?.let { String.format(Locale.US, "%08X", it) }.orEmpty())
            .append(SEPARATOR)
        append(style.blurRadiusDp)
        if (style.hasCustomBackgroundTransform) {
            append(SEPARATOR)
            append(String.format(Locale.US, "%.4f", CallingCardTransformMath.sanitizeScale(style.bgScale)))
            append(SEPARATOR)
            append(String.format(Locale.US, "%.4f", CallingCardTransformMath.sanitizeOffset(style.bgOffsetX)))
            append(SEPARATOR)
            append(String.format(Locale.US, "%.4f", CallingCardTransformMath.sanitizeOffset(style.bgOffsetY)))
        }
    }

    fun decode(raw: String?): CallingCardStyle? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.split(SEPARATOR)
        val font = CallingCardFont.fromId(parts.getOrNull(0))
        val weight = parts.getOrNull(1)
            ?.toIntOrNull()
            ?.coerceIn(100, 900)
            ?: CallingCardStyle.DEFAULT_WEIGHT
        val size = parts.getOrNull(2)
            ?.toIntOrNull()
            ?.coerceIn(CallingCardStyle.MIN_FONT_SIZE_SP, CallingCardStyle.MAX_FONT_SIZE_SP)
            ?: CallingCardStyle.DEFAULT_FONT_SIZE_SP
        val color = parts.getOrNull(3)
            ?.takeIf { it.length == 8 }
            ?.let { hex -> runCatching { hex.toLong(16).toInt() }.getOrNull() }
        val blur = parts.getOrNull(4)
            ?.toIntOrNull()
            ?.coerceIn(0, CallingCardStyle.MAX_BLUR_DP)
            ?: 0
        val bgScale = parts.getOrNull(5)
            ?.toFloatOrNull()
            ?.takeIf { it.isFinite() }
            ?.coerceIn(CallingCardStyle.MIN_BG_SCALE, CallingCardStyle.MAX_BG_SCALE)
            ?.let { CallingCardTransformMath.normalizeZero(it) }
            ?: CallingCardStyle.DEFAULT_BG_SCALE
        val bgOffsetX = parts.getOrNull(6)
            ?.toFloatOrNull()
            ?.takeIf { it.isFinite() }
            ?.coerceIn(-CallingCardStyle.MAX_BG_OFFSET, CallingCardStyle.MAX_BG_OFFSET)
            ?.let { CallingCardTransformMath.normalizeZero(it) }
            ?: 0f
        val bgOffsetY = parts.getOrNull(7)
            ?.toFloatOrNull()
            ?.takeIf { it.isFinite() }
            ?.coerceIn(-CallingCardStyle.MAX_BG_OFFSET, CallingCardStyle.MAX_BG_OFFSET)
            ?.let { CallingCardTransformMath.normalizeZero(it) }
            ?: 0f
        return CallingCardStyle(
            font = font,
            fontWeight = weight,
            fontSizeSp = size,
            textColorArgb = color,
            blurRadiusDp = blur,
            bgScale = bgScale,
            bgOffsetX = bgOffsetX,
            bgOffsetY = bgOffsetY
        )
    }
}

/** Returns a soft text shadow to keep the contact name readable over a custom background. */
fun callingCardNameShadow(color: Color, hasBackground: Boolean): Shadow? {
    if (!hasBackground) return null
    val shadowColor = if (color.luminance() > 0.5f) {
        Color.Black.copy(alpha = 0.55f)
    } else {
        Color.White.copy(alpha = 0.55f)
    }
    return Shadow(
        color = shadowColor,
        offset = Offset(0f, 2f),
        blurRadius = 12f
    )
}

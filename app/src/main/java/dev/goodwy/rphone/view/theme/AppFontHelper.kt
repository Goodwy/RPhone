package dev.goodwy.rphone.view.theme

import android.graphics.Typeface
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import dev.goodwy.rphone.R
import java.io.File

object AppFontConstants {
    const val FONT_ID_SYSTEM = "system"
    const val FONT_ID_INTER = "inter"
    const val FONT_ID_LORA = "lora"
    const val FONT_ID_PLAYFAIR = "playfair"
    const val FONT_ID_MONO = "mono"
    const val FONT_ID_CAVEAT = "caveat"

    val OFL_1_1_LICENSE_TEXT = """
SIL OPEN FONT LICENSE Version 1.1 - 26 February 2007

PREAMBLE
The goals of the Open Font License (OFL) are to stimulate worldwide development of collaborative font projects, to support the font creation efforts of academic and linguistic communities, and to provide a free and open framework in which fonts may be shared and improved in partnership with others.

The OFL allows the licensed fonts to be used, studied, modified and redistributed freely as long as they are not sold by themselves. The fonts, including any derivative works, can be bundled, embedded, redistributed and/or sold with any software provided that any reserved names are not used by derivative works. The fonts and derivatives, however, cannot be released under any other type of license. The requirement for fonts to remain under this license does not apply to any document created using the fonts or their derivatives.

DEFINITIONS
"Font Software" refers to the set of files released by the Copyright Holder(s) under this license and clearly marked as such. This may include source files, build scripts and documentation.

"Reserved Font Name" refers to any names specified as such after the copyright statement(s).

"Original Version" refers to the collection of Font Software components as distributed by the Copyright Holder(s).

"Modified Version" refers to any derivative made by adding to, deleting, or substituting -- in part or in whole -- any of the components of the Original Version, by changing formats or by porting the Font Software to a new environment.

"Author" refers to any designer, engineer, programmer, technical writer or other person who contributed to the Font Software.

PERMISSION & CONDITIONS
Permission is hereby granted, free of charge, to any person obtaining a copy of the Font Software, to use, study, copy, merge, embed, modify, redistribute, and sell modified and unmodified copies of the Font Software, subject to the following conditions:

1) Neither the Font Software nor any of its individual components, in Original or Modified Versions, may be sold by itself.

2) Original or Modified Versions of the Font Software may be bundled, redistributed and/or sold with any software, provided that each copy contains the above copyright notice and this license. These can be included either as stand-alone text files, human-readable headers or in the appropriate machine-readable metadata fields within text or binary files as long as those fields can be easily viewed by the user.

3) No Modified Version of the Font Software may use the Reserved Font Name(s) unless explicit written permission is granted by the corresponding Copyright Holder. This restriction only applies to the primary font name as presented to the users.

4) The name(s) of the Copyright Holder(s) or the Author(s) of the Font Software shall not be used to promote, endorse or advertise any Modified Version, except to acknowledge the contribution(s) of the Copyright Holder(s) and the Author(s) or with their explicit written permission.

5) The Font Software, modified or unmodified, in part or in whole, must be distributed entirely under this license, and must not be distributed under any other license. The requirement for fonts to remain under this license does not apply to any document created using the Font Software.

TERMINATION
This license becomes null and void if any of the above conditions are not met.

DISCLAIMER
THE FONT SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO ANY WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT OF COPYRIGHT, PATENT, TRADEMARK, OR OTHER RIGHT. IN NO EVENT SHALL THE COPYRIGHT HOLDER BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, INCLUDING ANY GENERAL, SPECIAL, INDIRECT, INCIDENTAL, OR CONSEQUENTIAL DAMAGES, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF THE USE OR INABILITY TO USE THE FONT SOFTWARE OR FROM OTHER DEALINGS IN THE FONT SOFTWARE.
""".trimIndent()
}

@OptIn(ExperimentalTextApi::class)
val InterFontFamily = FontFamily(
    Font(R.font.calling_card_inter,  FontWeight.Light, variationSettings = FontVariation.Settings(FontVariation.weight(300))),   // 300
    Font(R.font.calling_card_inter,  FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),   // 400
    Font(R.font.calling_card_inter,   FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),   // 500
    Font(R.font.calling_card_inter, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))), // 600
    Font(R.font.calling_card_inter,     FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),      // 700
    Font(R.font.calling_card_inter,     FontWeight.ExtraBold, variationSettings = FontVariation.Settings(FontVariation.weight(800)))      // 800
)

@OptIn(ExperimentalTextApi::class)
val LoraFontFamily = FontFamily(
    Font(R.font.calling_card_lora,  FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),    // 400
    Font(R.font.calling_card_lora,   FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),    // 500
    Font(R.font.calling_card_lora, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),  // 600
    Font(R.font.calling_card_lora,     FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),       // 700
)

@OptIn(ExperimentalTextApi::class)
val PlayfairFontFamily = FontFamily(
//    Font(R.font.calling_card_playfair,  FontWeight.Light, variationSettings = FontVariation.Settings(FontVariation.weight(300))),   // 300
    Font(R.font.calling_card_playfair,   FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),   // 400
    Font(R.font.calling_card_playfair,    FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),   // 500
    Font(R.font.calling_card_playfair,  FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))), // 600
    Font(R.font.calling_card_playfair,      FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),      // 700
    Font(R.font.calling_card_playfair,     FontWeight.ExtraBold, variationSettings = FontVariation.Settings(FontVariation.weight(800)))      // 800
)

@OptIn(ExperimentalTextApi::class)
val MonoFontFamily = FontFamily(
    Font(R.font.calling_card_mono,  FontWeight.Light, variationSettings = FontVariation.Settings(FontVariation.weight(300))),   // 300
    Font(R.font.calling_card_mono,  FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),   // 400
    Font(R.font.calling_card_mono,   FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),   // 500
    Font(R.font.calling_card_mono,  FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))), // 600
    Font(R.font.calling_card_mono,     FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),      // 700
    Font(R.font.calling_card_mono,     FontWeight.ExtraBold, variationSettings = FontVariation.Settings(FontVariation.weight(800))),      // 800
)

@OptIn(ExperimentalTextApi::class)
val CaveatFontFamily = FontFamily(
    Font(R.font.calling_card_caveat, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),  // 400
    Font(R.font.calling_card_caveat,  FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),  // 500
    Font(R.font.calling_card_caveat, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))), // 600
    Font(R.font.calling_card_caveat,    FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700)))     // 700
)

data class AppFontItem(
    val id: String,
    val name: String,
    val styleTag: String,
    val designer: String,
    val about: String,
    val upstreamUrl: String,
    val copyrightNotice: String,
    val licenseName: String,
    val licenseText: String,
    val fontFamily: FontFamily
)

val BuiltInAppFonts: List<AppFontItem> = listOf(
    AppFontItem(
        id = AppFontConstants.FONT_ID_SYSTEM,
        name = "System (Default)",
        styleTag = "Default Android Typeface",
        designer = "Google / Device Manufacturer",
        about = "The default typography provided by your device's operating system.",
        upstreamUrl = "https://source.android.com",
        copyrightNotice = "Android Open Source Project / Device System",
        licenseName = "Apache License 2.0 / System Default",
        licenseText = "Standard Android open source system typeface provided by your operating system.",
        fontFamily = FontFamily.Default
    ),
    AppFontItem(
        id = AppFontConstants.FONT_ID_INTER,
        name = "Inter",
        styleTag = "Screen-optimized UI sans-serif",
        designer = "Rasmus Andersson",
        about = """
Inter is a variable font family carefully crafted & designed for computer screens.

Inter features a tall x-height to aid in readability of mixed-case and lower-case text. Several OpenType features are provided as well, like contextual alternates that adjusts punctuation depending on the shape of surrounding glyphs, slashed zero for when you need to disambiguate "0" from "o", tabular numbers, etc.

The Inter project is led by Rasmus Andersson, a Swedish maker–of–software living in San Francisco. To contribute, see github.com/rsms/inter
        """.trimIndent(),
        upstreamUrl = "https://fonts.google.com/specimen/Inter",
        copyrightNotice = "Copyright 2020 The Inter Project Authors (https://github.com/rsms/inter)",
        licenseName = "SIL Open Font License, Version 1.1",
        licenseText = AppFontConstants.OFL_1_1_LICENSE_TEXT,
        fontFamily = InterFontFamily
    ),
    AppFontItem(
        id = AppFontConstants.FONT_ID_LORA,
        name = "Lora",
        styleTag = "Contemporary serif for body text",
        designer = "Cyreal",
        about = """
Lora is a well-balanced contemporary serif with roots in calligraphy. It is a text typeface with moderate contrast well suited for body text.

A paragraph set in Lora will make a memorable appearance because of its brushed curves in contrast with driving serifs. The overall typographic voice of Lora perfectly conveys the mood of a modern-day story, or an art essay.

Technically Lora is optimised for screen appearance, and works equally well in print.

In March 2019, the family has been updated to a variable font family.

To contribute, see github.com/cyrealtype/Lora-Cyrillic.
        """.trimIndent(),
        upstreamUrl = "https://fonts.google.com/specimen/Lora",
        copyrightNotice = "Copyright 2011 The Lora Project Authors (https://github.com/cyrealtype/Lora-Cyrillic), with Reserved Font Name \"Lora\".",
        licenseName = "SIL Open Font License, Version 1.1",
        licenseText = AppFontConstants.OFL_1_1_LICENSE_TEXT,
        fontFamily = LoraFontFamily
    ),
    AppFontItem(
        id = AppFontConstants.FONT_ID_PLAYFAIR,
        name = "Playfair",
        styleTag = "High-contrast elegant display",
        designer = "Claus Eggers Sørensen",
        about = """
Playfair is well suited for general purpose typesetting. Playfair can be interpolated in three dimensions: Width, Weight and Optical Size.

The optical size axis is the most extreme of the axes. Along that axis you can seamlessly change the letterforms from the extremely small Agate (5pt) to the extremely big Needlepoint (1200pt). The Agate has a very low contrast between the thickest and thinnest parts of its strokes, in fact the contrast is even slightly negative, meaning the the horisontal strokes are heavier than the vertical strokes. At the other end the Needlepoint is as high contrast as practically possible. The thinnest strokes are but a single unit wide, meaning that if you were to typeset in 1000 points using a Needlepoint weight, the resulting thinnest strokes would be one point wide. The weight axis adds a second dimension by allowing you to seamlessly change from a light regular to a dark black.

An update in June 2023 slightly modifies the width axis, giving the text a narrower appearance.

In February 2025, a glyphset update improves the language support by adding African.

To contribute, see github.com/googlefonts/Playfair.
        """.trimIndent(),
        upstreamUrl = "https://fonts.google.com/specimen/Playfair",
        copyrightNotice = "Copyright 2005 The Playfair Project Authors (https://github.com/googlefonts/Playfair)",
        licenseName = "SIL Open Font License, Version 1.1",
        licenseText = AppFontConstants.OFL_1_1_LICENSE_TEXT,
        fontFamily = PlayfairFontFamily
    ),
    AppFontItem(
        id = AppFontConstants.FONT_ID_MONO,
        name = "JetBrains Mono",
        styleTag = "Monospaced font for developers",
        designer = "JetBrains, Philipp Nurullin, Konstantin Bulenkov",
        about = """
JetBrains Mono is a typeface made for the specific needs of developers. Find more informations about font features, design and language support on www.jetbrains.com/.

JetBrains Mono is designed by Philipp Nurullin and Konstantin Bulenkov. To contribute, see github.com/JetBrains/JetBrainsMono
        """.trimIndent(),
        upstreamUrl = "https://fonts.google.com/specimen/JetBrains+Mono",
        copyrightNotice = "Copyright 2020 The JetBrains Mono Project Authors (https://github.com/JetBrains/JetBrainsMono)",
        licenseName = "SIL Open Font License, Version 1.1",
        licenseText = AppFontConstants.OFL_1_1_LICENSE_TEXT,
        fontFamily = MonoFontFamily
    ),
    AppFontItem(
        id = AppFontConstants.FONT_ID_CAVEAT,
        name = "Caveat",
        styleTag = "Casual handwritten script font",
        designer = "Impallari Type",
        about = """
Caveat is a handwriting type family designed by Pablo Impallari. It is designed for both short annotations and body text usage. For a different style, there is also a sister family, Caveat Brush

The fonts have OpenType features that enable the letters to have slight variations according to their occurrence within a word, for a natural handwritten feel.

The Caveat project was commissioned by Google from Impallari Type, a type design foundry in Rosario, Argentina. To contribute, see github.com/googlefonts/caveat

Updated June 2019 to v1.500: Adding extended Cyrillic, by Cyreal, a type design foundry in Moscow, Russia.
        """.trimIndent(),
        upstreamUrl = "https://fonts.google.com/specimen/Caveat",
        copyrightNotice = "Copyright 2014 The Caveat Project Authors (https://github.com/googlefonts/caveat)\n",
        licenseName = "SIL Open Font License, Version 1.1",
        licenseText = AppFontConstants.OFL_1_1_LICENSE_TEXT,
        fontFamily = CaveatFontFamily
    )
)

object AppFontHelper {
    fun resolveFontFamily(fontKeyOrPath: String?): FontFamily {
        if (fontKeyOrPath.isNullOrEmpty() || fontKeyOrPath == AppFontConstants.FONT_ID_SYSTEM) {
            return FontFamily.Default
        }
        return when (fontKeyOrPath) {
            AppFontConstants.FONT_ID_INTER -> InterFontFamily
            AppFontConstants.FONT_ID_LORA -> LoraFontFamily
            AppFontConstants.FONT_ID_PLAYFAIR -> PlayfairFontFamily
            AppFontConstants.FONT_ID_MONO -> MonoFontFamily
            AppFontConstants.FONT_ID_CAVEAT -> CaveatFontFamily
            else -> {
                val file = File(fontKeyOrPath)
                if (file.exists()) {
                    try {
                        FontFamily(Typeface.createFromFile(file))
                    } catch (_: Exception) {
                        FontFamily.Default
                    }
                } else {
                    FontFamily.Default
                }
            }
        }
    }

    fun getFontDisplayName(fontKeyOrPath: String?): String {
        if (fontKeyOrPath.isNullOrEmpty() || fontKeyOrPath == AppFontConstants.FONT_ID_SYSTEM) {
            return "System (Default)"
        }
        return when (fontKeyOrPath) {
            AppFontConstants.FONT_ID_INTER -> "Playwrite USA Modern"
            AppFontConstants.FONT_ID_LORA -> "Comfortaa"
            AppFontConstants.FONT_ID_PLAYFAIR -> "Patrick Hand"
            AppFontConstants.FONT_ID_MONO -> "Gochi Hand"
            AppFontConstants.FONT_ID_CAVEAT -> "Advent Pro"
            else -> {
                val file = File(fontKeyOrPath)
                if (file.exists()) {
                    "Custom (${file.name})"
                } else {
                    "System (Default)"
                }
            }
        }
    }
}

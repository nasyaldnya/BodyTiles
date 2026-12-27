package io.github.nasyaldnya.bodytiles.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import io.github.nasyaldnya.bodytiles.R
import io.github.nasyaldnya.bodytiles.design.Palette
import io.github.nasyaldnya.bodytiles.design.Palettes
import io.github.nasyaldnya.bodytiles.metrics.Level

/** Screen colours derived from the chosen material, shared with the cards drawn by the renderer. */
data class Ink(val dark: Boolean, val screen: Color, val card: Color, val raised: Color, val foreground: Color, val muted: Color, val accent: Color, val onAccent: Color, val danger: Color) {
    fun family(role: String) = parse((if (dark) Palettes.familyDark else Palettes.familyLight).getValue(role))
    fun level(level: Level) = parse(Palettes.level(level.role, dark))
}

val LocalInk = staticCompositionLocalOf<Ink> { error("No theme") }
val LocalPaletteId = staticCompositionLocalOf { "graphite" }

fun parse(hex: String) = Color(android.graphics.Color.parseColor(hex))
private fun hex(color: Int) = "#%06X".format(0xFFFFFF and color)
private fun mix(a: String, b: String, share: Float) =
    hex(ColorUtils.blendARGB(android.graphics.Color.parseColor(a), android.graphics.Color.parseColor(b), share))

/** Dashboard cards sit on a screen of the same material, so they are lifted one step from it. */
fun Palette.lifted(): Palette = copy(
    dark = dark + mapOf(
        "background" to mix(dark.getValue("background"), dark.getValue("surface"), 0.55f),
        "surface" to mix(dark.getValue("surface"), dark.getValue("foreground"), 0.05f),
    ),
    light = light + mapOf("surface" to mix(light.getValue("background"), light.getValue("surface"), 0.25f)),
)

fun palette(id: String) = Palettes.all.firstOrNull { it.id == id } ?: Palettes.graphite

@OptIn(ExperimentalTextApi::class)
private fun face(weight: Int) = Font(R.font.readex_pro, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
val Readex = FontFamily(face(300), face(400), face(500), face(600))

@Composable
fun GTheme(paletteId: String, dark: Boolean, content: @Composable () -> Unit) {
    val p = palette(paletteId)
    val c = if (dark) p.dark else p.light
    val lifted = p.lifted().let { if (dark) it.dark else it.light }
    val ink = Ink(
        dark = dark,
        screen = parse(c.getValue(if (dark) "background" else "surface")),
        card = parse(lifted.getValue("background")),
        raised = parse(if (dark) lifted.getValue("surface") else mix(c.getValue("surface"), c.getValue("foreground"), 0.06f)),
        foreground = parse(c.getValue("foreground")), muted = parse(c.getValue("muted")), accent = parse(c.getValue("accent")),
        onAccent = parse(c.getValue("background")), danger = parse(if (dark) "#FF8A8A" else "#B3261E"),
    )
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = ink.accent, onPrimary = ink.onAccent, background = ink.screen, onBackground = ink.foreground, surface = ink.card, onSurface = ink.foreground,
        surfaceContainerHigh = ink.card, surfaceContainerLow = ink.card, surfaceContainer = ink.card, surfaceContainerHighest = ink.raised,
        surfaceVariant = ink.raised, onSurfaceVariant = ink.muted, outline = ink.muted, outlineVariant = ink.raised, error = ink.danger,
        secondaryContainer = ink.raised, onSecondaryContainer = ink.foreground,
    )
    // Chinese and Japanese draw many shared characters differently, so text must know its language.
    val language = LocaleList(LocalConfiguration.current.locales[0].toLanguageTag())
    fun style(size: Int, line: Int, weight: Int) = TextStyle(fontFamily = Readex, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight), localeList = language)
    val type = Typography(
        // Titles break between phrases, so a Japanese word is not left with one letter on the next line.
        displaySmall = style(34, 44, 300).copy(lineBreak = LineBreak.Heading), headlineMedium = style(27, 37, 400).copy(lineBreak = LineBreak.Heading), headlineSmall = style(22, 32, 500).copy(lineBreak = LineBreak.Heading), titleLarge = style(19, 28, 500),
        titleMedium = style(16, 24, 500), titleSmall = style(14, 21, 500), bodyLarge = style(16, 26, 400), bodyMedium = style(14, 22, 400),
        bodySmall = style(12, 19, 400), labelLarge = style(14, 20, 500), labelMedium = style(12, 17, 500), labelSmall = style(11, 16, 500),
    )
    CompositionLocalProvider(LocalInk provides ink, LocalPaletteId provides p.id) {
        MaterialTheme(colorScheme = scheme, typography = type, shapes = Shapes(medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(26.dp), extraLarge = RoundedCornerShape(30.dp)), content = content)
    }
}

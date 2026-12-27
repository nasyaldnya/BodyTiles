package io.github.nasyaldnya.bodytiles.design

import androidx.annotation.StringRes
import io.github.nasyaldnya.bodytiles.R

data class Palette(val id: String, @StringRes val name: Int, val light: Map<String, String>, val dark: Map<String, String>)

/** Curated materials. Surfaces stay quiet so that each metric family keeps one readable hue. */
object Palettes {
    val roles = listOf("background", "surface", "foreground", "muted", "accent")

    /** Family hues, used when a theme does not override them. */
    val familyLight = mapOf(
        "energy" to "#0B7F6B", "move" to "#B4530A", "heart" to "#C2314B", "night" to "#4B4FC4",
        "recovery" to "#7A3FB0", "calm" to "#1F6FA8", "body" to "#5E6B1E",
    )
    val familyDark = mapOf(
        "energy" to "#5FE0C0", "move" to "#FFB067", "heart" to "#FF7F8E", "night" to "#9AA2FF",
        "recovery" to "#CFA0FF", "calm" to "#7CC4F5", "body" to "#CBD97A",
    )

    /** Best to worst. Kept apart from the family hues so that a level never looks like a family. */
    private val levelLight = mapOf("level1" to "#1F6FA8", "level2" to "#2E7D4F", "level3" to "#B4530A", "level4" to "#C0262D")
    private val levelDark = mapOf("level1" to "#7CC4F5", "level2" to "#7FD8A0", "level3" to "#FFB067", "level4" to "#FF7474")
    fun level(role: String, dark: Boolean): String = (if (dark) levelDark else levelLight).getValue(role)

    private fun colors(background: String, surface: String, foreground: String, muted: String, accent: String) =
        roles.zip(listOf(background, surface, foreground, muted, accent)).toMap()

    val graphite = Palette(
        "graphite", R.string.palette_graphite,
        light = colors("#FBFAF7", "#EFEDE7", "#17181A", "#62656B", "#17181A"),
        dark = colors("#131416", "#212327", "#F5F3EE", "#9A9DA5", "#F5F3EE"),
    )
    val sand = Palette(
        "sand", R.string.palette_sand,
        light = colors("#F6EDDF", "#EADDC8", "#2B2118", "#735F4B", "#9A4B12"),
        dark = colors("#1E1812", "#31281E", "#F8EDDD", "#B7A48E", "#F2B36B"),
    )
    val abyss = Palette(
        "abyss", R.string.palette_abyss,
        light = colors("#E9F3F1", "#D5E6E3", "#0C2A2A", "#486866", "#0A6E66"),
        dark = colors("#071D1F", "#10302F", "#E8F7F3", "#86ABA7", "#6FE3CB"),
    )
    val dusk = Palette(
        "dusk", R.string.palette_dusk,
        light = colors("#F2EFF8", "#E2DDF0", "#211A36", "#665C82", "#5A3FA8"),
        dark = colors("#17122A", "#282040", "#F3EEFF", "#A79DC6", "#C3A8FF"),
    )
    val rose = Palette(
        "rose", R.string.palette_rose,
        light = colors("#FAEFEC", "#F0DDD8", "#331A1C", "#7E5B5B", "#A83A48"),
        dark = colors("#241315", "#3A2124", "#FFEEEA", "#C2A09E", "#FF9C95"),
    )
    val oled = Palette(
        "oled", R.string.palette_oled,
        light = colors("#FFFFFF", "#F0F0F0", "#000000", "#5C5C5C", "#000000"),
        dark = colors("#000000", "#161616", "#FFFFFF", "#969696", "#FFFFFF"),
    )
    val all = listOf(graphite, sand, abyss, dusk, rose, oled)

    fun resolve(theme: Theme, dark: Boolean, role: String): String {
        val colors = if (dark) theme.dark else theme.light
        val family = if (dark) familyDark else familyLight
        val base = if (dark) graphite.dark else graphite.light
        return colors[role] ?: family[role] ?: base[role] ?: base.getValue("foreground")
    }
}

package io.cleannotes.app

import androidx.compose.material3.ColorScheme


import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.Wallpapers
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.platform.LocalContext
import android.os.Build
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.json.JSONObject
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties

// From src/styles/tokens.css. Translucent tokens are pre-blended over --list, the note page's background.
// Roles the web has no token for (error, tertiary from --mark) are picked to pass 4.5:1 on their containers.
val Day = lightColorScheme(
    primary = Color(0xFFB5391B), // --accent
    onPrimary = Color(0xFFFFF9F5), // --accent-ink
    primaryContainer = Color(0xFFEEDFD5), // --accent-soft
    onPrimaryContainer = Color(0xFF8A2A12),
    inversePrimary = Color(0xFFF0805F),
    secondary = Color(0xFF57514A), // --ink-2
    onSecondary = Color(0xFFFFF9F5),
    secondaryContainer = Color(0xFFEEDFD5),
    onSecondaryContainer = Color(0xFF211E1A),
    tertiary = Color(0xFF6E5508),
    onTertiary = Color(0xFFFFF9F5),
    tertiaryContainer = Color(0xFFF5E2A0), // --mark
    onTertiaryContainer = Color(0xFF2D2505), // --mark-ink
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    background = Color(0xFFF4F1EA), // --list
    onBackground = Color(0xFF211E1A), // --ink
    surface = Color(0xFFF4F1EA),
    onSurface = Color(0xFF211E1A),
    surfaceVariant = Color(0xFFECE8DF), // --rail
    onSurfaceVariant = Color(0xFF57514A), // --ink-2
    surfaceTint = Color(0xFFB5391B),
    inverseSurface = Color(0xFF2A2825),
    inverseOnSurface = Color(0xFFECE7DD),
    surfaceBright = Color(0xFFFBF9F5),
    surfaceDim = Color(0xFFE4DFD4), // --pdf-bg
    surfaceContainerLowest = Color(0xFFFFFEFB),
    surfaceContainerLow = Color(0xFFECE8DF), // --rail
    surfaceContainer = Color(0xFFFBF9F5), // --paper
    surfaceContainerHigh = Color(0xFFFFFEFB), // --raised
    surfaceContainerHighest = Color(0xFFFFFEFB),
    outline = Color(0xFF8E887F), // --ink-3 lightened: 3:1 for borders, which --line-strong is not
    outlineVariant = Color(0xFFDDDAD3), // --line
    scrim = Color(0xFF000000),
)

val Night = darkColorScheme(
    primary = Color(0xFFF0805F),
    onPrimary = Color(0xFF1E0F09),
    primaryContainer = Color(0xFF382720),
    onPrimaryContainer = Color(0xFFF7B39C),
    inversePrimary = Color(0xFFB5391B),
    secondary = Color(0xFFB3AC9F),
    onSecondary = Color(0xFF181715),
    secondaryContainer = Color(0xFF382720),
    onSecondaryContainer = Color(0xFFECE7DD),
    tertiary = Color(0xFFE0B64A),
    onTertiary = Color(0xFF2D2505),
    tertiaryContainer = Color(0xFF544725), // --mark over --list
    onTertiaryContainer = Color(0xFFF6E9C6), // --mark-ink
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    background = Color(0xFF181715),
    onBackground = Color(0xFFECE7DD),
    surface = Color(0xFF181715),
    onSurface = Color(0xFFECE7DD),
    surfaceVariant = Color(0xFF2A2825),
    onSurfaceVariant = Color(0xFFB3AC9F),
    surfaceTint = Color(0xFFF0805F),
    inverseSurface = Color(0xFFECE7DD),
    inverseOnSurface = Color(0xFF211E1A),
    surfaceBright = Color(0xFF2A2825),
    surfaceDim = Color(0xFF121110),
    surfaceContainerLowest = Color(0xFF121110),
    surfaceContainerLow = Color(0xFF121110),
    surfaceContainer = Color(0xFF1E1C1A),
    surfaceContainerHigh = Color(0xFF2A2825),
    surfaceContainerHighest = Color(0xFF2A2825),
    outline = Color(0xFF6F6A62),
    outlineVariant = Color(0xFF2B2A27),
    scrim = Color(0xFF000000),
)

/** The resolved Settings choices, for the note page as well as the native screens. */
val LocalDark = staticCompositionLocalOf { false }
val LocalWebFonts = staticCompositionLocalOf { true }

// Commissioner is the web's UI font; one variable file covers every weight.
@OptIn(ExperimentalTextApi::class)
private fun commissioner(weight: Int) = Font(R.font.commissioner, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
private val Commissioner = FontFamily(commissioner(400), commissioner(500), commissioner(600), commissioner(700))

private fun Typography.withFamily(f: FontFamily) = copy(
    displayLarge = displayLarge.copy(fontFamily = f), displayMedium = displayMedium.copy(fontFamily = f), displaySmall = displaySmall.copy(fontFamily = f),
    headlineLarge = headlineLarge.copy(fontFamily = f), headlineMedium = headlineMedium.copy(fontFamily = f), headlineSmall = headlineSmall.copy(fontFamily = f),
    titleLarge = titleLarge.copy(fontFamily = f), titleMedium = titleMedium.copy(fontFamily = f), titleSmall = titleSmall.copy(fontFamily = f),
    bodyLarge = bodyLarge.copy(fontFamily = f), bodyMedium = bodyMedium.copy(fontFamily = f), bodySmall = bodySmall.copy(fontFamily = f),
    labelLarge = labelLarge.copy(fontFamily = f), labelMedium = labelMedium.copy(fontFamily = f), labelSmall = labelSmall.copy(fontFamily = f),
    displayLargeEmphasized = displayLargeEmphasized.copy(fontFamily = f), displayMediumEmphasized = displayMediumEmphasized.copy(fontFamily = f), displaySmallEmphasized = displaySmallEmphasized.copy(fontFamily = f),
    headlineLargeEmphasized = headlineLargeEmphasized.copy(fontFamily = f), headlineMediumEmphasized = headlineMediumEmphasized.copy(fontFamily = f), headlineSmallEmphasized = headlineSmallEmphasized.copy(fontFamily = f),
    titleLargeEmphasized = titleLargeEmphasized.copy(fontFamily = f), titleMediumEmphasized = titleMediumEmphasized.copy(fontFamily = f), titleSmallEmphasized = titleSmallEmphasized.copy(fontFamily = f),
    bodyLargeEmphasized = bodyLargeEmphasized.copy(fontFamily = f), bodyMediumEmphasized = bodyMediumEmphasized.copy(fontFamily = f), bodySmallEmphasized = bodySmallEmphasized.copy(fontFamily = f),
    labelLargeEmphasized = labelLargeEmphasized.copy(fontFamily = f), labelMediumEmphasized = labelMediumEmphasized.copy(fontFamily = f), labelSmallEmphasized = labelSmallEmphasized.copy(fontFamily = f),
)
private val WebType = Typography().withFamily(Commissioner)
private val PhoneType = Typography()

// medium is the note card, large the menus.
val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun CleanTheme(app: App, content: @Composable () -> Unit) {
    val theme by app.theme.collectAsState()
    val webFonts by app.webFonts.collectAsState()
    val wallpaper by app.wallpaperColors.collectAsState()
    val dark = when (theme) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    SheafTheme(dark, webFonts, wallpaper, content)
}

@Composable
fun SheafTheme(dark: Boolean, webFonts: Boolean = true, wallpaper: Boolean = false, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val colors = when {
        wallpaper && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> Night
        else -> Day
    }
    CompositionLocalProvider(LocalDark provides dark, LocalWebFonts provides webFonts) {
        MaterialExpressiveTheme(
            colorScheme = colors,
            motionScheme = MotionScheme.expressive(),
            shapes = AppShapes,
            typography = if (webFonts) WebType else PhoneType,
            content = content,
        )
    }
}

class NoteHue(val id: String, val label: String, val h: Float, val gray: Boolean = false)
class NotePalette(val id: String, val label: String, val lightS: Float, val lightL: Float, val darkS: Float, val darkL: Float)

// From src/lib/colors.ts.
val NoteHues = listOf(
    NoteHue("rose", "Rose", 345f), NoteHue("red", "Red", 5f), NoteHue("orange", "Orange", 24f), NoteHue("amber", "Amber", 42f),
    NoteHue("lime", "Lime", 80f), NoteHue("green", "Green", 130f), NoteHue("teal", "Teal", 172f), NoteHue("cyan", "Cyan", 195f),
    NoteHue("blue", "Blue", 215f), NoteHue("indigo", "Indigo", 240f), NoteHue("violet", "Violet", 268f), NoteHue("gray", "Gray", 40f, gray = true),
)
val NotePalettes = listOf(
    NotePalette("soft", "Soft", .70f, .92f, .25f, .18f),
    NotePalette("vivid", "Vivid", .80f, .82f, .45f, .24f),
    NotePalette("deep", "Deep", .65f, .70f, .55f, .28f),
)

/** The shade of a preset for the current theme; null for no color or an id this version doesn't know. */
fun noteColor(id: String?, dark: Boolean): Color? {
    if (id == null) return null
    val palette = NotePalettes.find { id.startsWith("${it.id}-") } ?: return null
    val hue = NoteHues.find { it.id == id.removePrefix("${palette.id}-") } ?: return null
    val s = (if (dark) palette.darkS else palette.lightS) * (if (hue.gray) .15f else 1f)
    return Color.hsl(hue.h, s, if (dark) palette.darkL else palette.lightL)
}

/** On a note color, secondary text, borders and accents take the ink, as only that stays readable on all of them. */
@Composable
fun OnNoteColor(colored: Boolean, content: @Composable () -> Unit) {
    if (!colored) return content()
    val c = MaterialTheme.colorScheme
    MaterialTheme(c.copy(onSurfaceVariant = c.onSurface, outline = c.onSurface, primary = c.onSurface, onPrimary = c.surface, error = c.onErrorContainer), content = content)
}

/** The wallpaper's colors as the note page's CSS variables; see tokens.android.css. */
fun editorColors(c: ColorScheme): JSONObject {
    val css = { color: Color -> "#%06x".format(color.toArgb() and 0xFFFFFF) }
    val share = { color: Color, percent: Int -> "color-mix(in srgb, ${css(color)} $percent%, transparent)" }
    return JSONObject()
        .put("--rail", css(c.surfaceContainerLow)).put("--list", css(c.background)).put("--paper", css(c.surfaceContainer)).put("--raised", css(c.surfaceContainerHigh))
        .put("--ink", css(c.onSurface)).put("--ink-2", css(c.onSurfaceVariant)).put("--ink-3", css(c.onSurfaceVariant))
        .put("--accent", css(c.primary)).put("--accent-ink", css(c.onPrimary)).put("--accent-soft", share(c.primary, 12))
        .put("--line", share(c.onSurface, 11)).put("--line-strong", share(c.onSurface, 22)).put("--line-control", css(c.outline))
        .put("--hover", share(c.onSurface, 6)).put("--active", share(c.onSurface, 10)).put("--code-bg", share(c.onSurface, 7))
        .put("--mark", css(c.tertiaryContainer)).put("--mark-ink", css(c.onTertiaryContainer)).put("--glow", "transparent")
}

/** Every menu in the app: large rounded corners and roomy rows. */
@Composable
fun Menu(expanded: Boolean, onDismiss: () -> Unit, properties: PopupProperties = PopupProperties(focusable = true), content: @Composable ColumnScope.() -> Unit) =
    DropdownMenu(
        expanded, onDismiss, properties = properties, shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.background, content = content,
    )

@Composable
fun MenuItem(text: String, onClick: () -> Unit, icon: Int? = null, checked: Boolean = false) = DropdownMenuItem(
    text = { Text(text, style = MaterialTheme.typography.bodyLarge) },
    onClick = onClick,
    modifier = Modifier.heightIn(min = 52.dp),
    leadingIcon = icon?.let { { Icon(painterResource(it), null, Modifier.size(20.dp)) } },
    trailingIcon = if (checked) { { Icon(painterResource(R.drawable.ic_check), "Selected", Modifier.size(20.dp)) } } else null,
    contentPadding = PaddingValues(horizontal = 24.dp),
)

@Composable
private fun ThemeSample() = Surface {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Headline emphasized", style = MaterialTheme.typography.headlineSmallEmphasized)
        Text("Body text on surface", style = MaterialTheme.typography.bodyLarge)
        Text("Secondary text", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {}, shapes = ButtonDefaults.shapes()) { Text("Primary") }
            FilledTonalButton(onClick = {}, shapes = ButtonDefaults.shapes()) { Text("Tonal") }
            OutlinedButton(onClick = {}, shapes = ButtonDefaults.shapes()) { Text("Outline") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val c = MaterialTheme.colorScheme
            listOf(c.primaryContainer, c.secondaryContainer, c.tertiaryContainer, c.errorContainer, c.surfaceContainerLow, c.surfaceContainer, c.surfaceContainerHigh)
                .forEach { Box(Modifier.size(28.dp).background(it, MaterialTheme.shapes.small)) }
        }
    }
}

@Preview(name = "Theme light")
@Composable
private fun ThemeLight() = SheafTheme(dark = false) { ThemeSample() }

@Preview(name = "Theme dark")
@Composable
private fun ThemeDark() = SheafTheme(dark = true) { ThemeSample() }

@Preview(name = "Theme dynamic", wallpaper = Wallpapers.BLUE_DOMINATED_EXAMPLE)
@Composable
private fun ThemeDynamic() = SheafTheme(dark = false, wallpaper = true) { ThemeSample() }

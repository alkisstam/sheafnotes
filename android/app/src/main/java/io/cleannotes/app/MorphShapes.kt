package io.cleannotes.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.Wallpapers
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph

// Built once: a Morph matches up two polygons' features, which is too slow to redo per frame.
/** Toggle buttons: round when off, squircle when on. */
val ToggleMorph by lazy { Morph(MaterialShapes.Circle, MaterialShapes.Square) }
/** Select and done ticks. */
val TickMorph by lazy { Morph(MaterialShapes.Circle, MaterialShapes.Cookie4Sided) }
/** The picked day in a calendar. */
val DayMorph by lazy { Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided) }

/** [morph] at [progress] (0 = start shape, 1 = end shape), scaled to the box. Equal values reuse the outline. */
data class MorphShape(val morph: Morph, val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = morph.toPath(progress)
        path.transform(Matrix().apply { scale(size.width, size.height) })
        return Outline.Generic(path)
    }
}

@Composable
private fun MorphSamples() = Surface {
    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(ToggleMorph, TickMorph, DayMorph).forEach { m ->
            listOf(0f, .5f, 1f).forEach { p -> Box(Modifier.size(32.dp).clip(MorphShape(m, p)).background(MaterialTheme.colorScheme.primary)) }
        }
    }
}

@Preview(name = "Morphs light")
@Composable
private fun MorphsLight() = SheafTheme(dark = false) { MorphSamples() }

@Preview(name = "Morphs dark")
@Composable
private fun MorphsDark() = SheafTheme(dark = true) { MorphSamples() }

@Preview(name = "Morphs dynamic", wallpaper = Wallpapers.GREEN_DOMINATED_EXAMPLE)
@Composable
private fun MorphsDynamic() = SheafTheme(dark = false, wallpaper = true) { MorphSamples() }

/** Fills or strokes [morph] at [progress] across the whole draw area; call from a draw block so animation skips recomposition. */
fun DrawScope.drawMorph(morph: Morph, progress: Float, color: Color, style: DrawStyle = Fill) {
    val path = morph.toPath(progress)
    path.transform(Matrix().apply { scale(size.width, size.height) })
    drawPath(path, color, style = style)
}

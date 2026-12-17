package app.ascend.calisthenics.ui

import androidx.compose.ui.res.imageResource
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val TAU = (2 * PI).toFloat()

// ================================================================ Background: night sky, moon, sakura

@Composable
fun AmbientBackground(modifier: Modifier = Modifier, tint: Color = Accent) {
    val clock = rememberTime(30)
    val petals = remember {
        val r = Random(7)
        List(12) { floatArrayOf(r.nextFloat(), r.nextFloat(), (1 + r.nextInt(2)).toFloat(), r.nextFloat(), 0.6f + r.nextFloat() * 0.8f, (1 + r.nextInt(3)).toFloat()) }
    }
    val stars = remember { val r = Random(3); List(40) { floatArrayOf(r.nextFloat(), r.nextFloat() * 0.55f, r.nextFloat()) } }
    Box(modifier.fillMaxSize()) {
        // Static sky (illustration, centre-cropped): rendered once into a texture and reused every frame.
        val sky = ImageBitmap.imageResource(app.ascend.calisthenics.R.drawable.art_background)
        Canvas(Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) {
            val w = size.width; val h = size.height
            val k = maxOf(w / sky.width, h / sky.height)
            val dw = sky.width * k; val dh = sky.height * k
            drawImage(
                sky,
                dstOffset = androidx.compose.ui.unit.IntOffset(((w - dw) / 2).toInt(), ((h - dh) / 2).toInt()),
                dstSize = androidx.compose.ui.unit.IntSize(dw.toInt() + 1, dh.toInt() + 1),
                filterQuality = FilterQuality.Low,
            )
            // a touch of the rank colour and a darker bottom so panels stay readable
            drawRect(Brush.radialGradient(listOf(tint.copy(alpha = 0.18f), Color.Transparent), Offset(w * 0.8f, h * 0.1f), w * 0.6f))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Bg.copy(alpha = 0.55f)), h * 0.35f, h))
        }
        // Falling sakura: only this small layer redraws.
        val big = remember { petalPath(1f) }
        val small = remember { petalPath(0.5f) }
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            val w = size.width; val h = size.height
            val t = (clock.value % 24f) / 24f
            petals.forEach { p ->
                val f = (p[1] + t * p[2]) % 1f
                val y = f * (h + 80f) - 40f
                val x = p[0] * w + sin((t * p[5] + p[3]) * TAU) * 28.dp.toPx() - f * 60.dp.toPx()
                val r = 5.dp.toPx() * p[4]
                translate(x, y) {
                    rotate(degrees = t * p[5] * 360f + p[3] * 360f, pivot = Offset.Zero) {
                        scale(r, r, Offset.Zero) {
                            drawPath(big, Color(0xFFFFB7D5).copy(alpha = 0.75f))
                            drawPath(small, Color(0xFFFF8FC0).copy(alpha = 0.5f))
                        }
                    }
                }
            }
        }
    }
}

private fun petalPath(r: Float) = Path().apply {
    moveTo(0f, -r)
    quadraticTo(r * 0.95f, -r * 0.4f, r * 0.22f, r)
    lineTo(0f, r * 0.68f)
    lineTo(-r * 0.22f, r)
    quadraticTo(-r * 0.95f, -r * 0.4f, 0f, -r)
    close()
}

// ================================================================ Manga speed lines

@Composable
fun SpeedLines(color: Color, modifier: Modifier = Modifier, count: Int = 44, inner: Float = 0.42f) {
    val clock = rememberTime(12)
    Canvas(modifier.fillMaxSize().graphicsLayer()) {
        val seed = (clock.value * 12).toInt() // re-roll each tick: flickering manga lines
        val r = Random(seed + 11)
        val maxR = sqrt(size.width * size.width + size.height * size.height) / 2
        repeat(count) {
            val a = r.nextFloat() * TAU
            val spread = (0.004f + r.nextFloat() * 0.012f)
            val r0 = maxR * (inner + r.nextFloat() * 0.3f)
            val p = Path().apply {
                moveTo(center.x + cos(a) * r0, center.y + sin(a) * r0)
                lineTo(center.x + cos(a - spread) * maxR * 1.1f, center.y + sin(a - spread) * maxR * 1.1f)
                lineTo(center.x + cos(a + spread) * maxR * 1.1f, center.y + sin(a + spread) * maxR * 1.1f)
                close()
            }
            drawPath(p, color.copy(alpha = 0.35f + r.nextFloat() * 0.5f))
        }
    }
}

// ================================================================ Comic impact burst

fun DrawScope.starburst(c: Offset, rOuter: Float, rInner: Float, points: Int, fill: Color, outline: Color = Ink, seed: Int = 1, rotation: Float = 0f) {
    val r = Random(seed)
    val p = Path()
    for (i in 0 until points * 2) {
        val a = rotation + i * TAU / (points * 2)
        val rad = if (i % 2 == 0) rOuter * (0.85f + r.nextFloat() * 0.3f) else rInner
        val pt = Offset(c.x + cos(a) * rad, c.y + sin(a) * rad)
        if (i == 0) p.moveTo(pt.x, pt.y) else p.lineTo(pt.x, pt.y)
    }
    p.close()
    drawPath(p, outline, style = Stroke(rOuter * 0.12f, join = StrokeJoin.Miter))
    drawPath(p, fill)
}

@Composable
fun ImpactBurst(color: Color, modifier: Modifier = Modifier, seed: Int = 1) {
    Canvas(modifier) {
        val r = size.minDimension / 2
        starburst(center, r * 0.95f, r * 0.55f, 11, color, seed = seed)
        starburst(center, r * 0.6f, r * 0.38f, 9, Color.White, seed = seed + 1)
    }
}

// ================================================================ Rank emblem

@Composable
fun RankEmblem(letter: String, modifier: Modifier = Modifier, size: Dp = 84.dp) {
    val color = rankColor(letter)
    val inf = rememberInfiniteTransition(label = "emblem")
    val spin by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(14000, easing = LinearEasing)), label = "spin")
    val pulse by inf.animateFloat(0.6f, 1f, infiniteRepeatable(tween(1200), RepeatMode.Reverse), label = "pulse")
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = pulse }) {
            val r = this.size.minDimension / 2
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.5f), Color.Transparent), center, r), r)
        }
        Canvas(Modifier.fillMaxSize().graphicsLayer { rotationZ = spin }) {
            val r = this.size.minDimension / 2
            starburst(center, r * 0.95f, r * 0.72f, 12, color, seed = 5)
        }
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2
            drawCircle(Ink, r * 0.6f)
            drawCircle(color, r * 0.6f, style = Stroke(r * 0.07f))
        }
        AnimeText(letter, (size.value * 0.4f).sp, fill = Brush.verticalGradient(listOf(Color.White, color)), outlineWidth = 4.dp)
    }
}

// ================================================================ The hero

fun rankIntensity(letter: String) = when (letter) {
    "E" -> 0.3f; "D" -> 0.45f; "C" -> 0.6f; "B" -> 0.75f; "A" -> 0.9f; else -> 1f
}

/** An original anime hero bust with a power-up aura that grows with rank. */
@Composable
fun HeroView(letter: String, modifier: Modifier = Modifier) {
    val aura = rankColor(letter)
    val power = rankIntensity(letter)
    val clock = rememberTime(30)
    val heroImg = ImageBitmap.imageResource(app.ascend.calisthenics.R.drawable.art_hero)
    Canvas(modifier.graphicsLayer()) {
        val time = clock.value
        val t = (time % 3f) / 3f * TAU
        val ph = time % 4.2f
        val blink = if (ph in 3.9f..4.15f) 0.1f else 1f
        val w = size.width; val h = size.height; val cx = w / 2
        // --- aura flames
        val cy = h * 0.6f
        for (layer in 0..1) {
            val scale = if (layer == 0) 1f else 0.78f
            val p = Path()
            val n = 18
            for (i in 0..n) {
                val a = PI.toFloat() + i * PI.toFloat() / n // upper half + sides
                val base = Offset(cx + cos(a) * w * 0.36f * scale, cy + sin(a) * h * 0.42f * scale)
                val flick = 0.6f + 0.4f * sin(t * 3 + i * 1.7f + layer)
                val len = h * (0.06f + 0.14f * power) * flick * scale
                val dir = Offset(cos(a) * 0.6f, sin(a) * 0.6f - 0.8f)
                val tip = Offset(base.x + dir.x * len, base.y + dir.y * len)
                if (i == 0) p.moveTo(cx - w * 0.45f * scale, h) else p.lineTo(base.x, base.y)
                p.lineTo(tip.x, tip.y)
            }
            p.lineTo(cx + w * 0.45f * scale, h); p.close()
            drawPath(p, Brush.verticalGradient(listOf(aura.copy(alpha = if (layer == 0) 0.25f + 0.25f * power else 0.55f), lerpColor(aura, Color.White, 0.5f).copy(alpha = 0.15f)), 0f, h))
        }
        // rising sparks
        for (i in 0 until (6 + 10 * power).toInt()) {
            val f = ((t / TAU) * (1 + i % 3) + i * 0.137f) % 1f
            drawCircle(lerpColor(aura, Color.White, 0.5f).copy(alpha = 1 - f), 2.dp.toPx(), Offset(cx + sin(i * 2.4f + t) * w * 0.4f, h * (0.95f - f * 0.85f)))
        }

        // the illustrated hero, breathing slightly
        val side = minOf(w, h) * 1.0f
        val base = Offset(cx, h)
        scale(1f + 0.008f * sin(t), 1f + 0.012f * sin(t), base) { drawFitted(heroImg, base, side) }
    }
}

// ================================================================ Logo

/** The rising chevron mark. */
@Composable
fun AscendMark(modifier: Modifier = Modifier) {
    val inf = rememberInfiniteTransition(label = "mark")
    val t by inf.animateFloat(0f, TAU, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "t")
    Canvas(modifier) {
        val w = size.width; val h = size.height; val cx = w / 2
        drawCircle(Brush.radialGradient(listOf(Accent.copy(alpha = 0.35f), Color.Transparent)), w / 2)
        val bob = sin(t) * h * 0.02f
        val grad = Brush.linearGradient(listOf(Accent, Cyan), Offset(0f, h), Offset(w, 0f))
        for ((i, y) in listOf(0.52f, 0.76f).withIndex()) {
            val p = Path().apply {
                moveTo(cx - w * 0.3f, h * y + bob * (i + 1))
                lineTo(cx, h * (y - 0.26f) + bob * (i + 1))
                lineTo(cx + w * 0.3f, h * y + bob * (i + 1))
            }
            drawPath(p, Ink, style = Stroke(w * 0.14f, join = StrokeJoin.Miter, cap = StrokeCap.Square))
            drawPath(p, if (i == 0) grad else SolidColor(Gold), style = Stroke(w * 0.09f, join = StrokeJoin.Miter, cap = StrokeCap.Square))
        }
        // sparkle
        val sp = 0.6f + 0.4f * sin(t * 2)
        val c = Offset(cx + w * 0.28f, h * 0.18f)
        val r = w * 0.1f * sp
        val star = Path().apply {
            moveTo(c.x, c.y - r); lineTo(c.x + r * 0.22f, c.y - r * 0.22f); lineTo(c.x + r, c.y); lineTo(c.x + r * 0.22f, c.y + r * 0.22f)
            lineTo(c.x, c.y + r); lineTo(c.x - r * 0.22f, c.y + r * 0.22f); lineTo(c.x - r, c.y); lineTo(c.x - r * 0.22f, c.y - r * 0.22f); close()
        }
        drawPath(star, Color.White)
    }
}

@Composable
fun AscendLogo(modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        AscendMark(Modifier.size(120.dp))
        AnimeText(
            "ASCEND", 46.sp,
            fill = Brush.verticalGradient(listOf(Color.White, Color(0xFFFFB3D4), Accent)),
            outlineWidth = 7.dp,
        )
        Text("ア セ ン ド", color = Cyan, fontSize = 16.sp, fontWeight = FontWeight.Black, letterSpacing = 6.sp)
    }
}

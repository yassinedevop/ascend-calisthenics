package app.ascend.calisthenics.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ascend.calisthenics.R
import app.ascend.calisthenics.Sfx
import app.ascend.calisthenics.Sound
import kotlinx.coroutines.delay

// ---------------------------------------------------------------- Palette: neon anime night

val Bg = Color(0xFF0D0920)
val Panel = Color(0xFF19123A)
val PanelHi = Color(0xFF261B54)
val Line = Color(0xFF3D3078)
val Accent = Color(0xFFFF3D8B)   // hot pink
val Cyan = Color(0xFF2EE6FF)
val Gold = Color(0xFFFFD23F)
val Danger = Color(0xFFFF4D4D)
val Ok = Color(0xFF3DFFB4)
val TextHi = Color(0xFFFFF4FA)
val TextDim = Color(0xFFB0A3DA)
val Ink = Color(0xFF0A0616)

/** Heavy Japanese display face (Dela Gothic One, OFL). */
val Display = FontFamily(Font(R.font.dela_gothic))
/** Labels and numbers use the display face too. */
val Mono = Display

private val Slant = TextGeometricTransform(skewX = -0.18f)

@Composable
fun AscendTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            onPrimary = Color.White,
            secondary = Cyan,
            background = Bg,
            onBackground = TextHi,
            surface = Panel,
            onSurface = TextHi,
            surfaceVariant = PanelHi,
            onSurfaceVariant = TextDim,
            surfaceContainer = Panel,
            surfaceContainerHigh = PanelHi,
            outline = Line,
            error = Danger,
        ),
        typography = Typography(),
        content = {
            AnimClockDriver()
            content()
        },
    )
}

// ---------------------------------------------------------------- Shapes

/** A slanted parallelogram, the house shape for tags and buttons. */
val Parallelogram: Shape = GenericShape { size, _ ->
    val k = size.height * 0.32f
    moveTo(k, 0f); lineTo(size.width, 0f); lineTo(size.width - k, size.height); lineTo(0f, size.height); close()
}

val PanelShape = CutCornerShape(topStart = 16.dp, bottomEnd = 16.dp)

/** Hard comic-style offset shadow drawn outside the bounds. */
fun Modifier.hardShadow(shape: Shape, color: Color, offset: Dp = 4.dp): Modifier = drawBehind {
    val o = offset.toPx()
    val outline = shape.createOutline(size, layoutDirection, this)
    translate(o, o) { drawOutline(outline, color) }
}

/** Manga halftone dots fading out from the top-right corner. Built once per size as a single path. */
fun Modifier.halftone(color: Color): Modifier = drawWithCache {
    val step = 9.dp.toPx()
    val maxR = step * 0.32f
    val dots = Path()
    var y = step / 2
    while (y < size.height * 0.6f) {
        var x = size.width - step / 2
        while (x > size.width * 0.45f) {
            val dx = (size.width - x) / (size.width * 0.55f)
            val dy = y / (size.height * 0.6f)
            val r = maxR * (1f - (dx + dy) / 1.4f).coerceIn(0f, 1f)
            if (r > 0.4f) dots.addOval(Rect(x - r, y - r, x + r, y + r))
            x -= step
        }
        y += step
    }
    onDrawBehind { drawPath(dots, color) }
}

/**
 * One shared animation clock, in seconds. Every idle animation reads it in the draw phase, so they
 * all update on the same frame, at a capped rate that low-end phones can keep up with.
 */
object AnimClock {
    const val FPS = 24
    val time = mutableFloatStateOf(0f)
    /** Off = idle animations freeze and the screen stops redrawing while nothing happens. */
    val running = mutableStateOf(true)
}

@Composable
private fun AnimClockDriver() {
    val running by AnimClock.running
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        val period = 1_000_000_000L / AnimClock.FPS
        var start = -1L
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (start < 0) start = now - (AnimClock.time.floatValue * 1e9f).toLong()
                if (now - last >= period) {
                    last = now
                    AnimClock.time.floatValue = (now - start) / 1e9f
                }
            }
        }
    }
}

/** The shared clock (the [fps] hint is kept for call sites; everything ticks together). */
@Composable
fun rememberTime(@Suppress("UNUSED_PARAMETER") fps: Int = AnimClock.FPS): State<Float> = AnimClock.time

// ---------------------------------------------------------------- Katakana flavour

private val jp = mapOf(
    "daily quest" to "デイリークエスト", "today's monster" to "本日の魔物", "penalty boss" to "ペナルティボス",
    "quest cleared" to "クエストクリア", "recovery" to "休息", "status" to "ステータス", "attributes" to "能力値",
    "record" to "記録", "inventory" to "インベントリ", "bestiary" to "魔物図鑑", "next unlocks" to "次の解放",
    "system log" to "ログ", "last 5 weeks" to "五週間の記録", "profile" to "プロフィール", "difficulty" to "難易度",
    "rest days" to "休養日", "reminder" to "リマインダー", "sound" to "サウンド", "performance" to "パフォーマンス", "danger zone" to "危険地帯", "backup" to "バックアップ",
    "form" to "フォーム", "how to" to "やり方", "objective" to "目標", "session" to "セッション", "rest" to "休憩", "cleared" to "クリア",
    "registration" to "登録", "rules" to "ルール", "rep counter" to "カウンター", "hold timer" to "タイマー",
    "hero" to "ヒーロー", "trophies" to "トロフィー",
)

fun katakana(title: String): String? {
    val t = title.lowercase()
    return jp[t] ?: jp.entries.firstOrNull { t.startsWith(it.key) }?.value
}

// ---------------------------------------------------------------- Text

/** Big slanted anime title with an ink outline and gradient fill. */
@Composable
fun AnimeText(
    text: String,
    size: TextUnit,
    modifier: Modifier = Modifier,
    fill: Brush = Brush.verticalGradient(listOf(Color.White, Color(0xFFFFC2DC))),
    outline: Color = Ink,
    outlineWidth: Dp = 5.dp,
    align: TextAlign = TextAlign.Center,
    slant: Boolean = true,
) {
    val density = LocalDensity.current
    val base = TextStyle(
        fontFamily = Display, fontSize = size, textAlign = align, lineHeight = size * 1.1f,
        textGeometricTransform = if (slant) Slant else null,
    )
    Box(modifier) {
        Text(text, style = base.copy(color = outline, drawStyle = Stroke(with(density) { outlineWidth.toPx() }, join = StrokeJoin.Round)))
        Text(text, style = base.copy(brush = fill))
    }
}

@Composable
fun Label(text: String, color: Color = TextDim, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        modifier = modifier,
        color = color,
        style = TextStyle(fontFamily = Display, fontSize = 11.sp, letterSpacing = 1.5.sp, textGeometricTransform = Slant),
    )
}

/** Slanted coloured tag with an optional katakana subtitle. */
@Composable
fun TitleTag(title: String, color: Color = Accent) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .hardShadow(Parallelogram, Ink, 2.dp)
                .clip(Parallelogram)
                .background(Brush.horizontalGradient(listOf(color, lerpColor(color, Color.White, 0.25f))))
                .padding(horizontal = 14.dp, vertical = 4.dp),
        ) {
            Text(
                title.uppercase(), color = Ink,
                style = TextStyle(fontFamily = Display, fontSize = 11.sp, letterSpacing = 1.sp, textGeometricTransform = Slant),
            )
        }
        katakana(title)?.let {
            Spacer(Modifier.width(8.dp))
            Text(it, color = color.copy(alpha = 0.75f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

fun lerpColor(a: Color, b: Color, t: Float) = androidx.compose.ui.graphics.lerp(a, b, t)

// ---------------------------------------------------------------- Panels & controls

/** A manga panel: cut corners, ink offset shadow, halftone dots, slanted title tag. */
@Composable
fun HudPanel(
    modifier: Modifier = Modifier,
    title: String? = null,
    border: Color = Line,
    titleColor: Color = Accent,
    onClick: (() -> Unit)? = null,
    animate: Boolean = true,
    /**
     * Render the panel into a GPU texture that is reused until its content changes. Turn off for
     * panels holding continuously animated art, where the texture would be redrawn every frame anyway.
     */
    cache: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val borderColor by animateColorAsState(border, tween(500), label = "border")
    Column(
        modifier
            .then(if (animate) Modifier.appear() else Modifier)
            .then(if (cache) Modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen) else Modifier)
            // room for the offset shadow inside the layer bounds
            .padding(end = 5.dp, bottom = 5.dp)
            .fillMaxWidth()
            .hardShadow(PanelShape, if (border == Line) Ink else borderColor.copy(alpha = 0.45f), 5.dp)
            .clip(PanelShape)
            .background(Brush.linearGradient(listOf(PanelHi, Panel), Offset.Zero, Offset(0f, Float.POSITIVE_INFINITY)))
            .halftone(titleColor.copy(alpha = 0.10f))
            .border(1.5.dp, borderColor, PanelShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(14.dp),
    ) {
        if (title != null) {
            TitleTag(title, titleColor)
            Spacer(Modifier.height(12.dp))
        }
        content()
    }
}

/** Slanted, segmented anime gauge. */
@Composable
fun Meter(progress: Float, color: Color = Accent, height: Dp = 8.dp, modifier: Modifier = Modifier, shimmer: Boolean = false) {
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), tween(700, easing = FastOutSlowInEasing), label = "meter")
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(Parallelogram)
            .background(Ink.copy(alpha = 0.6f))
            .border(1.dp, Line, Parallelogram),
    ) {
        if (p > 0f) {
            Box(
                Modifier
                    .fillMaxWidth(p)
                    .fillMaxHeight()
                    .clip(Parallelogram)
                    .background(Brush.horizontalGradient(listOf(lerpColor(color, Ink, 0.25f), color, lerpColor(color, Color.White, 0.35f))))
                    .drawWithContent {
                        drawContent()
                        // diagonal stripes
                        val step = 10.dp.toPx()
                        var x = -size.height
                        while (x < size.width) {
                            drawLine(Color.White.copy(alpha = 0.12f), Offset(x, size.height), Offset(x + size.height, 0f), 3.dp.toPx())
                            x += step
                        }
                    }
                    .then(if (shimmer) Modifier.graphicsLayer().shimmer() else Modifier),
            )
        }
    }
}

@Composable
fun Chip(text: String, selected: Boolean, color: Color = Accent, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val bg by animateColorAsState(if (selected) color else Color.Transparent, label = "chipBg")
    val bc by animateColorAsState(if (selected) color else Line, label = "chipBorder")
    Box(
        Modifier
            .pressScale(source)
            .then(if (selected) Modifier.hardShadow(Parallelogram, Ink, 3.dp) else Modifier)
            .clip(Parallelogram)
            .background(bg)
            .border(1.5.dp, bc, Parallelogram)
            .clickable(source, LocalIndication.current) { Sfx.play(Sound.CLICK); onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, color = if (selected) Ink else TextDim,
            style = TextStyle(fontFamily = Display, fontSize = 13.sp, textGeometricTransform = Slant),
        )
    }
}

/** Slanted action button with an ink offset shadow. */
@Composable
fun HudButton(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Accent,
    filled: Boolean = true,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val c = if (enabled) color else Line
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        modifier
            .pressScale(source)
            .hardShadow(Parallelogram, if (filled && enabled) Ink else Color.Transparent, if (pressed) 1.dp else 4.dp)
            .clip(Parallelogram)
            .background(
                if (filled) Brush.horizontalGradient(listOf(c, lerpColor(c, Gold, 0.35f)))
                else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)),
            )
            .border(2.dp, c, Parallelogram)
            .clickable(source, LocalIndication.current, enabled = enabled) { Sfx.play(Sound.CLICK); onClick() }
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text.uppercase(),
            color = if (filled) Ink else c,
            style = TextStyle(fontFamily = Display, fontSize = 14.sp, letterSpacing = 1.sp, textGeometricTransform = Slant),
        )
    }
}

@Composable
fun KeyValue(key: String, value: String, valueColor: Color = TextHi) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(key, color = TextDim, fontSize = 14.sp)
        Text(value, color = valueColor, fontSize = 14.sp, fontFamily = Display)
    }
}

/** Counts up/down to [value] instead of jumping. */
@Composable
fun animatedInt(value: Int, durationMs: Int = 800): Int {
    val v by animateIntAsState(value, tween(durationMs, easing = FastOutSlowInEasing), label = "int")
    return v
}

/** Panels fade + slide in on first appearance, cascading top to bottom by screen position. */
fun Modifier.appear(): Modifier = composed {
    val a = remember { Animatable(0f) }
    var y by remember { mutableStateOf<Float?>(null) }
    val density = LocalDensity.current
    LaunchedEffect(y != null) {
        val yy = y ?: return@LaunchedEffect
        delay((yy / with(density) { 800.dp.toPx() } * 260).toLong().coerceIn(0L, 320L))
        a.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = 260f))
    }
    this
        .onGloballyPositioned { if (y == null) y = it.positionInRoot().y.coerceAtLeast(0f) }
        .graphicsLayer {
            alpha = a.value.coerceIn(0f, 1f)
            translationY = (1f - a.value) * 36.dp.toPx()
            val sc = 0.96f + 0.04f * a.value
            scaleX = sc; scaleY = sc
        }
}

/** Squish while pressed. */
fun Modifier.pressScale(source: MutableInteractionSource): Modifier = composed {
    val pressed by source.collectIsPressedAsState()
    val sc by animateFloatAsState(if (pressed) 0.93f else 1f, spring(dampingRatio = 0.4f, stiffness = 700f), label = "press")
    graphicsLayer { scaleX = sc; scaleY = sc }
}

/** A bright band sweeping across, for progress bars. */
fun Modifier.shimmer(): Modifier = composed {
    val inf = rememberInfiniteTransition(label = "shimmer")
    val x by inf.animateFloat(-0.4f, 1.4f, infiniteRepeatable(tween(2200, delayMillis = 600, easing = LinearEasing)), label = "x")
    drawWithContent {
        drawContent()
        val cx = x * size.width
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.45f), Color.Transparent), cx - 40f, cx + 40f))
    }
}

@Composable
fun Tier(tier: Int, color: Color = Gold) {
    Row {
        repeat(5) { i ->
            Text("★", color = if (i < tier) color else Line, fontSize = 12.sp)
        }
    }
}

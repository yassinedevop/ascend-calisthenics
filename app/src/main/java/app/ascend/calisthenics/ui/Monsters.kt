package app.ascend.calisthenics.ui

import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.res.imageResource
import app.ascend.calisthenics.data.Items
import app.ascend.calisthenics.Sound
import app.ascend.calisthenics.Sfx
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ascend.calisthenics.data.GameEvent
import app.ascend.calisthenics.data.Species
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private const val TAU = (2 * PI).toFloat()

fun rankColor(letter: String): Color = when (letter) {
    "E" -> Color(0xFFB0A3DA)
    "D" -> Ok
    "C" -> Cyan
    "B" -> Color(0xFF9B6BFF)
    "A" -> Accent
    else -> Gold
}

// ================================================================ Monster rendering

/**
 * An animated monster. [flash] (0..1) tints it white when hit.
 * Everything is drawn procedurally, so it scales to any size.
 */
@Composable
fun MonsterView(
    species: Species,
    aura: Color,
    modifier: Modifier = Modifier,
    flash: Float = 0f,
    asleep: Boolean = false,
    animated: Boolean = true,
) {
    // 30 fps clock instead of a 60 fps transition: idle motion looks the same and costs half.
    val clock = if (animated) rememberTime(30) else remember { mutableFloatStateOf(0.6f) }
    Box(modifier.graphicsLayer()) {
        Canvas(Modifier.fillMaxSize()) {
            val t = (clock.value % 4f) / 4f * TAU
            val pulse = 0.85f + 0.15f * sin(t * 2)
            drawCircle(
                Brush.radialGradient(listOf(aura.copy(alpha = 0.35f * pulse), Color.Transparent), center, size.minDimension * 0.5f),
                radius = size.minDimension * 0.5f,
            )
        }
        // Illustrated monster: idle motion is a cheap transform of one bitmap; hits flash it white.
        val img = ImageBitmap.imageResource(Art.monster(species))
        val flashFilter = if (flash > 0f) ColorFilter.tint(Color.White.copy(alpha = flash * 0.85f), BlendMode.SrcAtop) else null
        Canvas(Modifier.fillMaxSize()) {
            val t = (clock.value % 4f) / 4f * TAU
            var sx = 1f; var sy = 1f; var dy = 0f; var rot = 0f
            when (species) {
                Species.GOLEM -> { sy = 1f + 0.015f * sin(t); sx = 1f - 0.008f * sin(t) }
                Species.SLIME -> { sy = 1f + 0.04f * sin(t * 2); sx = 1f - 0.03f * sin(t * 2) }
                Species.WRAITH -> { dy = -0.025f + 0.025f * sin(t); rot = 1.5f * sin(t * 0.5f) }
                Species.DRAKE -> { dy = 0.012f * sin(t * 2); sy = 1f + 0.012f * sin(t * 2) }
                Species.WARDEN -> { sy = 1f + 0.012f * sin(t); sx = 1f + 0.006f * sin(t) }
            }
            val side = size.minDimension * 0.96f
            val base = Offset(center.x, size.height * 0.97f)
            withTransform({
                translate(top = dy * size.height)
                rotate(rot, base)
                scale(sx, sy, base)
            }) {
                drawFitted(img, base, side, colorFilter = flashFilter)
            }
        }
    }
}

// ================================================================ Battle

private data class Hit(val id: Long, val dmg: Int, val crit: Boolean, val dx: Float)

/** Monster with HP bar. Damage taken (HP going down) triggers shake, flash and floating numbers. */
@Composable
fun MonsterBattle(
    species: Species,
    name: String,
    aura: Color,
    hp: Int,
    maxHp: Int,
    modifier: Modifier = Modifier,
    monsterSize: Dp = 230.dp,
) {
    val haptic = LocalHapticFeedback.current
    val shake = remember { Animatable(0f) }
    val flash = remember { Animatable(0f) }
    val death = remember { Animatable(if (hp <= 0) 1f else 0f) }
    val hits = remember { mutableStateListOf<Hit>() }
    val slash = remember { Animatable(1f) }
    var slashDir by remember { mutableFloatStateOf(1f) }
    var prev by remember { mutableIntStateOf(hp) }
    val hpAnim by animateFloatAsState(if (maxHp > 0) hp / maxHp.toFloat() else 0f, tween(500), label = "hp")
    val summon = remember { Animatable(if (hp <= 0) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (summon.value < 1f) {
            delay(150)
            summon.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        }
    }
    val portalClock = rememberTime(30)

    LaunchedEffect(hp) {
        if (hp < prev) {
            val dmg = prev - hp
            val crit = dmg >= maxHp / 4
            hits += Hit(System.nanoTime(), dmg, crit, Random.nextFloat() * 2 - 1)
            Sfx.play(if (crit) Sound.CRIT else Sound.HIT, 0.9f + Random.nextFloat() * 0.25f)
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            launch { flash.snapTo(1f); flash.animateTo(0f, tween(350)) }
            launch { shake.snapTo(0f); shake.animateTo(1f, tween(450)) }
            launch { slashDir = if (Random.nextBoolean()) 1f else -1f; slash.snapTo(0f); slash.animateTo(1f, tween(320, easing = LinearOutSlowInEasing)) }
            if (hp <= 0) {
                delay(350)
                Sfx.play(Sound.DEATH)
                death.animateTo(1f, tween(1100, easing = FastOutSlowInEasing))
            }
        } else if (hp > 0 && death.value > 0f) {
            death.snapTo(0f)
        }
        prev = hp
    }

    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        AnimeText(
            name.uppercase(), 19.sp,
            fill = if (species == Species.WARDEN) Brush.verticalGradient(listOf(Color.White, Danger)) else Brush.verticalGradient(listOf(Color.White, lerpColor(aura, Color.White, 0.4f))),
            outlineWidth = 4.dp,
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth(0.85f)) {
            Text("HP", color = Danger, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) { Meter(hpAnim, color = Danger, height = 10.dp) }
            Spacer(Modifier.width(8.dp))
            Text("$hp/$maxHp", color = TextDim, fontFamily = Mono, fontSize = 11.sp)
        }
        Box(Modifier.size(monsterSize), contentAlignment = Alignment.Center) {
            val s = shake.value
            val d = death.value
            val sm = summon.value
            // Summoning circle at the monster's feet: flares during the summon, then idles.
            Canvas(Modifier.fillMaxSize().graphicsLayer()) {
                val portalSpin = (portalClock.value % 9f) / 9f * 360f
                val cy = size.height * 0.88f
                val rx = size.width * 0.42f * (0.3f + 0.7f * sm.coerceAtMost(1f))
                val flare = if (sm < 1f) sin(sm * PI.toFloat()) else 0f
                val alpha = (0.35f + 0.65f * flare) * (1f - d)
                if (flare > 0f) {
                    val beam = Path().apply {
                        moveTo(center.x - rx, cy); lineTo(center.x + rx, cy)
                        lineTo(center.x + rx * 0.7f, 0f); lineTo(center.x - rx * 0.7f, 0f); close()
                    }
                    drawPath(beam, Brush.verticalGradient(listOf(Color.Transparent, aura.copy(alpha = 0.5f * flare)), 0f, cy))
                }
                scale(1f, 0.28f, Offset(center.x, cy)) {
                    rotate(portalSpin, Offset(center.x, cy)) {
                        drawCircle(aura.copy(alpha = alpha), rx, Offset(center.x, cy), style = Stroke(3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(22f, 12f))))
                        drawCircle(aura.copy(alpha = alpha * 0.7f), rx * 0.72f, Offset(center.x, cy), style = Stroke(2.dp.toPx()))
                        for (k in 0 until 6) {
                            val ang = k * TAU / 6
                            drawCircle(aura.copy(alpha = alpha), 4.dp.toPx(), Offset(center.x + cos(ang) * rx * 0.86f, cy + sin(ang) * rx * 0.86f))
                        }
                    }
                }
            }
            MonsterView(
                species, aura,
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = sin(s * PI.toFloat() * 7) * 14f * (1 - s) * density
                        translationY = (1f - sm) * 40.dp.toPx()
                        alpha = (1f - d) * sm.coerceIn(0f, 1f)
                        scaleX = (1f + d * 0.35f) * (0.3f + 0.7f * sm)
                        scaleY = (1f - d * 0.7f) * (0.3f + 0.7f * sm)
                        transformOrigin = TransformOrigin(0.5f, 0.9f)
                    },
                flash = flash.value,
            )
            if (slash.value < 1f) SlashEffect(slash.value, slashDir, if (hits.lastOrNull()?.crit == true) Gold else Color.White)
            if (d > 0f && d < 1f) Burst(d, aura, Modifier.fillMaxSize())
            if (d >= 1f) SlainStamp()
            hits.forEach { h ->
                key(h.id) { DamageNumber(h) { hits.remove(h) } }
            }
        }
    }
}

@Composable
private fun DamageNumber(h: Hit, onDone: () -> Unit) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(1100, easing = LinearOutSlowInEasing)); onDone() }
    val v = a.value
    Box(
        Modifier.graphicsLayer {
            translationY = -v * 90.dp.toPx()
            translationX = h.dx * 40.dp.toPx()
            alpha = (1f - v * v).coerceIn(0f, 1f)
            val sc = if (v < 0.12f) 0.4f + v / 0.12f * 0.9f else 1.3f - (v - 0.12f) * 0.35f
            scaleX = sc; scaleY = sc
            rotationZ = -8f * h.dx
        },
        contentAlignment = Alignment.Center,
    ) {
        if (h.crit) ImpactBurst(Accent, Modifier.size(120.dp), seed = h.id.toInt())
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (h.crit) AnimeText("会心!!", 14.sp, fill = SolidColor(Gold), outlineWidth = 3.dp)
            AnimeText(
                "-${h.dmg}", if (h.crit) 34.sp else 28.sp,
                fill = if (h.crit) Brush.verticalGradient(listOf(Color.White, Gold)) else Brush.verticalGradient(listOf(Color.White, Color(0xFFFFC2DC))),
                outlineWidth = 5.dp,
            )
        }
    }
}

/** A white anime sword-slash streak across the monster. */
@Composable
private fun SlashEffect(p: Float, dir: Float, color: Color) {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width; val h = size.height
        val grow = (p / 0.4f).coerceAtMost(1f)
        val fade = if (p < 0.4f) 1f else 1f - (p - 0.4f) / 0.6f
        val a = Offset(if (dir > 0) w * 0.08f else w * 0.92f, h * 0.15f)
        val b = Offset(if (dir > 0) w * 0.92f else w * 0.08f, h * 0.82f)
        val end = Offset(a.x + (b.x - a.x) * grow, a.y + (b.y - a.y) * grow)
        val nx = -(b.y - a.y); val ny = (b.x - a.x)
        val len = kotlin.math.sqrt(nx * nx + ny * ny)
        val thick = h * 0.035f * (1f - p * 0.5f)
        val mid = Offset((a.x + end.x) / 2 + nx / len * thick, (a.y + end.y) / 2 + ny / len * thick)
        val blade = Path().apply {
            moveTo(a.x, a.y)
            quadraticTo(mid.x, mid.y, end.x, end.y)
            quadraticTo((a.x + end.x) / 2, (a.y + end.y) / 2, a.x, a.y)
            close()
        }
        drawPath(blade, Accent.copy(alpha = 0.6f * fade), style = Stroke(6.dp.toPx(), join = StrokeJoin.Round))
        drawPath(blade, color.copy(alpha = fade))
    }
}

/** Particle explosion, [p] from 0 to 1. */
@Composable
fun Burst(p: Float, color: Color, modifier: Modifier = Modifier, count: Int = 28, seed: Int = 7) {
    val parts = remember(seed, count) {
        val r = Random(seed)
        List(count) { Triple(r.nextFloat() * TAU, 0.5f + r.nextFloat() * 0.5f, r.nextFloat()) }
    }
    Canvas(modifier) {
        val maxR = size.minDimension * 0.5f
        parts.forEach { (ang, speed, tone) ->
            val dist = maxR * speed * FastOutSlowInEasing.transform(p)
            val c = if (tone > 0.5f) color else Gold
            drawCircle(
                c.copy(alpha = (1 - p).coerceIn(0f, 1f)),
                radius = size.minDimension * 0.02f * (1 - p * 0.6f),
                center = Offset(center.x + cos(ang) * dist, center.y + sin(ang) * dist),
            )
        }
    }
}

@Composable
private fun SlainStamp() {
    val a = remember { Animatable(2.4f) }
    LaunchedEffect(Unit) { a.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 420f)) }
    Box(Modifier.graphicsLayer { scaleX = a.value; scaleY = a.value; rotationZ = -12f }, contentAlignment = Alignment.Center) {
        ImpactBurst(Danger, Modifier.size(170.dp), seed = 3)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AnimeText("撃破", 18.sp, fill = SolidColor(Gold), outlineWidth = 4.dp)
            AnimeText("SLAIN!!", 32.sp, fill = Brush.verticalGradient(listOf(Color.White, Gold)), outlineWidth = 6.dp)
        }
    }
}

// ================================================================ Celebration overlay

@Composable
fun CelebrationOverlay(e: GameEvent, aura: Color, onDismiss: () -> Unit) {
    val color = when (e) {
        is GameEvent.LevelUp -> Gold
        is GameEvent.RankUp -> rankColor(e.rank.letter)
        is GameEvent.Unlocked -> Accent
        is GameEvent.QuestComplete -> Ok
        is GameEvent.Penalty -> Danger
        is GameEvent.ShieldUsed -> Color(0xFF6FA8FF)
        is GameEvent.Loot -> Gold
    }
    val enter = remember(e) { Animatable(0f) }
    val burst = remember(e) { Animatable(0f) }
    var canDismiss by remember(e) { mutableStateOf(false) }
    LaunchedEffect(e) {
        Sfx.play(
            when (e) {
                is GameEvent.LevelUp, is GameEvent.RankUp -> Sound.LEVEL_UP
                is GameEvent.Unlocked -> Sound.UNLOCK
                is GameEvent.QuestComplete -> Sound.VICTORY
                is GameEvent.Penalty -> Sound.PENALTY
                is GameEvent.ShieldUsed -> Sound.SHIELD
                is GameEvent.Loot -> Sound.LOOT
            },
        )
        launch { enter.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 300f)) }
        launch { burst.animateTo(1f, tween(1400, easing = LinearOutSlowInEasing)) }
        delay(700); canDismiss = true
    }
    val inf = rememberInfiniteTransition(label = "rays")
    val spin by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(16000, easing = LinearEasing)), label = "spin")

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.82f * enter.value.coerceIn(0f, 1f)))
            .clickable(remember { MutableInteractionSource() }, indication = null) { if (canDismiss) onDismiss() },
        contentAlignment = Alignment.Center,
    ) {
        SpeedLines(color.copy(alpha = 0.8f), Modifier.graphicsLayer { alpha = enter.value.coerceIn(0f, 1f) })
        Burst(burst.value, color, Modifier.size(360.dp), count = 40, seed = e.hashCode())
        Column(
            Modifier
                .padding(28.dp)
                .graphicsLayer { scaleX = enter.value; scaleY = enter.value; alpha = enter.value.coerceIn(0f, 1f) },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (e) {
                is GameEvent.LevelUp -> {
                    Headline("Level up!!", "レベルアップ", color)
                    AnimeText("${e.level}", 110.sp, fill = Brush.verticalGradient(listOf(Color.White, Gold)), outlineWidth = 9.dp)
                    Body("Your quests grow stronger. So do you.")
                }
                is GameEvent.RankUp -> {
                    Headline("Rank up!!", "ランクアップ", color)
                    Spacer(Modifier.height(12.dp))
                    RankEmblem(e.rank.letter, size = 150.dp)
                    Spacer(Modifier.height(12.dp))
                    Body("You are now ${e.rank.letter}-Rank: ${e.rank.title}.\nMonsters you face will be fiercer.")
                }
                is GameEvent.Unlocked -> {
                    Headline("Skill get!", "スキル解放", color)
                    Spacer(Modifier.height(12.dp))
                    e.names.forEach { AnimeText(it, 24.sp, fill = Brush.verticalGradient(listOf(Color.White, Cyan)), outlineWidth = 5.dp) }
                    Body("New moves can now appear in your quests. Check Skills for form cues.")
                }
                is GameEvent.QuestComplete -> {
                    Headline("Victory!!", "勝利", color)
                    if (e.species != null) {
                        Box(contentAlignment = Alignment.Center) {
                            MonsterView(e.species, aura, Modifier.size(170.dp).graphicsLayer { alpha = 0.45f; rotationZ = 8f }, asleep = true, animated = false)
                            SlainStamp()
                        }
                    }
                    Text(e.monster, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    AnimeText("+${e.bonusXp} XP", 36.sp, fill = Brush.verticalGradient(listOf(Color.White, Gold)), outlineWidth = 6.dp)
                    Body("Streak: ${e.streak} day${if (e.streak == 1) "" else "s"} 🔥")
                }
                is GameEvent.ShieldUsed -> {
                    Headline("Shield!!", "シールド発動", color)
                    ItemIcon(Items.SHIELD, Modifier.size(140.dp))
                    Body("You missed ${e.count} training day${if (e.count > 1) "s" else ""}, but your Streak Shield took the hit.\nStreak saved. No penalty.")
                }
                is GameEvent.Loot -> Unit
                is GameEvent.Penalty -> {
                    Headline("Penalty", "ペナルティ", color)
                    MonsterView(Species.WARDEN, Danger, Modifier.size(170.dp))
                    Body("You missed ${e.missedDays} training day${if (e.missedDays > 1) "s" else ""}.\nStreak reset · −${e.xpLost} XP\n\nThe Crimson Warden has come for you. Defeat it today.")
                }
            }
            Spacer(Modifier.height(22.dp))
            Text(if (canDismiss) "TAP TO CONTINUE" else " ", color = TextDim, fontFamily = Mono, fontSize = 12.sp, letterSpacing = 3.sp)
        }
    }
}

@Composable
private fun Headline(text: String, jpText: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(jpText, color = color, fontSize = 16.sp, fontWeight = FontWeight.Black, letterSpacing = 4.sp)
        AnimeText(text.uppercase(), 40.sp, fill = Brush.verticalGradient(listOf(Color.White, lerpColor(color, Color.White, 0.2f))), outlineWidth = 7.dp)
    }
}

@Composable
private fun Body(text: String) {
    Spacer(Modifier.height(8.dp))
    Text(text, color = TextHi, fontSize = 16.sp, lineHeight = 23.sp, textAlign = TextAlign.Center)
}

// ================================================================ Debug gallery

@Composable
fun MonsterGallery() {
    Box(Modifier.fillMaxSize()) {
        AmbientBackground()
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(8.dp)) {
            val ranks = listOf("E", "C", "A", "S", "B", "D")
            Species.entries.chunked(2).forEachIndexed { r, row ->
                Row(Modifier.fillMaxWidth().weight(1f)) {
                    row.forEachIndexed { c, sp ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            MonsterView(sp, rankColor(ranks[r * 2 + c]), Modifier.weight(1f).aspectRatio(1f))
                            Text(sp.title, color = TextHi, fontSize = 12.sp)
                        }
                    }
                    if (row.size == 1) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { RankEmblem("S", size = 120.dp) }
                }
            }
        }
    }
}

package app.ascend.calisthenics.ui

import androidx.compose.ui.platform.LocalContext
import android.net.Uri
import android.content.Intent
import app.ascend.calisthenics.Sound
import app.ascend.calisthenics.Sfx
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ascend.calisthenics.GameViewModel
import app.ascend.calisthenics.data.Engine
import app.ascend.calisthenics.data.Exercises
import app.ascend.calisthenics.data.GameState
import app.ascend.calisthenics.data.Measure
import kotlinx.coroutines.delay

@Composable
fun WorkoutScreen(s: GameState, target: WorkoutTarget, vm: GameViewModel, onClose: () -> Unit) {
    val ex = Exercises.get(target.exerciseId)
    val item = target.questIndex?.let { s.days[vm.today().toString()]?.items?.getOrNull(it) }
    val goal = item?.target ?: Engine.target(ex, s.level, s.difficulty)
    val plan = Engine.sets(ex, goal)
    val haptic = LocalHapticFeedback.current

    // Keep the screen awake while training.
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    var sessionTotal by remember { mutableIntStateOf(0) }
    var setsLogged by remember { mutableIntStateOf(0) }
    var restLength by remember { mutableIntStateOf(60) }
    var restLeft by remember { mutableIntStateOf(0) }

    LaunchedEffect(restLeft) {
        if (restLeft > 0) {
            delay(1000)
            restLeft -= 1
            if (restLeft == 0) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); Sfx.play(Sound.BEEP) }
        }
    }

    val progress = item?.progress ?: sessionTotal
    val remaining = (goal - progress).coerceAtLeast(0)
    val setTarget = plan.getOrElse(setsLogged) { plan.last() }.coerceAtMost(remaining.takeIf { item != null && it > 0 } ?: Int.MAX_VALUE)

    fun log(amount: Int) {
        if (amount <= 0) return
        if (target.questIndex != null) vm.addProgress(target.questIndex, amount) else vm.freeTraining(ex.id, amount)
        if (target.questIndex == null) Sfx.play(Sound.HIT)
        sessionTotal += amount
        setsLogged += 1
        restLeft = restLength
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClose) { Text("← Back", color = TextDim) }
            Spacer(Modifier.weight(1f))
            Label(if (item != null) (if (item.penalty) "Penalty quest" else "Daily quest") else "Free training",
                color = if (item?.penalty == true) Danger else Accent)
        }
        Text(ex.name, color = TextHi, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${ex.category.label} · ${ex.stat.label}", color = TextDim, fontSize = 13.sp)
            Spacer(Modifier.width(10.dp))
            Tier(ex.tier)
        }
        val rec = s.days[vm.today().toString()]
        val sp = rec?.let { Engine.species(it) }
        if (item != null && rec != null && sp != null) {
            val lvl = Engine.dayLevel(rec, s)
            MonsterBattle(sp, Engine.monsterName(sp, lvl), rankColor(Engine.rank(lvl).letter),
                Engine.hp(rec, lvl), Engine.maxHp(rec, lvl), monsterSize = 180.dp)
        }
        HowToPanel(ex)

        HudPanel(title = if (item != null) "Objective" else "Session") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    if (item != null) "$progress / $goal ${unit(ex)}" else "$sessionTotal ${unit(ex)} this session",
                    color = if (item?.done == true) Ok else TextHi, fontFamily = Mono, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                )
                Text("Set ${setsLogged + 1}", color = TextDim, fontFamily = Mono)
            }
            if (item != null) {
                Spacer(Modifier.height(8.dp))
                Meter(progress / goal.toFloat(), color = if (item.done) Ok else Accent, height = 10.dp)
            }
            Spacer(Modifier.height(8.dp))
            Text("Plan: ${plan.joinToString(" · ")} ${unit(ex)}", color = TextDim, fontSize = 12.sp)
            if (item == null) Text("Free training gives up to ${Engine.FREE_XP_DAILY_CAP} bonus XP per day.", color = TextDim, fontSize = 12.sp)
        }

        if (item?.done == true) {
            HudPanel(title = "Cleared", border = Ok, titleColor = Ok) {
                Text("Objective complete. +${Engine.itemXp(ex, item.penalty)} XP", color = TextHi, fontSize = 16.sp)
                Spacer(Modifier.height(10.dp))
                HudButton("Back to quest", Modifier.fillMaxWidth(), color = Ok, onClick = onClose)
            }
            return@Column
        }

        if (restLeft > 0) {
            HudPanel(title = "Rest", border = Gold, titleColor = Gold, cache = false) {
                Text(formatSeconds(restLeft), color = Gold, fontFamily = Mono, fontSize = 48.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf(30, 60, 90, 120).forEach { r -> Chip("${r}s", restLength == r, Gold) { restLength = r; restLeft = r } }
                    Spacer(Modifier.weight(1f))
                    TextButton({ restLeft = 0 }) { Text("Skip", color = Gold) }
                }
            }
        } else if (ex.measure == Measure.REPS) {
            RepCounter(setTarget, onLog = ::log)
        } else {
            HoldTimer(setTarget, onLog = ::log)
        }
    }
}

@Composable
private fun RepCounter(setTarget: Int, onLog: (Int) -> Unit) {
    var count by remember { mutableIntStateOf(0) }
    val haptic = LocalHapticFeedback.current
    val bump = remember { Animatable(1f) }
    val pulses = remember { mutableStateListOf<Long>() }
    val scope = rememberCoroutineScope()
    val ringColor by animateColorAsState(if (count >= setTarget) Ok else Accent, label = "ring")
    HudPanel(title = "Rep counter · target $setTarget", cache = false) {
        Text("Tap the circle for each rep, or log the set when you finish.", color = TextDim, fontSize = 12.sp)
        Spacer(Modifier.height(14.dp))
        Box(Modifier.align(Alignment.CenterHorizontally).size(230.dp), contentAlignment = Alignment.Center) {
            // ripple rings, one per tap
            pulses.forEach { id -> key(id) { PulseRing(ringColor) { pulses.remove(id) } } }
            // progress arc toward the set target
            val arc by animateFloatAsState((count / setTarget.toFloat()).coerceIn(0f, 1f), spring(stiffness = 300f), label = "arc")
            Canvas(Modifier.size(206.dp)) {
                drawArc(Line, -90f, 360f, false, style = Stroke(6.dp.toPx(), cap = StrokeCap.Round))
                drawArc(ringColor, -90f, 360f * arc, false, style = Stroke(6.dp.toPx(), cap = StrokeCap.Round))
            }
            Box(
                Modifier
                    .size(186.dp)
                    .graphicsLayer { scaleX = bump.value; scaleY = bump.value }
                    .clip(CircleShape)
                    .background(Brush.radialGradient(listOf(ringColor.copy(alpha = 0.22f), ringColor.copy(alpha = 0.05f))))
                    .border(2.dp, ringColor.copy(alpha = 0.6f), CircleShape)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        count++
                        Sfx.play(Sound.TICK, if (count >= setTarget) 1.5f else 1f)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        pulses += System.nanoTime()
                        scope.launch {
                            bump.snapTo(0.9f)
                            bump.animateTo(1f, spring(dampingRatio = 0.3f, stiffness = 900f))
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AnimatedContent(
                        targetState = count,
                        transitionSpec = {
                            if (targetState > initialState) {
                                (slideInVertically { it / 2 } + fadeIn(tween(120))) togetherWith (slideOutVertically { -it / 2 } + fadeOut(tween(120)))
                            } else {
                                (slideInVertically { -it / 2 } + fadeIn(tween(120))) togetherWith (slideOutVertically { it / 2 } + fadeOut(tween(120)))
                            }
                        },
                        label = "count",
                    ) { c -> Text("$c", color = TextHi, fontFamily = Mono, fontSize = 64.sp, fontWeight = FontWeight.Black) }
                    Text("/ $setTarget", color = TextDim, fontFamily = Mono)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HudButton("−1", Modifier.weight(1f), filled = false) { if (count > 0) count-- }
            HudButton("+5", Modifier.weight(1f), filled = false) { count += 5 }
            HudButton("= $setTarget", Modifier.weight(1f), filled = false) { count = setTarget }
        }
        Spacer(Modifier.height(8.dp))
        HudButton("Log set ($count)", Modifier.fillMaxWidth(), enabled = count > 0) {
            onLog(count)
            count = 0
        }
    }
}

@Composable
private fun HoldTimer(setTarget: Int, onLog: (Int) -> Unit) {
    var running by remember { mutableStateOf(false) }
    var elapsed by remember { mutableIntStateOf(0) }
    var countdown by remember { mutableIntStateOf(0) }
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(running, countdown) {
        if (!running) return@LaunchedEffect
        if (countdown > 0) {
            Sfx.play(Sound.TICK)
            delay(1000); countdown -= 1
            if (countdown == 0) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); Sfx.play(Sound.BEEP) }
            return@LaunchedEffect
        }
        while (running) {
            delay(1000)
            elapsed += 1
            if (elapsed == setTarget) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); Sfx.play(Sound.BEEP) }
        }
    }

    val inf = rememberInfiniteTransition(label = "hold")
    val breathe by inf.animateFloat(0.4f, 1f, infiniteRepeatable(tween(1000), RepeatMode.Reverse), label = "breathe")
    val spin by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(6000, easing = LinearEasing)), label = "spin")
    HudPanel(title = "Hold timer · target ${setTarget}s", cache = false) {
        val color by animateColorAsState(if (countdown > 0) Gold else if (elapsed >= setTarget) Ok else Accent, label = "holdColor")
        val prog by animateFloatAsState((elapsed / setTarget.toFloat()).coerceIn(0f, 1f), tween(950, easing = LinearEasing), label = "prog")
        Box(Modifier.align(Alignment.CenterHorizontally).size(220.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 10.dp.toPx()
                if (running) drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.25f * breathe), Color.Transparent)), size.minDimension / 2)
                drawArc(Line, -90f, 360f, false, style = Stroke(stroke), topLeft = Offset(stroke, stroke), size = Size(size.width - stroke * 2, size.height - stroke * 2))
                drawArc(color, -90f, 360f * prog, false, style = Stroke(stroke, cap = StrokeCap.Round), topLeft = Offset(stroke, stroke), size = Size(size.width - stroke * 2, size.height - stroke * 2))
                if (running) rotate(spin) {
                    drawCircle(color.copy(alpha = 0.5f), size.minDimension / 2 - stroke * 2.4f, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 18f))))
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (countdown > 0) {
                    AnimatedContent(countdown, transitionSpec = { (scaleIn(initialScale = 2f) + fadeIn()) togetherWith (scaleOut(targetScale = 0.5f) + fadeOut()) }, label = "cd") { c ->
                        Text("$c", color = Gold, fontFamily = Mono, fontSize = 72.sp, fontWeight = FontWeight.Black)
                    }
                    Text("GET READY", color = Gold, fontFamily = Mono, fontSize = 12.sp, letterSpacing = 3.sp)
                } else {
                    Text(formatSeconds(elapsed), color = color, fontFamily = Mono, fontSize = 48.sp, fontWeight = FontWeight.Black)
                    Text("/ ${setTarget}s", color = TextDim, fontFamily = Mono)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HudButton(if (running) "Pause" else if (elapsed > 0) "Resume" else "Start", Modifier.weight(1f)) {
                if (!running && elapsed == 0) countdown = 3
                running = !running
            }
            HudButton("Reset", Modifier.weight(1f), filled = false) { running = false; elapsed = 0; countdown = 0 }
        }
        Spacer(Modifier.height(8.dp))
        HudButton("Log ${elapsed}s", Modifier.fillMaxWidth(), color = Ok, enabled = elapsed > 0) {
            running = false
            onLog(elapsed)
            elapsed = 0
        }
    }
}

@Composable
private fun PulseRing(color: Color, onDone: () -> Unit) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(550, easing = LinearOutSlowInEasing)); onDone() }
    Canvas(Modifier.fillMaxSize()) {
        val r = size.minDimension / 2 * (0.78f + 0.22f * a.value)
        drawCircle(color.copy(alpha = 0.6f * (1 - a.value)), r, style = Stroke((4 * (1 - a.value) + 1).dp.toPx()))
    }
}

/** Animated demonstration + form cue + common mistakes + a link to real videos. */
@Composable
private fun HowToPanel(ex: app.ascend.calisthenics.data.Exercise) {
    val ctx = LocalContext.current
    HudPanel(title = "How to", cache = false) {
        ExerciseDemo(
            ex.id,
            Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(PanelShape)
                .background(Bg.copy(alpha = 0.55f))
                .padding(8.dp),
        )
        Spacer(Modifier.height(10.dp))
        Text(ex.cue, color = TextHi, fontSize = 15.sp, lineHeight = 22.sp)
        val mistakes = demoMistakes(ex.id)
        if (mistakes.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Label("Common mistakes", color = Danger)
            Spacer(Modifier.height(4.dp))
            mistakes.forEach { m ->
                Row(Modifier.padding(vertical = 3.dp)) {
                    Text("✗", color = Danger, fontFamily = Display, fontSize = 13.sp, modifier = Modifier.width(20.dp))
                    Text(m, color = TextDim, fontSize = 13.sp, lineHeight = 18.sp)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        HudButton("▶ Watch a real video", Modifier.fillMaxWidth(), color = Danger, filled = false) {
            val q = Uri.encode("${ex.name} proper form tutorial")
            runCatching {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$q")))
            }
        }
    }
}

package app.ascend.calisthenics.ui

import androidx.compose.ui.platform.LocalContext
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import app.ascend.calisthenics.Sound
import app.ascend.calisthenics.Sfx
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ascend.calisthenics.GameViewModel
import app.ascend.calisthenics.data.*
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class Tab(val label: String, val glyph: String) {
    STATUS("Status", "◈"),
    QUEST("Quest", "✦"),
    LIBRARY("Skills", "☰"),
    HISTORY("Log", "▦"),
    SETTINGS("Setup", "⚙"),
}

data class WorkoutTarget(val exerciseId: String, val questIndex: Int?)

private val DAY_LETTERS = listOf("M", "T", "W", "T", "F", "S", "S")

@Composable
fun AscendApp(vm: GameViewModel, requestNotifications: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val events by vm.events.collectAsStateWithLifecycle()
    val s = state ?: run {
        Box(Modifier.fillMaxSize().background(Bg))
        return
    }
    val aura = rankColor(Engine.rank(s.level).letter)
    LaunchedEffect(s.idleFx) { AnimClock.running.value = s.idleFx }
    Box(Modifier.fillMaxSize()) {
        AmbientBackground(tint = if (s.onboarded) aura else Accent)
        if (!s.onboarded) {
            Onboarding(restore = { RestoreBackupButton(vm) }) { name, diff, rest ->
                vm.onboard(name, diff, rest)
                requestNotifications()
            }
        } else {
            MainContent(s, vm, requestNotifications)
        }
        when (val e = events.firstOrNull()) {
            null -> Unit
            is GameEvent.Loot -> key(e) { LootOverlay(e.items) { vm.dismissEvent() } }
            else -> key(e) { CelebrationOverlay(e, aura) { vm.dismissEvent() } }
        }
    }
}

@Composable
private fun MainContent(s: GameState, vm: GameViewModel, requestNotifications: () -> Unit) {

    var tab by rememberSaveable { mutableStateOf(Tab.QUEST) }
    var workout by remember { mutableStateOf<WorkoutTarget?>(null) }

    // Workout slides up over the tabs; only one of them is composed once the transition ends.
    AnimatedContent(
        targetState = workout,
        contentKey = { it != null },
        transitionSpec = {
            if (targetState != null) {
                (slideInVertically(tween(380, easing = FastOutSlowInEasing)) { it } + fadeIn()) togetherWith fadeOut(tween(250))
            } else {
                fadeIn(tween(300)) togetherWith (slideOutVertically(tween(320)) { it } + fadeOut(tween(320)))
            }
        },
        label = "workout",
    ) { w ->
        if (w != null) {
            BackHandler { workout = null }
            WorkoutScreen(s, w, vm) { workout = null }
        } else {
            Scaffold(
                containerColor = Color.Transparent,
                bottomBar = {
                    NavigationBar(containerColor = Panel.copy(alpha = 0.94f)) {
                        Tab.entries.forEach { t ->
                            val selected = tab == t
                            val bounce by animateFloatAsState(
                                if (selected) 1.25f else 1f, spring(dampingRatio = 0.35f, stiffness = 500f), label = "nav",
                            )
                            NavigationBarItem(
                                selected = selected,
                                onClick = { if (!selected) Sfx.play(Sound.CLICK); tab = t },
                                icon = { Text(t.glyph, fontSize = 18.sp, modifier = Modifier.graphicsLayer { scaleX = bounce; scaleY = bounce }) },
                                label = { Text(t.label, fontSize = 11.sp) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Accent,
                                    selectedTextColor = Accent,
                                    indicatorColor = Accent.copy(alpha = 0.15f),
                                    unselectedIconColor = TextDim,
                                    unselectedTextColor = TextDim,
                                ),
                            )
                        }
                    }
                },
            ) { pad ->
                AnimatedContent(
                    targetState = tab,
                    modifier = Modifier.padding(pad),
                    transitionSpec = {
                        val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                        (slideInHorizontally(tween(320, easing = FastOutSlowInEasing)) { dir * it / 5 } + fadeIn(tween(260))) togetherWith
                            (slideOutHorizontally(tween(260)) { -dir * it / 5 } + fadeOut(tween(200)))
                    },
                    label = "tabs",
                ) { t ->
                    when (t) {
                        Tab.STATUS -> StatusScreen(s, vm)
                        Tab.QUEST -> QuestScreen(s, vm) { workout = it }
                        Tab.LIBRARY -> LibraryScreen(s) { workout = WorkoutTarget(it, null) }
                        Tab.HISTORY -> HistoryScreen(s, vm.today())
                        Tab.SETTINGS -> SettingsScreen(s, vm, requestNotifications)
                    }
                }
            }
        }
    }
}

@Composable
private fun ScreenColumn(content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

// ---------------------------------------------------------------- Onboarding

@Composable
fun Onboarding(restore: @Composable () -> Unit = {}, onDone: (String, Difficulty, Set<Int>) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var diff by rememberSaveable { mutableStateOf(Difficulty.NORMAL) }
    var rest by rememberSaveable { mutableStateOf(setOf(7)) }

    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        AscendLogo(Modifier.fillMaxWidth())
        Text(
            "Bodyweight training, run like an RPG. Clear a daily quest, level up, and unlock harder calisthenics skills. No equipment needed.",
            color = TextDim, fontSize = 15.sp,
        )
        HudPanel(title = "Registration") {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(20) },
                label = { Text("Your name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        HudPanel(title = "Difficulty") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Difficulty.entries.forEach { d -> Chip(d.label, diff == d) { diff = d } }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                when (diff) {
                    Difficulty.EASY -> "New to training, or coming back after a long break."
                    Difficulty.NORMAL -> "You can do a few push-ups and squats comfortably."
                    Difficulty.HARD -> "You already train regularly and want volume."
                },
                color = TextDim, fontSize = 13.sp,
            )
        }
        HudPanel(title = "Rest days") {
            RestDayPicker(rest) { d -> rest = if (d in rest) rest - d else if (rest.size < 6) rest + d else rest }
            Spacer(Modifier.height(8.dp))
            Text("No quest on rest days, and your streak is safe. Muscles grow while you recover.", color = TextDim, fontSize = 13.sp)
        }
        HudPanel(title = "Rules", titleColor = Gold) {
            Text(
                "• A new quest appears every day at midnight.\n" +
                    "• Each day trains a different focus: Push, Legs, Core, Full Body, plus a cardio finisher.\n" +
                    "• Targets grow as you level up. Harder variations unlock along the way.\n" +
                    "• Miss a training day and your streak resets, you lose some XP, and a penalty quest is added.",
                color = TextHi, fontSize = 14.sp, lineHeight = 21.sp,
            )
        }
        HudButton("Accept", Modifier.fillMaxWidth()) { onDone(name, diff, rest) }
        restore()
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun TypewriterTitle(text: String) {
    var shown by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        delay(250)
        while (shown < text.length) { shown++; Sfx.play(Sound.TICK, 0.8f + shown * 0.08f); delay(110) }
    }
    val inf = rememberInfiniteTransition(label = "title")
    val glow by inf.animateFloat(0.55f, 1f, infiniteRepeatable(tween(1500), RepeatMode.Reverse), label = "glow")
    val cursor by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "cursor")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text.take(shown), color = Accent, fontFamily = Mono, fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = 8.sp,
            style = androidx.compose.ui.text.TextStyle(shadow = Shadow(Accent.copy(alpha = glow), blurRadius = 28f * glow)),
        )
        Box(Modifier.size(width = 14.dp, height = 32.dp).graphicsLayer { alpha = if (shown < text.length) 1f else cursor }.background(Accent))
    }
}

@Composable
fun RestDayPicker(selected: Set<Int>, onToggle: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DAY_LETTERS.forEachIndexed { i, l -> Chip(l, (i + 1) in selected) { onToggle(i + 1) } }
    }
}

// ---------------------------------------------------------------- Status

@Composable
fun StatusScreen(s: GameState, vm: GameViewModel) {
    val rank = Engine.rank(s.level)
    val need = Engine.xpToNext(s.level)
    ScreenColumn {
        item {
            HudPanel(title = "Status", cache = false) {
                Box(Modifier.fillMaxWidth().height(250.dp)) {
                    HeroView(rank.letter, Modifier.fillMaxSize())
                    RankEmblem(rank.letter, Modifier.align(Alignment.BottomStart), size = 84.dp)
                    Column(Modifier.align(Alignment.TopEnd), horizontalAlignment = Alignment.End) {
                        Text("LV", color = Cyan, fontFamily = Display, fontSize = 14.sp)
                        AnimeText("${s.level}", 48.sp, fill = Brush.verticalGradient(listOf(Color.White, Gold)), outlineWidth = 6.dp)
                    }
                }
                Spacer(Modifier.height(4.dp))
                AnimeText(s.name, 28.sp, fill = Brush.verticalGradient(listOf(Color.White, Color(0xFFFFB3D4))), align = TextAlign.Start, outlineWidth = 5.dp)
                Text("${rank.letter}-Rank · ${rank.title}", color = rankColor(rank.letter), fontFamily = Display, fontSize = 13.sp)
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Label("Experience")
                    Text("${animatedInt(s.xp)} / $need XP", color = TextDim, fontFamily = Mono, fontSize = 12.sp)
                }
                Spacer(Modifier.height(6.dp))
                Meter(s.xp / need.toFloat(), height = 10.dp, shimmer = true)
            }
        }
        item {
            HudPanel(title = "Attributes") {
                val max = maxOf(10, Stat.entries.maxOf { s.stat(it) })
                Stat.entries.forEach { st ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 5.dp)) {
                        Text(st.short, color = statColor(st), fontFamily = Display, modifier = Modifier.width(72.dp), maxLines = 1, softWrap = false)
                        Box(Modifier.weight(1f)) { Meter(s.stat(st) / max.toFloat(), color = statColor(st)) }
                        Text("${animatedInt(s.stat(st))}", color = TextHi, fontFamily = Mono, textAlign = TextAlign.End, modifier = Modifier.width(48.dp))
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("Attributes grow each time you clear a quest exercise. Harder moves give more.", color = TextDim, fontSize = 12.sp)
            }
        }
        item {
            HudPanel(title = "Record") {
                val reps = s.totals.filterKeys { Exercises.get(it).measure == Measure.REPS }.values.sum()
                val secs = s.totals.filterKeys { Exercises.get(it).measure == Measure.SECONDS }.values.sum()
                KeyValue("Current streak", "${s.streak} days", Gold)
                KeyValue("Best streak", "${s.bestStreak} days")
                KeyValue("Quests cleared", "${s.days.values.count { it.completed }}")
                KeyValue("Total reps", "${animatedInt(reps)}")
                KeyValue("Time under tension", formatSeconds(secs))
                KeyValue("Lifetime XP", "${animatedInt(s.totalXp.toInt())}")
            }
        }
        item { InventoryPanel(s) { vm.useItem(it); Sfx.play(Sound.USE) } }
        item { BestiaryPanel(s) }
        val next = Exercises.all.filter { it.unlockLevel > s.level }.sortedBy { it.unlockLevel }.take(3)
        if (next.isNotEmpty()) {
            item {
                HudPanel(title = "Next unlocks") {
                    next.forEach { KeyValue(it.name, "Lv ${it.unlockLevel}", TextDim) }
                }
            }
        }
        if (s.log.isNotEmpty()) {
            item {
                HudPanel(title = "System log") {
                    s.log.take(12).forEach { e ->
                        Row(Modifier.padding(vertical = 4.dp)) {
                            Text(e.date.substring(5), color = TextDim, fontFamily = Mono, fontSize = 12.sp, modifier = Modifier.width(48.dp))
                            Text(e.text, color = logColor(e.kind), fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

fun statColor(s: Stat): Color = when (s) {
    Stat.STR -> Color(0xFFFF8A5B)
    Stat.AGI -> Cyan
    Stat.END -> Ok
    Stat.CORE -> Accent
}

private fun logColor(kind: String) = when (kind) {
    "penalty" -> Danger
    "level", "rank" -> Gold
    "unlock" -> Accent
    "item" -> Color(0xFFB07CFF)
    else -> TextHi
}

fun formatSeconds(total: Int): String {
    val h = total / 3600
    val m = (total % 3600) / 60
    val sec = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

fun unit(ex: Exercise) = if (ex.measure == Measure.SECONDS) "s" else "reps"

// ---------------------------------------------------------------- Quest

@Composable
fun QuestScreen(s: GameState, vm: GameViewModel, onTrain: (WorkoutTarget) -> Unit) {
    val today = vm.today()
    val rec = s.days[today.toString()]
    val remaining by produceState(initialValue = timeToMidnight()) {
        while (true) { value = timeToMidnight(); delay(1000) }
    }

    ScreenColumn {
        item {
            HudPanel(title = "Daily quest", border = if (rec?.completed == true) Gold else Accent.copy(alpha = 0.5f)) {
                val dateText = today.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault()))
                Text(dateText, color = TextDim, fontSize = 13.sp)
                AnimeText(
                    if (rec == null) "…" else if (rec.rest) "Rest day" else "${rec.focus}!",
                    30.sp, fill = Brush.verticalGradient(listOf(Color.White, Color(0xFFFFB3D4))), align = TextAlign.Start, outlineWidth = 5.dp,
                )
                if (rec != null && rec.items.isNotEmpty()) {
                    val done = rec.items.count { it.done }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Label("$done / ${rec.items.size} cleared")
                        Label(if (rec.completed) "complete" else "ends in $remaining", color = if (rec.completed) Gold else Danger)
                    }
                    Spacer(Modifier.height(6.dp))
                    Meter(done / rec.items.size.toFloat(), color = if (rec.completed) Gold else Accent)
                }
            }
        }

        val sp = rec?.let { Engine.species(it) }
        if (rec != null && sp != null) {
            item {
                val lvl = Engine.dayLevel(rec, s)
                HudPanel(title = if (sp == Species.WARDEN) "Penalty boss" else "Today's monster", cache = false,
                    border = if (sp == Species.WARDEN) Danger else Line,
                    titleColor = if (sp == Species.WARDEN) Danger else Accent) {
                    MonsterBattle(sp, Engine.monsterName(sp, lvl), rankColor(Engine.rank(lvl).letter),
                        Engine.hp(rec, lvl), Engine.maxHp(rec, lvl))
                    Text(
                        if (rec.completed) "Defeated. It will return stronger tomorrow." else "Every rep you log deals damage. Clear all exercises to slay it.",
                        color = TextDim, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        if (rec != null && rec.completed) {
            item {
                HudPanel(title = "Quest cleared", border = Gold, titleColor = Gold) {
                    Text("+${rec.xpEarned} XP earned today. Streak: ${s.streak} days.", color = TextHi, fontSize = 15.sp)
                    Text("Come back tomorrow for a new quest. Extra work in Skills earns bonus XP.", color = TextDim, fontSize = 13.sp)
                }
            }
        }

        if (rec != null && rec.rest && rec.items.isEmpty()) {
            item {
                HudPanel(title = "Recovery", cache = false) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        MonsterView(Species.SLIME, rankColor(Engine.rank(s.level).letter), Modifier.size(140.dp), asleep = true)
                        Text("z Z z", color = TextDim, fontFamily = Mono, fontSize = 18.sp, modifier = Modifier.align(Alignment.TopEnd).padding(end = 60.dp, top = 10.dp))
                    }
                    Text(
                        "No quest today. Your streak is protected.\nGo for a walk, stretch, sleep well. You can still train freely in Skills for bonus XP.",
                        color = TextHi, fontSize = 15.sp, lineHeight = 22.sp,
                    )
                }
            }
        }

        if (rec != null) {
            items(rec.items.size) { i ->
                QuestItemCard(rec.items[i], locked = rec.completed,
                    onTrain = { onTrain(WorkoutTarget(rec.items[i].exerciseId, i)) },
                    onComplete = { vm.addProgress(i, rec.items[i].target - rec.items[i].progress) },
                )
            }
            if (!rec.completed && rec.items.isNotEmpty()) {
                item {
                    val bonus = Engine.completionBonus(s, rec)
                    val extras = buildList {
                        if (s.boosts > 0) add("Elixir ×2")
                        if (Engine.relicMult(s, rec) > 1.0) add("Trophy +15%")
                    }
                    Text(
                        "Completion reward: +$bonus XP bonus${if (extras.isEmpty()) "" else " (${extras.joinToString()})"}, a loot chest, attribute points, streak +1.",
                        color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun QuestItemCard(item: QuestItem, locked: Boolean, onTrain: () -> Unit, onComplete: () -> Unit) {
    val ex = Exercises.get(item.exerciseId)
    val pulse = if (item.penalty && !item.done) {
        val inf = rememberInfiniteTransition(label = "penalty")
        inf.animateFloat(0.35f, 1f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "p").value
    } else 1f
    val border = when {
        item.done -> Ok.copy(alpha = 0.6f)
        item.penalty -> Danger.copy(alpha = pulse)
        else -> Line
    }
    var confirm by remember { mutableStateOf(false) }
    HudPanel(border = border, onClick = if (!item.done && !locked) onTrain else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (item.penalty) Label("Penalty", color = Danger)
                Text(ex.name, color = TextHi, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text("${ex.category.label} · ${ex.stat.short}", color = TextDim, fontSize = 12.sp)
            }
            Text(
                "${animatedInt(item.progress, 500)}/${item.target} ${unit(ex)}",
                color = if (item.done) Ok else TextHi, fontFamily = Mono, fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.height(8.dp))
        Meter(item.progress / item.target.toFloat(), color = if (item.done) Ok else if (item.penalty) Danger else Accent)
        if (!item.done) {
            Spacer(Modifier.height(8.dp))
            Text("Suggested sets: ${Engine.sets(ex, item.target).joinToString(" · ")}", color = TextDim, fontSize = 12.sp)
            if (!locked) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HudButton("Train", Modifier.weight(1f), onClick = onTrain)
                    HudButton("Done", Modifier.weight(1f), color = Ok, filled = false) { confirm = true }
                }
            }
        } else {
            Spacer(Modifier.height(6.dp))
            val pop = remember { Animatable(0f) }
            LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 400f)) }
            Label("✓ Cleared", color = Ok, modifier = Modifier.graphicsLayer {
                scaleX = pop.value; scaleY = pop.value; transformOrigin = TransformOrigin(0f, 0.5f)
            })
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            containerColor = PanelHi,
            title = { Text("Mark as done?") },
            text = { Text("Log all ${item.target} ${unit(ex)} of ${ex.name}. Only do this if you really finished them.") },
            confirmButton = { TextButton({ confirm = false; onComplete() }) { Text("I did it") } },
            dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } },
        )
    }
}

private fun timeToMidnight(): String {
    val now = LocalDateTime.now()
    val d = Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay())
    return "%02d:%02d:%02d".format(d.toHours(), d.toMinutesPart(), d.toSecondsPart())
}

// ---------------------------------------------------------------- Library

@Composable
fun LibraryScreen(s: GameState, onTrain: (String) -> Unit) {
    var filter by rememberSaveable { mutableStateOf<Category?>(null) }
    val list = Exercises.all.filter { filter == null || it.category == filter }.sortedBy { it.unlockLevel }
    ScreenColumn {
        item {
            Column {
                Label("Skill library · bodyweight only", color = Accent)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    Chip("All", filter == null) { filter = null }
                    Category.entries.forEach { c -> Chip(c.label, filter == c) { filter = c } }
                }
            }
        }
        items(list, key = { it.id }) { ex ->
            val unlocked = ex.unlockLevel <= s.level
            HudPanel(border = if (unlocked) Line else Line.copy(alpha = 0.4f), onClick = if (unlocked) ({ onTrain(ex.id) }) else null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(ex.name, color = if (unlocked) TextHi else TextDim, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text("${ex.category.label} · ${ex.stat.label} · ${if (ex.measure == Measure.SECONDS) "hold" else "reps"}", color = TextDim, fontSize = 12.sp)
                    }
                    Tier(ex.tier, if (unlocked) Gold else Line)
                }
                Spacer(Modifier.height(6.dp))
                if (unlocked) {
                    Text(ex.cue, color = TextDim, fontSize = 13.sp)
                    val total = s.totals[ex.id] ?: 0
                    if (total > 0) {
                        Spacer(Modifier.height(6.dp))
                        val best = s.bests[ex.id] ?: 0
                        Text(
                            if (ex.measure == Measure.SECONDS) "Lifetime ${formatSeconds(total)} · best hold ${best}s" else "Lifetime $total reps · best set $best",
                            color = Accent, fontSize = 12.sp, fontFamily = Mono,
                        )
                    }
                } else {
                    Label("🔒 Unlocks at level ${ex.unlockLevel}")
                }
            }
        }
    }
}

// ---------------------------------------------------------------- History

@Composable
fun HistoryScreen(s: GameState, today: LocalDate) {
    val first = s.days.keys.minOrNull()?.let(LocalDate::parse) ?: today
    val start0 = today.minusDays(34)
    val start = start0.minusDays((start0.dayOfWeek.value - 1).toLong())
    val weeks = ((today.toEpochDay() - start.toEpochDay()) / 7 + 1).toInt()

    ScreenColumn {
        item {
            HudPanel(title = "Last 5 weeks") {
                Row(Modifier.fillMaxWidth()) {
                    DAY_LETTERS.forEach { Text(it, color = TextDim, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) }
                }
                Spacer(Modifier.height(6.dp))
                repeat(weeks) { w ->
                    Row(Modifier.fillMaxWidth()) {
                        repeat(7) { d ->
                            val date = start.plusDays((w * 7 + d).toLong())
                            val rec = s.days[date.toString()]
                            val color = when {
                                date > today || date < first -> Color.Transparent
                                rec?.completed == true -> Accent
                                rec?.rest == true || (rec == null && date.dayOfWeek.value in s.restDays) -> Line
                                date == today -> Color.Transparent
                                else -> Danger.copy(alpha = 0.7f)
                            }
                            val cellPop = remember { Animatable(0f) }
                            LaunchedEffect(Unit) {
                                delay((w * 7 + d) * 14L)
                                cellPop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 500f))
                            }
                            Box(Modifier.weight(1f).aspectRatio(1f).padding(3.dp).graphicsLayer { scaleX = cellPop.value; scaleY = cellPop.value }) {
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(color)
                                        .then(if (date == today) Modifier.border(1.5.dp, Gold, RoundedCornerShape(4.dp)) else Modifier),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (date <= today) Text("${date.dayOfMonth}", color = if (color == Color.Transparent) TextDim else Color.White, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Legend(Accent, "Cleared"); Legend(Danger, "Missed"); Legend(Line, "Rest")
                }
            }
        }
        val past = s.days.values.sortedByDescending { it.date }.take(60)
        items(past, key = { it.date }) { r ->
            HudPanel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(LocalDate.parse(r.date).format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())), color = TextHi, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (r.rest && r.items.isEmpty()) "Rest" else "${r.focus} · ${r.items.count { it.done }}/${r.items.size}",
                            color = TextDim, fontSize = 12.sp,
                        )
                    }
                    val (txt, c) = when {
                        r.completed -> "CLEARED" to Ok
                        r.rest && r.items.isEmpty() -> "REST" to TextDim
                        r.date == today.toString() -> "IN PROGRESS" to Accent
                        else -> "FAILED" to Danger
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Label(txt, color = c)
                        if (r.xpEarned + r.freeXp > 0) Text("+${r.xpEarned + r.freeXp} XP", color = Gold, fontFamily = Mono, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun Legend(c: Color, t: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(c))
        Spacer(Modifier.width(5.dp))
        Text(t, color = TextDim, fontSize = 12.sp)
    }
}

// ---------------------------------------------------------------- Settings

@Composable
fun SettingsScreen(s: GameState, vm: GameViewModel, requestNotifications: () -> Unit) {
    var name by remember(s.name) { mutableStateOf(s.name) }
    var resetDialog by remember { mutableStateOf(false) }
    ScreenColumn {
        item {
            HudPanel(title = "Profile") {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(20); if (name.isNotBlank()) vm.setName(name.trim()) },
                    label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        item {
            HudPanel(title = "Difficulty") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Difficulty.entries.forEach { d -> Chip(d.label, s.difficulty == d) { vm.setDifficulty(d) } }
                }
                Spacer(Modifier.height(6.dp))
                Text("Applies from the next quest. Easy ×0.7, Normal ×1.0, Hard ×1.4 volume.", color = TextDim, fontSize = 12.sp)
            }
        }
        item {
            HudPanel(title = "Rest days") {
                RestDayPicker(s.restDays) { vm.toggleRestDay(it) }
                Spacer(Modifier.height(6.dp))
                Text("Applies from tomorrow. 1–2 rest days a week is a good default.", color = TextDim, fontSize = 12.sp)
            }
        }
        item {
            HudPanel(title = "Reminder") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Daily reminder if the quest isn't done", color = TextHi, modifier = Modifier.weight(1f))
                    Switch(
                        checked = s.remindersOn,
                        onCheckedChange = {
                            vm.setReminder(it, s.reminderHour, s.reminderMinute)
                            if (it) requestNotifications()
                        },
                    )
                }
                if (s.remindersOn) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip("−1h", false) { vm.setReminder(true, (s.reminderHour + 23) % 24, s.reminderMinute) }
                        Chip("−15m", false) { vm.setReminder(true, s.reminderHour, (s.reminderMinute + 45) % 60) }
                        Text("%02d:%02d".format(s.reminderHour, s.reminderMinute), color = Accent, fontFamily = Mono, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Chip("+15m", false) { vm.setReminder(true, s.reminderHour, (s.reminderMinute + 15) % 60) }
                        Chip("+1h", false) { vm.setReminder(true, (s.reminderHour + 1) % 24, s.reminderMinute) }
                    }
                }
            }
        }
        item {
            HudPanel(title = "Sound") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Sound effects", color = TextHi, modifier = Modifier.weight(1f))
                    Switch(checked = s.soundOn, onCheckedChange = { vm.setSound(it); if (it) Sfx.play(Sound.LOOT) })
                }
                Text("Plays at your media volume.", color = TextDim, fontSize = 12.sp)
            }
        }
        item {
            HudPanel(title = "Performance") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Idle animations", color = TextHi, modifier = Modifier.weight(1f))
                    Switch(checked = s.idleFx, onCheckedChange = { vm.setIdleFx(it) })
                }
                Text(
                    "Monsters breathing, hero aura, falling petals. Turn off if your phone lags or to save battery. Hits, kills, loot and level-ups stay animated.",
                    color = TextDim, fontSize = 12.sp,
                )
            }
        }
        item { BackupPanel(vm) }
        item {
            HudPanel(title = "Danger zone", titleColor = Danger) {
                Text("Erase all progress and start over at level 1.", color = TextDim, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                HudButton("Reset progress", color = Danger, filled = false) { resetDialog = true }
            }
        }
    }
    if (resetDialog) {
        AlertDialog(
            onDismissRequest = { resetDialog = false },
            containerColor = PanelHi,
            title = { Text("Reset everything?") },
            text = { Text("Level, XP, attributes, streaks and history will be deleted. This cannot be undone.") },
            confirmButton = { TextButton({ resetDialog = false; vm.resetAll() }) { Text("Reset", color = Danger) } },
            dismissButton = { TextButton({ resetDialog = false }) { Text("Cancel") } },
        )
    }
}

// ---------------------------------------------------------------- Bestiary

@Composable
private fun BestiaryPanel(s: GameState) {
    HudPanel(title = "Bestiary") {
        val aura = rankColor(Engine.rank(s.level).letter)
        Species.entries.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { sp ->
                    val kills = s.bestiary[sp.name] ?: 0
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Bg.copy(alpha = 0.5f))
                            .padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        MonsterView(
                            sp, aura, animated = false, modifier =
                            Modifier.size(72.dp).then(
                                if (kills > 0) Modifier else Modifier
                                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                                    .drawWithContent { drawContent(); drawRect(Color(0xFF232B42), blendMode = BlendMode.SrcIn) },
                            ),
                        )
                        Text(if (kills > 0) sp.title else "???", color = if (kills > 0) TextHi else TextDim,
                            fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 2, fontWeight = FontWeight.SemiBold)
                        Text("×$kills", color = if (kills > 0) Gold else TextDim, fontFamily = Mono, fontSize = 12.sp)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(8.dp))
        }
        Text("Each focus day summons a different monster. Skip a day and something worse shows up.", color = TextDim, fontSize = 12.sp)
    }
}

// ---------------------------------------------------------------- Backup

/** Picker + confirmation for importing a backup file. [launch] opens the file picker. */
@Composable
private fun rememberBackupImporter(vm: GameViewModel, onResult: (String) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    var pendingImport by remember { mutableStateOf<String?>(null) }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }
            .onSuccess { pendingImport = it }
            .onFailure { onResult("Couldn't read that file.") }
    }
    pendingImport?.let { text ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            containerColor = PanelHi,
            title = { Text("Import this backup?") },
            text = { Text("Progress on this phone will be replaced by the backup.") },
            confirmButton = {
                TextButton({
                    pendingImport = null
                    onResult(if (vm.importJson(text)) "Progress imported. Welcome back!" else "That file isn't an Ascend backup.")
                }) { Text("Import", color = Gold) }
            },
            dismissButton = { TextButton({ pendingImport = null }) { Text("Cancel") } },
        )
    }
    return { importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
}

/** On the welcome screen: restore instead of starting over. */
@Composable
private fun RestoreBackupButton(vm: GameViewModel) {
    var message by remember { mutableStateOf<String?>(null) }
    val launch = rememberBackupImporter(vm) { message = it }
    HudButton("Have a backup? Restore it", Modifier.fillMaxWidth(), color = Cyan, filled = false, onClick = launch)
    message?.let { Text(it, color = Danger, fontSize = 13.sp) }
}

/** Export / import the whole save as a JSON file (Downloads, Drive, anywhere the user picks). */
@Composable
private fun BackupPanel(vm: GameViewModel) {
    val ctx = LocalContext.current
    var message by remember { mutableStateOf<String?>(null) }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        message = runCatching {
            val text = vm.exportJson() ?: error("nothing to export")
            ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
            "Progress exported."
        }.getOrElse { "Export failed: ${it.message}" }
    }
    val launchImport = rememberBackupImporter(vm) { message = it }

    HudPanel(title = "Backup") {
        Text("Save your progress to a file, then import it after reinstalling or on a new phone.", color = TextDim, fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HudButton("Export", Modifier.weight(1f)) {
                exporter.launch("ascend-backup-${LocalDate.now()}.json")
            }
            HudButton("Import", Modifier.weight(1f), filled = false, onClick = launchImport)
        }
        message?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = if (it.startsWith("Progress")) Ok else Danger, fontSize = 13.sp)
        }
    }
}

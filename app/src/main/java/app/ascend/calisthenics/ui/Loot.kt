package app.ascend.calisthenics.ui

import androidx.compose.ui.res.imageResource
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ascend.calisthenics.Sfx
import app.ascend.calisthenics.Sound
import app.ascend.calisthenics.data.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

fun rarityColor(r: Rarity): Color = when (r) {
    Rarity.COMMON -> Color(0xFFC3CAD9)
    Rarity.RARE -> Color(0xFF5BD6FF)
    Rarity.EPIC -> Color(0xFFB07CFF)
    Rarity.LEGENDARY -> Gold
}

// ================================================================ Item icons

@Composable
fun ItemIcon(id: String, modifier: Modifier = Modifier, glow: Boolean = true) {
    val item = Items.get(id)
    val rc = rarityColor(item.rarity)
    val clock = rememberTime(20)
    val art = Art.item(id)?.let { ImageBitmap.imageResource(it) }
    Canvas(modifier.graphicsLayer()) {
        val t = (clock.value % 3f) / 3f * (2 * PI).toFloat()
        if (glow) {
            val a = 0.25f + 0.12f * sin(t)
            drawCircle(Brush.radialGradient(listOf(rc.copy(alpha = a), Color.Transparent), center, size.minDimension / 2), size.minDimension / 2)
        }
        when {
            art != null -> {
                val bob = sin(t) * size.height * 0.03f
                drawFitted(art, Offset(center.x, size.height * 0.92f + bob), size.minDimension * 0.84f)
            }
        }
    }
}

// ================================================================ Treasure chest

private fun DrawScope.drawChest(open: Float, beam: Color, closed: ImageBitmap, opened: ImageBitmap) {
    val w = size.width; val h = size.height; val cx = w / 2
    if (open > 0f) {
        // light bursting up out of the chest
        val top = h * 0.42f
        val beamPath = Path().apply {
            moveTo(cx - w * 0.3f, top); lineTo(cx + w * 0.3f, top)
            lineTo(cx + w * 0.5f, 0f); lineTo(cx - w * 0.5f, 0f); close()
        }
        drawPath(beamPath, Brush.verticalGradient(listOf(Color.Transparent, beam.copy(alpha = 0.65f * open)), 0f, top))
        drawCircle(Brush.radialGradient(listOf(beam.copy(alpha = 0.7f * open), Color.Transparent), Offset(cx, top), w * 0.45f), w * 0.45f, Offset(cx, top))
    }
    drawFitted(if (open < 0.3f) closed else opened, Offset(cx, h * 0.98f), w * 0.95f)
}

@Composable
fun LootOverlay(items: List<String>, onDismiss: () -> Unit) {
    val best = items.maxOf { Items.get(it).rarity }
    val beam = rarityColor(best)
    val drop = remember { Animatable(-1f) }
    val shake = remember { Animatable(0f) }
    val open = remember { Animatable(0f) }
    val burst = remember { Animatable(0f) }
    var revealed by remember { mutableIntStateOf(0) }
    val chestImg = ImageBitmap.imageResource(app.ascend.calisthenics.R.drawable.art_chest)
    val chestOpenImg = ImageBitmap.imageResource(app.ascend.calisthenics.R.drawable.art_chest_open)
    var canDismiss by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(150)
        drop.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 260f))
        repeat(3) { i ->
            Sfx.play(Sound.CHEST_SHAKE, 1f + i * 0.12f)
            shake.snapTo(0f); shake.animateTo(1f, tween(220))
            delay(110)
        }
        Sfx.play(if (best == Rarity.LEGENDARY) Sound.LEGENDARY else Sound.LOOT)
        launch { burst.animateTo(1f, tween(1200, easing = LinearOutSlowInEasing)) }
        open.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 200f))
        items.indices.forEach { _ ->
            revealed++
            Sfx.play(Sound.TICK, 1.4f)
            delay(260)
        }
        delay(300)
        canDismiss = true
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.85f))
            .clickable(remember { MutableInteractionSource() }, indication = null) { if (canDismiss) onDismiss() },
        contentAlignment = Alignment.Center,
    ) {
        SpeedLines(beam.copy(alpha = 0.55f * open.value.coerceIn(0f, 1f)))
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Text("戦利品", color = beam, fontSize = 16.sp, fontWeight = FontWeight.Black, letterSpacing = 4.sp)
            AnimeText("LOOT!!", 40.sp, fill = Brush.verticalGradient(listOf(Color.White, beam)), outlineWidth = 7.dp)
            Spacer(Modifier.height(8.dp))
            Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
                Burst(burst.value, beam, Modifier.fillMaxSize(), count = 36, seed = items.hashCode())
                val s = shake.value
                Canvas(
                    Modifier
                        .size(180.dp)
                        .graphicsLayer {
                            translationY = drop.value * 500.dp.toPx()
                            rotationZ = sin(s * PI.toFloat() * 4) * 8f * (1 - s)
                            val sq = 1f + 0.08f * sin(s * PI.toFloat())
                            scaleX = sq; scaleY = 2f - sq
                        },
                ) { drawChest(open.value.coerceIn(0f, 1f), beam, chestImg, chestOpenImg) }
            }
            Spacer(Modifier.height(8.dp))
            items.take(revealed).forEach { id -> LootCard(id) }
            Spacer(Modifier.height(16.dp))
            Text(if (canDismiss) "TAP TO CONTINUE" else " ", color = TextDim, fontFamily = Mono, fontSize = 12.sp, letterSpacing = 3.sp)
        }
    }
}

@Composable
private fun LootCard(id: String) {
    val item = Items.get(id)
    val c = rarityColor(item.rarity)
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 300f)) }
    Row(
        Modifier
            .padding(vertical = 5.dp)
            .fillMaxWidth()
            .graphicsLayer { scaleX = pop.value; scaleY = pop.value; alpha = pop.value.coerceIn(0f, 1f) }
            .clip(PanelShape)
            .background(c.copy(alpha = 0.1f))
            .border(1.5.dp, c, PanelShape)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ItemIcon(id, Modifier.size(54.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Label(item.rarity.label, color = c)
            Text(item.name, color = TextHi, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(item.desc, color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
}

// ================================================================ Inventory

@Composable
fun InventoryPanel(s: GameState, onUse: (String) -> Unit) {
    var selected by remember { mutableStateOf<String?>(null) }
    HudPanel(title = "Inventory", cache = false) {
        val owned = Items.all.filter { it.kind != ItemKind.RELIC && s.count(it.id) > 0 }
        if (owned.isEmpty()) {
            Text("Empty. Slay monsters to earn loot.", color = TextDim, fontSize = 13.sp)
        } else {
            owned.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { item ->
                        ItemSlot(item, s.count(item.id), Modifier.weight(1f)) { selected = item.id }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        if (s.boosts > 0) {
            Spacer(Modifier.height(4.dp))
            Text("⚗ Elixir active: next ${if (s.boosts > 1) "${s.boosts} quests'" else "quest's"} XP bonus ×2", color = Gold, fontSize = 13.sp)
        }
        Spacer(Modifier.height(12.dp))
        Label("Trophies", color = Gold)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Species.entries.forEach { sp ->
                val id = Items.relicId(sp)
                val has = id in s.relics
                Box(
                    Modifier
                        .weight(1f)
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Bg.copy(alpha = 0.5f))
                        .border(1.dp, if (has) Gold else Line, RoundedCornerShape(8.dp))
                        .clickable { selected = id },
                    contentAlignment = Alignment.Center,
                ) {
                    ItemIcon(
                        id,
                        Modifier.fillMaxSize().padding(4.dp).then(
                            if (has) Modifier else Modifier
                                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                                .drawWithContent { drawContent(); drawRect(Color(0xFF232B42), blendMode = BlendMode.SrcIn) },
                        ),
                        glow = has,
                    )
                }
            }
        }
    }

    selected?.let { id ->
        val item = Items.get(id)
        val has = if (item.kind == ItemKind.RELIC) id in s.relics else s.count(id) > 0
        AlertDialog(
            onDismissRequest = { selected = null },
            containerColor = PanelHi,
            icon = { ItemIcon(id, Modifier.size(72.dp)) },
            title = { Text(if (has || item.kind != ItemKind.RELIC) item.name else "??? Trophy", textAlign = TextAlign.Center) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Label(item.rarity.label, color = rarityColor(item.rarity))
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (has || item.kind != ItemKind.RELIC) item.desc else "Rare drop from the ${Species.entries.first { Items.relicId(it) == id }.title}.",
                        color = TextHi, textAlign = TextAlign.Center,
                    )
                    if (item.kind != ItemKind.RELIC) {
                        Spacer(Modifier.height(6.dp))
                        Text("Owned: ${s.count(id)}", color = TextDim, fontFamily = Mono, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                if (item.kind == ItemKind.CONSUMABLE && has) {
                    TextButton({ onUse(id); selected = null }) { Text("Use", color = Gold) }
                }
            },
            dismissButton = { TextButton({ selected = null }) { Text("Close") } },
        )
    }
}

@Composable
private fun ItemSlot(item: Item, count: Int, modifier: Modifier, onClick: () -> Unit) {
    val c = rarityColor(item.rarity)
    Box(
        modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(c.copy(alpha = 0.08f))
            .border(1.dp, c.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
    ) {
        ItemIcon(item.id, Modifier.fillMaxSize().padding(6.dp))
        Text(
            "×$count", color = TextHi, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 12.sp,
            modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp),
        )
    }
}

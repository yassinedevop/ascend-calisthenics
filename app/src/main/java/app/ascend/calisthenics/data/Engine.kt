package app.ascend.calisthenics.data

import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

sealed interface GameEvent {
    data class LevelUp(val level: Int) : GameEvent
    data class RankUp(val rank: Rank) : GameEvent
    data class Unlocked(val names: List<String>) : GameEvent
    data class QuestComplete(val bonusXp: Int, val streak: Int, val monster: String, val species: Species?) : GameEvent
    data class Penalty(val missedDays: Int, val xpLost: Int) : GameEvent
    data class Loot(val items: List<String>) : GameEvent
    data class ShieldUsed(val count: Int) : GameEvent
}

data class Rank(val letter: String, val title: String)

data class Outcome(val state: GameState, val events: List<GameEvent> = emptyList())

object Engine {
    const val FREE_XP_DAILY_CAP = 100
    private const val LOG_LIMIT = 60

    fun xpToNext(level: Int): Int = 100 + (level - 1) * 35

    fun rank(level: Int): Rank = when {
        level >= 70 -> Rank("S", "Ascendant")
        level >= 50 -> Rank("A", "Elite")
        level >= 35 -> Rank("B", "Veteran")
        level >= 20 -> Rank("C", "Adept")
        level >= 10 -> Rank("D", "Apprentice")
        else -> Rank("E", "Novice")
    }

    /** Daily amount for an exercise: grows ~6% per level since it unlocked. */
    fun target(ex: Exercise, level: Int, diff: Difficulty): Int {
        val over = (level - ex.unlockLevel).coerceAtLeast(0)
        val raw = ex.base * (1 + 0.06 * over) * diff.mult
        return when {
            ex.measure == Measure.SECONDS -> max(10, (raw / 5).roundToInt() * 5)
            raw < 20 -> max(3, raw.roundToInt())
            else -> (raw / 5).roundToInt() * 5
        }
    }

    /** Suggested set split, e.g. 30 reps -> [10, 10, 10]. */
    fun sets(ex: Exercise, target: Int): List<Int> {
        val n = when {
            ex.measure == Measure.SECONDS -> if (target >= 60) 3 else if (target >= 30) 2 else 1
            target >= 40 -> 4
            target >= 15 -> 3
            target >= 8 -> 2
            else -> 1
        }
        val base = target / n
        val extra = target % n
        return List(n) { i -> base + if (i < extra) 1 else 0 }
    }

    fun itemXp(ex: Exercise, penalty: Boolean): Int = if (penalty) 5 else 8 + 6 * ex.tier

    fun focusFor(date: LocalDate): String = when (Math.floorMod(date.toEpochDay(), 4L).toInt()) {
        0 -> "Push"
        1 -> "Legs"
        2 -> "Core"
        else -> "Full Body"
    }

    fun isRestDay(s: GameState, date: LocalDate) = date.dayOfWeek.value in s.restDays

    fun generateDay(s: GameState, date: LocalDate): DayRecord {
        if (isRestDay(s, date)) return DayRecord(date.toString(), "Rest", emptyList(), rest = true)
        val focus = focusFor(date)
        val rnd = Random(date.toEpochDay() * 31 + s.level)
        val chosen = mutableListOf<Exercise>()

        fun pick(cat: Category, n: Int) {
            // The hardest few unlocked moves of the category, shuffled for variety.
            val pool = Exercises.unlocked(s.level, cat)
                .filter { it !in chosen }
                .sortedByDescending { it.unlockLevel }
                .take(n + 2)
                .shuffled(rnd)
                .take(n)
            chosen += pool
        }

        when (focus) {
            "Push" -> { pick(Category.PUSH, 3); if (chosen.size < 3) pick(Category.CORE, 3 - chosen.size) }
            "Legs" -> pick(Category.LEGS, 3)
            "Core" -> pick(Category.CORE, 3)
            else -> { pick(Category.PUSH, 1); pick(Category.LEGS, 1); pick(Category.CORE, 1) }
        }
        pick(Category.CARDIO, 1) // finisher

        val items = chosen.map { QuestItem(it.id, target(it, s.level, s.difficulty)) }
        return DayRecord(date.toString(), focus, items, level = s.level)
    }

    fun penaltyItems(s: GameState): List<QuestItem> {
        val lvl = max(s.level, 4)
        val burpee = Exercises.get("burpee")
        val wallSit = Exercises.get("wall_sit")
        return listOf(
            QuestItem(burpee.id, target(burpee, lvl, s.difficulty) * 2, penalty = true),
            QuestItem(wallSit.id, target(wallSit, lvl, s.difficulty) * 2, penalty = true),
        )
    }

    /**
     * Closes every day between the last processed date and today, applies penalties
     * for missed training days, and makes sure today's quest exists.
     */
    fun catchUp(s0: GameState, today: LocalDate): Outcome {
        var s = s0
        val events = mutableListOf<GameEvent>()
        val last = s.lastProcessed?.let(LocalDate::parse)
        var missed = 0
        if (last != null && last < today) {
            var d: LocalDate = last
            while (d < today) {
                val rec = s.days[d.toString()]
                val rest = rec?.rest ?: isRestDay(s, d)
                if (!rest && rec?.completed != true) missed++
                d = d.plusDays(1)
            }
        }
        if (missed > 0 && s.count(Items.SHIELD) > 0) {
            val used = min(missed, s.count(Items.SHIELD))
            missed -= used
            s = s.copy(inventory = s.inventory + (Items.SHIELD to s.count(Items.SHIELD) - used))
            s = log(s, today, "Streak Shield absorbed $used missed day${if (used > 1) "s" else ""}. Streak saved.", "item")
            events += GameEvent.ShieldUsed(used)
        }
        if (missed > 0) {
            val brand = Items.relicId(Species.WARDEN) in s.relics
            val loss = (xpToNext(s.level) * (if (brand) 0.05 else 0.10) * min(missed, 3)).toInt().coerceAtMost(s.xp)
            s = s.copy(xp = s.xp - loss, streak = 0)
            s = log(s, today, "Missed $missed training day${if (missed > 1) "s" else ""}. Streak reset, −$loss XP. Penalty quest issued.", "penalty")
            events += GameEvent.Penalty(missed, loss)
        }

        val key = today.toString()
        var rec = s.days[key] ?: generateDay(s, today)
        if (missed > 0 && !rec.completed && rec.items.none { it.penalty }) {
            rec = rec.copy(
                items = rec.items + penaltyItems(s),
                rest = false,
                focus = if (rec.rest) "Penalty" else rec.focus,
            )
        }
        s = s.copy(days = s.days + (key to rec), lastProcessed = key)
        return Outcome(s, events)
    }

    /** Adds reps/seconds to a quest item. Negative amounts undo, but never below zero. */
    fun addProgress(s0: GameState, date: LocalDate, index: Int, amount: Int): Outcome {
        val key = date.toString()
        val rec = s0.days[key] ?: return Outcome(s0)
        if (rec.completed) return Outcome(s0)
        val item = rec.items.getOrNull(index) ?: return Outcome(s0)
        if (item.done && amount > 0) return Outcome(s0)
        if (item.done && amount < 0) return Outcome(s0) // finished items are locked in

        val newProgress = (item.progress + amount).coerceIn(0, item.target)
        val delta = newProgress - item.progress
        if (delta == 0) return Outcome(s0)

        val ex = Exercises.get(item.exerciseId)
        var s = s0.copy(
            totals = s0.totals + (ex.id to ((s0.totals[ex.id] ?: 0) + delta)),
            bests = if (amount > (s0.bests[ex.id] ?: 0)) s0.bests + (ex.id to amount) else s0.bests,
        )
        val newItem = item.copy(progress = newProgress)
        var newRec = rec.copy(items = rec.items.toMutableList().also { it[index] = newItem })
        val events = mutableListOf<GameEvent>()

        val mult = relicMult(s, rec)
        if (newItem.done) {
            val xp = (itemXp(ex, item.penalty) * mult).roundToInt()
            val statGain = if (ex.tier >= 3) 2 else 1
            s = s.copy(stats = s.stats + (ex.stat.name to s.stat(ex.stat) + statGain))
            newRec = newRec.copy(xpEarned = newRec.xpEarned + xp)
            s = gainXp(s, xp, date, events)
        }

        if (newRec.items.all { it.done }) {
            val streak = s.streak + 1
            val bonus = completionBonus(s, newRec)
            newRec = newRec.copy(completed = true, xpEarned = newRec.xpEarned + bonus)
            val sp = species(newRec)
            val name = sp?.let { monsterName(it, dayLevel(newRec, s)) } ?: "Quest"
            s = s.copy(
                streak = streak,
                bestStreak = max(s.bestStreak, streak),
                bestiary = if (sp == null) s.bestiary else s.bestiary + (sp.name to (s.bestiary[sp.name] ?: 0) + 1),
                boosts = (s.boosts - 1).coerceAtLeast(0),
            )
            val loot = Items.roll(s, sp, date, streak)
            s = log(s, date, "$name slain. Daily quest complete. +$bonus XP bonus. Streak: $streak.", "quest")
            events += GameEvent.QuestComplete(bonus, streak, name, sp)
            s = grant(s, loot)
            s = log(s, date, "Loot: ${loot.joinToString { Items.get(it).name }}.", "item")
            events += GameEvent.Loot(loot)
            s = gainXp(s, bonus, date, events)
        }

        s = s.copy(days = s.days + (key to newRec))
        return Outcome(s, events)
    }

    /** Extra training outside the quest. Rewards a little XP, capped per day. */
    fun freeTraining(s0: GameState, date: LocalDate, exId: String, amount: Int): Outcome {
        if (amount <= 0) return Outcome(s0)
        val ex = Exercises.get(exId)
        val key = date.toString()
        var s = s0.copy(
            totals = s0.totals + (ex.id to ((s0.totals[ex.id] ?: 0) + amount)),
            bests = if (amount > (s0.bests[ex.id] ?: 0)) s0.bests + (ex.id to amount) else s0.bests,
        )
        val rec = s.days[key] ?: generateDay(s, date)
        val per = if (ex.measure == Measure.SECONDS) 10 else 4
        val raw = max(1, amount * ex.tier / per)
        val xp = min(raw, FREE_XP_DAILY_CAP - rec.freeXp).coerceAtLeast(0)
        val events = mutableListOf<GameEvent>()
        s = s.copy(days = s.days + (key to rec.copy(freeXp = rec.freeXp + xp)))
        if (xp > 0) s = gainXp(s, xp, date, events)
        return Outcome(s, events)
    }

    // ---------------------------------------------------------------- Loot

    /** XP multiplier from owning the relic of the day's monster. */
    fun relicMult(s: GameState, rec: DayRecord): Double {
        val sp = species(rec) ?: return 1.0
        if (sp == Species.WARDEN) return 1.0
        return if (Items.relicId(sp) in s.relics) Items.RELIC_XP_MULT else 1.0
    }

    /** XP bonus for clearing [rec] with the current streak, relic and elixir. */
    fun completionBonus(s: GameState, rec: DayRecord): Int {
        val base = 30 + 5 * s.level + 5 * min(s.streak + 1, 10)
        val boost = if (s.boosts > 0) 2.0 else 1.0
        return (base * relicMult(s, rec) * boost).roundToInt()
    }

    fun grant(s: GameState, items: List<String>): GameState {
        var inv = s.inventory
        var relics = s.relics
        items.forEach { id ->
            if (Items.get(id).kind == ItemKind.RELIC) relics = relics + id
            else inv = inv + (id to (inv[id] ?: 0) + 1)
        }
        return s.copy(inventory = inv, relics = relics)
    }

    /** Uses a consumable from the inventory. */
    fun useItem(s0: GameState, id: String, date: LocalDate): Outcome {
        if (s0.count(id) <= 0) return Outcome(s0)
        val item = Items.get(id)
        if (item.kind != ItemKind.CONSUMABLE) return Outcome(s0)
        var s = s0.copy(inventory = s0.inventory + (id to s0.count(id) - 1))
        s = when {
            id == Items.ELIXIR -> s.copy(boosts = s.boosts + 1)
            id.startsWith("crystal_") -> {
                val stat = Stat.valueOf(id.removePrefix("crystal_"))
                s.copy(stats = s.stats + (stat.name to s.stat(stat) + 3))
            }
            else -> s
        }
        s = log(s, date, "Used ${item.name}.", "item")
        return Outcome(s)
    }

    // ---------------------------------------------------------------- Monsters

    fun species(rec: DayRecord): Species? = when {
        rec.items.isEmpty() -> null
        rec.items.any { it.penalty } -> Species.WARDEN
        rec.focus == "Push" -> Species.GOLEM
        rec.focus == "Legs" -> Species.SLIME
        rec.focus == "Core" -> Species.WRAITH
        else -> Species.DRAKE
    }

    fun dayLevel(rec: DayRecord, s: GameState): Int = if (rec.level > 0) rec.level else s.level

    fun monsterName(sp: Species, level: Int): String {
        val prefix = when (rank(level).letter) {
            "E" -> "Lesser "
            "D" -> ""
            "C" -> "Elder "
            "B" -> "Ancient "
            "A" -> "Abyssal "
            else -> "Mythic "
        }
        return prefix + sp.title
    }

    fun maxHp(rec: DayRecord, level: Int): Int = rec.items.size * (50 + 10 * level)

    fun hp(rec: DayRecord, level: Int): Int {
        if (rec.items.isEmpty()) return 0
        val dealt = rec.items.map { it.progress.coerceAtMost(it.target) / it.target.toDouble() }.average()
        return ((1 - dealt) * maxHp(rec, level)).roundToInt()
    }

    private fun gainXp(s0: GameState, amount: Int, date: LocalDate, events: MutableList<GameEvent>): GameState {
        var s = s0.copy(xp = s0.xp + amount, totalXp = s0.totalXp + amount)
        while (s.xp >= xpToNext(s.level)) {
            val oldRank = rank(s.level)
            s = s.copy(xp = s.xp - xpToNext(s.level), level = s.level + 1)
            s = log(s, date, "Level up! You reached level ${s.level}.", "level")
            events += GameEvent.LevelUp(s.level)
            val newRank = rank(s.level)
            if (newRank != oldRank) {
                s = log(s, date, "Rank up: ${newRank.letter}-Rank — ${newRank.title}.", "rank")
                events += GameEvent.RankUp(newRank)
            }
            val unlocked = Exercises.unlockedAt(s.level).map { it.name }
            if (unlocked.isNotEmpty()) {
                s = log(s, date, "New skill unlocked: ${unlocked.joinToString()}.", "unlock")
                events += GameEvent.Unlocked(unlocked)
            }
        }
        return s
    }

    private fun log(s: GameState, date: LocalDate, text: String, kind: String): GameState =
        s.copy(log = (listOf(LogEntry(date.toString(), text, kind)) + s.log).take(LOG_LIMIT))
}

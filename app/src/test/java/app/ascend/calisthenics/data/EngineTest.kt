package app.ascend.calisthenics.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class EngineTest {
    private val wed = LocalDate.of(2026, 12, 2) // a Wednesday
    private fun fresh() = Engine.catchUp(GameState(onboarded = true, name = "T", restDays = setOf(7)), wed).state

    private fun clearDay(s0: GameState, d: LocalDate): Outcome {
        var s = s0
        val events = mutableListOf<GameEvent>()
        s.days[d.toString()]!!.items.forEachIndexed { i, it ->
            val o = Engine.addProgress(s, d, i, it.target); s = o.state; events += o.events
        }
        return Outcome(s, events)
    }

    @Test fun firstDayHasBodyweightQuest() {
        val rec = fresh().days[wed.toString()]!!
        assertFalse(rec.rest)
        assertTrue(rec.items.size in 3..4)
        assertTrue(rec.items.all { Exercises.get(it.exerciseId).unlockLevel <= 1 })
        assertTrue(rec.items.last().let { Exercises.get(it.exerciseId).category == Category.CARDIO })
    }

    @Test fun clearingQuestGivesStreakAndXp() {
        val o = clearDay(fresh(), wed)
        assertTrue(o.state.days[wed.toString()]!!.completed)
        assertEquals(1, o.state.streak)
        assertTrue(o.events.any { it is GameEvent.QuestComplete })
        assertTrue(o.state.totalXp > 0)
    }

    @Test fun missedDayGivesPenaltyAndResetsStreak() {
        val s = clearDay(fresh(), wed).state
        val fri = wed.plusDays(2) // Thursday skipped
        val o = Engine.catchUp(s, fri)
        assertEquals(0, o.state.streak)
        assertTrue(o.events.any { it is GameEvent.Penalty && it.missedDays == 1 })
        assertTrue(o.state.days[fri.toString()]!!.items.any { it.penalty })
    }

    @Test fun restDayIsNotPenalised() {
        val sat = LocalDate.of(2026, 12, 5)
        var s = Engine.catchUp(GameState(onboarded = true, name = "T", restDays = setOf(7)), sat).state
        s = clearDay(s, sat).state
        val mon = sat.plusDays(2) // Sunday is a rest day
        val o = Engine.catchUp(s, mon)
        assertEquals(1, o.state.streak)
        assertTrue(o.events.none { it is GameEvent.Penalty })
    }

    @Test fun catchUpSameDayIsIdempotent() {
        val s = fresh()
        assertEquals(s, Engine.catchUp(s, wed).state)
    }

    @Test fun levelsUpAndUnlocks() {
        var s = fresh()
        var d = wed
        val events = mutableListOf<GameEvent>()
        repeat(40) {
            val o = clearDay(s, d); s = o.state; events += o.events
            d = d.plusDays(1); s = Engine.catchUp(s, d).state
        }
        assertTrue(s.level > 3)
        assertTrue(events.any { it is GameEvent.Unlocked })
        assertEquals(s.streak, s.bestStreak)
    }

    @Test fun stateSurvivesJsonRoundTrip() {
        val s = clearDay(fresh(), wed).state
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
        val back = json.decodeFromString(GameState.serializer(), json.encodeToString(GameState.serializer(), s))
        assertEquals(s, back)
    }

    @Test fun freeTrainingXpIsCapped() {
        var s = fresh()
        repeat(20) { s = Engine.freeTraining(s, wed, "burpee", 100).state }
        assertEquals(Engine.FREE_XP_DAILY_CAP, s.days[wed.toString()]!!.freeXp)
    }
}

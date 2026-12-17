package app.ascend.calisthenics.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LootTest {
    private val wed = LocalDate.of(2026, 12, 2)
    private fun fresh() = Engine.catchUp(GameState(onboarded = true, name = "T", restDays = setOf(7)), wed).state

    private fun clearDay(s0: GameState, d: LocalDate): Outcome {
        var s = s0
        val events = mutableListOf<GameEvent>()
        s.days[d.toString()]!!.items.forEachIndexed { i, it ->
            val o = Engine.addProgress(s, d, i, it.target); s = o.state; events += o.events
        }
        return Outcome(s, events)
    }

    @Test fun killDropsLootIntoInventory() {
        val o = clearDay(fresh(), wed)
        val loot = o.events.filterIsInstance<GameEvent.Loot>().single().items
        assertTrue(loot.isNotEmpty())
        val owned = o.state.inventory.values.sum() + o.state.relics.size
        assertEquals(loot.size, owned)
    }

    @Test fun elixirDoublesBonusAndIsConsumed() {
        val base = fresh()
        val rec = base.days[wed.toString()]!!
        val normal = Engine.completionBonus(base, rec)
        var s = Engine.useItem(base.copy(inventory = mapOf(Items.ELIXIR to 1)), Items.ELIXIR, wed).state
        assertEquals(1, s.boosts)
        assertEquals(normal * 2, Engine.completionBonus(s, rec))
        s = clearDay(s, wed).state
        assertEquals(0, s.boosts)
    }

    @Test fun crystalRaisesStat() {
        val s = Engine.useItem(fresh().copy(inventory = mapOf("crystal_STR" to 2)), "crystal_STR", wed).state
        assertEquals(3, s.stat(Stat.STR))
        assertEquals(1, s.count("crystal_STR"))
    }

    @Test fun shieldSavesStreakAndPreventsPenalty() {
        var s = clearDay(fresh(), wed).state
        s = s.copy(inventory = s.inventory + (Items.SHIELD to 1))
        val fri = wed.plusDays(2)
        val o = Engine.catchUp(s, fri)
        assertEquals(1, o.state.streak)
        assertEquals(0, o.state.count(Items.SHIELD))
        assertTrue(o.events.any { it is GameEvent.ShieldUsed })
        assertTrue(o.events.none { it is GameEvent.Penalty })
        assertTrue(o.state.days[fri.toString()]!!.items.none { it.penalty })
    }

    @Test fun relicsNeverDuplicate() {
        var s = fresh()
        var d = wed
        repeat(200) {
            s = clearDay(s, d).state
            d = d.plusDays(1); s = Engine.catchUp(s, d).state
        }
        assertTrue(s.inventory.keys.none { it.startsWith("relic_") })
        assertTrue(s.relics.isNotEmpty())
    }

    @Test fun oldSaveWithoutLootFieldsLoads() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val old = """{"onboarded":true,"name":"Old","level":3,"days":{}}"""
        val s = json.decodeFromString(GameState.serializer(), old)
        assertEquals(3, s.level)
        assertTrue(s.inventory.isEmpty() && s.soundOn)
    }
}

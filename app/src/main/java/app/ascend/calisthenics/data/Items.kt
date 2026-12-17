package app.ascend.calisthenics.data

import java.time.LocalDate
import kotlin.random.Random

enum class Rarity(val label: String) { COMMON("Common"), RARE("Rare"), EPIC("Epic"), LEGENDARY("Legendary") }

enum class ItemKind { CONSUMABLE, PASSIVE, RELIC }

data class Item(val id: String, val name: String, val desc: String, val rarity: Rarity, val kind: ItemKind)

object Items {
    const val ELIXIR = "elixir"
    const val SHIELD = "shield"
    const val RELIC_XP_MULT = 1.15

    fun crystalId(stat: Stat) = "crystal_${stat.name}"
    fun relicId(sp: Species) = "relic_${sp.name}"

    val all: List<Item> = buildList {
        Stat.entries.forEach {
            add(Item(crystalId(it), "${it.label} Crystal", "Use to gain +3 ${it.short}.", Rarity.COMMON, ItemKind.CONSUMABLE))
        }
        add(Item(ELIXIR, "Elixir of Vigor", "Use to double the XP bonus of your next cleared quest.", Rarity.RARE, ItemKind.CONSUMABLE))
        add(Item(SHIELD, "Streak Shield", "Used automatically when you miss a training day: no streak reset, no XP loss, no penalty boss.", Rarity.EPIC, ItemKind.PASSIVE))
        add(Item(relicId(Species.GOLEM), "Golem Heartstone", "Trophy. +15% XP on Push days.", Rarity.LEGENDARY, ItemKind.RELIC))
        add(Item(relicId(Species.SLIME), "Living Slime Core", "Trophy. +15% XP on Legs days.", Rarity.LEGENDARY, ItemKind.RELIC))
        add(Item(relicId(Species.WRAITH), "Wraith Lantern", "Trophy. +15% XP on Core days.", Rarity.LEGENDARY, ItemKind.RELIC))
        add(Item(relicId(Species.DRAKE), "Drake Scale", "Trophy. +15% XP on Full Body days.", Rarity.LEGENDARY, ItemKind.RELIC))
        add(Item(relicId(Species.WARDEN), "Warden's Brand", "Trophy. XP lost to penalties is halved.", Rarity.LEGENDARY, ItemKind.RELIC))
    }

    private val byId = all.associateBy { it.id }
    fun get(id: String): Item = byId[id] ?: all.first()

    private fun speciesStat(sp: Species?, rnd: Random): Stat = when (sp) {
        Species.GOLEM -> Stat.STR
        Species.SLIME -> Stat.END
        Species.WRAITH -> Stat.CORE
        Species.DRAKE -> Stat.AGI
        else -> Stat.entries.random(rnd)
    }

    /**
     * Rolls the chest for a slain monster. Seeded by the date so the result is fixed for the day.
     * 1 roll, +1 with a 7+ day streak, +1 for beating the penalty boss.
     */
    fun roll(s: GameState, sp: Species?, date: LocalDate, streak: Int): List<String> {
        val rnd = Random(date.toEpochDay() * 7919 + s.level * 31L + streak)
        val rolls = 1 + (if (streak >= 7) 1 else 0) + (if (sp == Species.WARDEN) 1 else 0)
        val out = mutableListOf<String>()
        repeat(rolls) {
            val r = rnd.nextInt(100)
            val relic = sp?.let { relicId(it) }
            out += when {
                relic != null && relic !in s.relics && relic !in out && r < 8 -> relic
                r < 20 -> SHIELD
                r < 50 -> ELIXIR
                else -> crystalId(if (rnd.nextInt(100) < 60) speciesStat(sp, rnd) else Stat.entries.random(rnd))
            }
        }
        return out
    }
}

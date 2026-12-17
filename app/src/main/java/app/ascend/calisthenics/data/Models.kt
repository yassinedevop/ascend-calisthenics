package app.ascend.calisthenics.data

import kotlinx.serialization.Serializable

enum class Stat(val short: String, val label: String) {
    STR("STR", "Strength"),
    AGI("AGI", "Agility"),
    END("END", "Endurance"),
    CORE("CORE", "Core"),
}

enum class Category(val label: String) {
    PUSH("Push"),
    LEGS("Legs"),
    CORE("Core"),
    CARDIO("Cardio"),
}

enum class Measure { REPS, SECONDS }

/** A bodyweight exercise. No equipment needed: floor + wall at most. */
data class Exercise(
    val id: String,
    val name: String,
    val category: Category,
    val stat: Stat,
    val measure: Measure,
    /** 1 (beginner) .. 5 (advanced). */
    val tier: Int,
    /** Daily-quest amount at the level it unlocks, on Normal difficulty. */
    val base: Int,
    val unlockLevel: Int,
    val cue: String,
)

@Serializable
enum class Difficulty(val label: String, val mult: Double) {
    EASY("Easy", 0.7),
    NORMAL("Normal", 1.0),
    HARD("Hard", 1.4),
}

@Serializable
data class QuestItem(
    val exerciseId: String,
    val target: Int,
    val progress: Int = 0,
    val penalty: Boolean = false,
) {
    val done: Boolean get() = progress >= target
}

@Serializable
data class DayRecord(
    val date: String,
    val focus: String,
    val items: List<QuestItem>,
    val rest: Boolean = false,
    val completed: Boolean = false,
    val xpEarned: Int = 0,
    val freeXp: Int = 0,
    /** Player level when the quest was issued; fixes the monster's HP for the day. 0 = unknown (old data). */
    val level: Int = 0,
)

@Serializable
data class LogEntry(val date: String, val text: String, val kind: String = "info")

@Serializable
data class GameState(
    val onboarded: Boolean = false,
    val name: String = "",
    val difficulty: Difficulty = Difficulty.NORMAL,
    val level: Int = 1,
    val xp: Int = 0,
    val totalXp: Long = 0,
    /** Stat.name -> value */
    val stats: Map<String, Int> = emptyMap(),
    val streak: Int = 0,
    val bestStreak: Int = 0,
    /** java.time.DayOfWeek values (1 = Monday .. 7 = Sunday). */
    val restDays: Set<Int> = setOf(7),
    val remindersOn: Boolean = true,
    val reminderHour: Int = 18,
    val reminderMinute: Int = 0,
    /** ISO date -> record */
    val days: Map<String, DayRecord> = emptyMap(),
    /** exerciseId -> lifetime reps or seconds */
    val totals: Map<String, Int> = emptyMap(),
    /** exerciseId -> best single set */
    val bests: Map<String, Int> = emptyMap(),
    /** Last date "today" was evaluated; days before it are closed. */
    val lastProcessed: String? = null,
    val log: List<LogEntry> = emptyList(),
    /** Species.name -> monsters slain */
    val bestiary: Map<String, Int> = emptyMap(),
    /** itemId -> count, for consumables and shields */
    val inventory: Map<String, Int> = emptyMap(),
    /** Owned relic ids (permanent, one of each). */
    val relics: Set<String> = emptySet(),
    /** Number of upcoming quest clears whose XP bonus is doubled (Elixirs). */
    val boosts: Int = 0,
    val soundOn: Boolean = true,
    /** Constant background motion (monsters idling, hero aura, petals). */
    val idleFx: Boolean = true,
) {
    fun count(itemId: String): Int = inventory[itemId] ?: 0
    fun stat(s: Stat): Int = stats[s.name] ?: 0
}

enum class Species(val title: String, val lore: String) {
    GOLEM("Stoneback Golem", "Wakes on push day. Only raw pressing strength cracks its shell."),
    SLIME("Bog Slime", "Lurks on leg day. It keeps bouncing back unless your legs outlast it."),
    WRAITH("Hollow Wraith", "Haunts core day and feeds on a weak midsection."),
    DRAKE("Ember Drake", "The full-body beast. It takes everything you've got."),
    WARDEN("Crimson Warden", "Comes for those who skip training. Pay the penalty."),
}

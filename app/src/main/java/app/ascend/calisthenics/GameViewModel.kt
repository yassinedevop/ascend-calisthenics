package app.ascend.calisthenics

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.ascend.calisthenics.data.Difficulty
import app.ascend.calisthenics.data.Engine
import app.ascend.calisthenics.data.GameEvent
import app.ascend.calisthenics.data.GameState
import app.ascend.calisthenics.data.Outcome
import app.ascend.calisthenics.data.Repository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

class GameViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repository(app)

    private val _state = MutableStateFlow<GameState?>(null)
    val state: StateFlow<GameState?> = _state

    private val _events = MutableStateFlow<List<GameEvent>>(emptyList())
    val events: StateFlow<List<GameEvent>> = _events

    init {
        viewModelScope.launch {
            _state.value = withContext(Dispatchers.IO) { repo.load() }
            Sfx.enabled = _state.value?.soundOn ?: true
            refresh()
        }
    }

    fun today(): LocalDate = LocalDate.now()

    /** Call on resume: closes past days and creates today's quest. */
    fun refresh() {
        val s = _state.value ?: return
        if (!s.onboarded) return
        update { Engine.catchUp(it, today()) }
    }

    fun dismissEvent() {
        _events.value = _events.value.drop(1)
    }

    fun onboard(name: String, difficulty: Difficulty, restDays: Set<Int>) {
        update {
            val s = it.copy(onboarded = true, name = name.trim().ifEmpty { "Player" },
                difficulty = difficulty, restDays = restDays, lastProcessed = null)
            Engine.catchUp(s, today())
        }
        Reminders.schedule(getApplication(), _state.value!!)
    }

    fun addProgress(index: Int, amount: Int) = update { Engine.addProgress(it, today(), index, amount) }

    fun freeTraining(exerciseId: String, amount: Int) =
        update { Engine.freeTraining(it, today(), exerciseId, amount) }

    fun useItem(id: String) = update { Engine.useItem(it, id, today()) }

    fun setIdleFx(on: Boolean) = update { Outcome(it.copy(idleFx = on)) }

    fun setSound(on: Boolean) {
        Sfx.enabled = on
        update { Outcome(it.copy(soundOn = on)) }
    }

    fun setName(name: String) = update { Outcome(it.copy(name = name)) }

    fun setDifficulty(d: Difficulty) = update { Outcome(it.copy(difficulty = d)) }

    fun toggleRestDay(day: Int) = update {
        val days = if (day in it.restDays) it.restDays - day else it.restDays + day
        // Keep at least one training day in the week.
        Outcome(if (days.size >= 7) it else it.copy(restDays = days))
    }

    fun setReminder(on: Boolean, hour: Int, minute: Int) {
        update { Outcome(it.copy(remindersOn = on, reminderHour = hour, reminderMinute = minute)) }
        Reminders.schedule(getApplication(), _state.value!!)
    }

    /** The whole save as JSON, for the Export button. */
    fun exportJson(): String? = _state.value?.let(repo::toJson)

    /** Replaces the current save with a backup. Returns false if the file isn't a valid backup. */
    fun importJson(text: String): Boolean {
        val restored = repo.fromJson(text) ?: return false
        _events.value = emptyList()
        update { Outcome(restored) }
        refresh()
        Sfx.enabled = restored.soundOn
        Reminders.schedule(getApplication(), _state.value!!)
        return true
    }

    fun resetAll() {
        update { Outcome(GameState()) }
        _events.value = emptyList()
        Reminders.schedule(getApplication(), _state.value!!)
    }

    private fun update(fn: (GameState) -> Outcome) {
        val cur = _state.value ?: return
        val out = fn(cur)
        if (out.state == cur && out.events.isEmpty()) return
        _state.value = out.state
        if (out.events.isNotEmpty()) _events.value = _events.value + out.events
        viewModelScope.launch(Dispatchers.IO) {
            // Always write the latest state, so out-of-order saves can't lose data.
            _state.value?.let(repo::save)
        }
    }
}

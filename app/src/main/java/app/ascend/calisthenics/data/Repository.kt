package app.ascend.calisthenics.data

import android.content.Context
import kotlinx.serialization.json.Json
import java.io.File

/** Stores the whole game state as one JSON file in app-private storage. */
class Repository(context: Context) {
    private val file = File(context.filesDir, "state.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Synchronized
    fun load(): GameState = try {
        if (file.exists()) json.decodeFromString(GameState.serializer(), file.readText()) else GameState()
    } catch (e: Exception) {
        // Keep the unreadable file for inspection instead of silently overwriting it.
        runCatching { file.copyTo(File(file.parentFile, "state.corrupt.json"), overwrite = true) }
        GameState()
    }

    @Synchronized
    fun save(state: GameState) {
        val tmp = File(file.parentFile, "state.json.tmp")
        tmp.writeText(json.encodeToString(GameState.serializer(), state))
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }
}

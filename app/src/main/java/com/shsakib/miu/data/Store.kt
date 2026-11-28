package com.shsakib.miu.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.atomic.AtomicLong

@Serializable
data class Profile(
    val name: String = "",
    val callMe: String = "",
    val about: String = "",
    val rules: String = "",
)

@Serializable data class Fact(val id: Long, val text: String)
@Serializable data class Note(val id: Long, val text: String, val at: Long)
@Serializable data class TaskItem(val id: Long, val text: String, val done: Boolean = false, val at: Long = 0)
@Serializable data class Reminder(val id: Long, val title: String, val at: Long, val alarm: Boolean = false, val done: Boolean = false)
@Serializable data class ChatMsg(val id: Long, val role: String, val text: String, val at: Long)

@Serializable
data class Settings(
    val modelId: String = "gemma4-e2b",
    val useGpu: Boolean = true,
    val pitch: Float = 1.15f,
    val rate: Float = 1.0f,
    val hfToken: String = "",
    val autoListen: Boolean = false,
    val allowMobileData: Boolean = false,
)

@Serializable
data class Db(
    val profile: Profile = Profile(),
    val facts: List<Fact> = emptyList(),
    val notes: List<Note> = emptyList(),
    val tasks: List<TaskItem> = emptyList(),
    val reminders: List<Reminder> = emptyList(),
    val chats: List<ChatMsg> = emptyList(),
    val settings: Settings = Settings(),
)

/** Tiny JSON database kept in the app's private storage. */
class Store(ctx: Context) {
    private val file = File(ctx.filesDir, "miu.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val ids = AtomicLong(System.currentTimeMillis())
    private val _db = MutableStateFlow(load())
    val db: StateFlow<Db> = _db
    val value: Db get() = _db.value

    fun newId(): Long = ids.incrementAndGet()

    private fun load(): Db = try {
        if (file.exists()) json.decodeFromString(Db.serializer(), file.readText()) else Db()
    } catch (e: Exception) {
        Db()
    }

    @Synchronized
    fun update(f: (Db) -> Db) {
        val n = f(_db.value)
        _db.value = n
        try {
            val tmp = File(file.path + ".tmp")
            tmp.writeText(json.encodeToString(Db.serializer(), n))
            tmp.renameTo(file)
        } catch (_: Exception) {
        }
    }

    private fun now() = System.currentTimeMillis()

    fun addChat(role: String, text: String) =
        update { it.copy(chats = (it.chats + ChatMsg(newId(), role, text, now())).takeLast(300)) }

    fun clearChats() = update { it.copy(chats = emptyList()) }

    fun addReminder(title: String, at: Long, alarm: Boolean): Reminder {
        val r = Reminder(newId(), title, at, alarm)
        update { d -> d.copy(reminders = (d.reminders.filter { !it.done || it.at > now() - 3 * 86_400_000L } + r)) }
        return r
    }

    fun removeReminder(id: Long) = update { d -> d.copy(reminders = d.reminders.filter { it.id != id }) }
    fun markFired(id: Long) = update { d -> d.copy(reminders = d.reminders.map { if (it.id == id) it.copy(done = true) else it }) }

    fun addNote(text: String) = update { it.copy(notes = it.notes + Note(newId(), text, now())) }
    fun removeNote(id: Long) = update { d -> d.copy(notes = d.notes.filter { it.id != id }) }

    fun addTask(text: String) = update { it.copy(tasks = it.tasks + TaskItem(newId(), text, false, now())) }
    fun toggleTask(id: Long) = update { d -> d.copy(tasks = d.tasks.map { if (it.id == id) it.copy(done = !it.done) else it }) }
    fun removeTask(id: Long) = update { d -> d.copy(tasks = d.tasks.filter { it.id != id }) }

    fun addFact(text: String) = update { d ->
        if (d.facts.any { it.text == text }) d else d.copy(facts = (d.facts + Fact(newId(), text)).takeLast(80))
    }
    fun removeFact(id: Long) = update { d -> d.copy(facts = d.facts.filter { it.id != id }) }

    fun setProfile(p: Profile) = update { it.copy(profile = p) }
    fun setSettings(f: (Settings) -> Settings) = update { it.copy(settings = f(it.settings)) }
}

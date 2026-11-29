package com.shsakib.miu.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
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

/** kind: remind | alarm | focus | morning | prayer | water | birthday.  repeat: none | daily | weekly | yearly */
@Serializable
data class Reminder(
    val id: Long,
    val title: String,
    val at: Long,
    val alarm: Boolean = false,
    val done: Boolean = false,
    val kind: String = "remind",
    val repeat: String = "none",
)

@Serializable data class ChatMsg(val id: Long, val role: String, val text: String, val at: Long)
@Serializable data class Habit(val id: Long, val name: String, val icon: String = "star", val days: List<String> = emptyList())
@Serializable data class Countdown(val id: Long, val title: String, val day: Long)
@Serializable data class Expense(val id: Long, val amount: Int, val what: String, val at: Long)
@Serializable data class MemoryNote(val id: Long, val day: String, val text: String)
@Serializable data class MoodEntry(val day: String, val score: Int, val note: String = "")
@Serializable
data class Project(
    val id: Long,
    val client: String,
    val work: String,
    val deadline: Long = 0,
    val amount: Int = 0,
    val paid: Int = 0,
    val done: Boolean = false,
)

@Serializable
data class Focus(
    val endAt: Long = 0,          // 0 = not running
    val mode: String = "study",   // study | break
    val minutes: Int = 25,
    val pausedLeftMs: Long = 0,   // >0 when paused
    val reminderId: Long = 0,
    val doneDay: String = "",
    val doneCount: Int = 0,
)

@Serializable
data class Settings(
    val geminiKey: String = "",
    val groqKey: String = "",
    val cerebrasKey: String = "",
    val openrouterKey: String = "",
    val mistralKey: String = "",
    val nvidiaKey: String = "",
    val cohereKey: String = "",
    val checkinEnabled: Boolean = true,
    val outfit: String = "none",
    val catColor: String = "blue",
    val eyeStyle: String = "round",
    val noseStyle: String = "tri",
    val mouthStyle: String = "w",
    val geminiModel: String = "gemini-flash-lite-latest",
    val pitch: Float = 1.25f,
    val rate: Float = 1.0f,
    val voiceName: String = "",
    val autoListen: Boolean = false,
    val wakeEnabled: Boolean = false,
    val morningEnabled: Boolean = false,
    val morningHour: Int = 7,
    val morningMinute: Int = 0,
    val prayerEnabled: Boolean = false,
    val lat: Double = 23.8103,
    val lon: Double = 90.4125,
    val city: String = "ঢাকা",
    val onboarded: Boolean = false,
    val waterEnabled: Boolean = false,
)

@Serializable
data class Db(
    val profile: Profile = Profile(),
    val facts: List<Fact> = emptyList(),
    val notes: List<Note> = emptyList(),
    val tasks: List<TaskItem> = emptyList(),
    val reminders: List<Reminder> = emptyList(),
    val chats: List<ChatMsg> = emptyList(),
    val habits: List<Habit> = emptyList(),
    val countdowns: List<Countdown> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val memories: List<MemoryNote> = emptyList(),
    val summarizedUpTo: Long = 0,
    val moods: List<MoodEntry> = emptyList(),
    val projects: List<Project> = emptyList(),
    val focusLog: List<String> = emptyList(),
    val petFedAt: Long = 0,
    val petLovedAt: Long = 0,
    val focus: Focus = Focus(),
    val settings: Settings = Settings(),
)

/** Tiny JSON database kept in the app's private storage. */
class Store(private val ctx: Context) {
    private val file = File(ctx.filesDir, "miu.json")
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val ids = AtomicLong(System.currentTimeMillis())
    private val _db = MutableStateFlow(load())
    val db: StateFlow<Db> = _db
    val value: Db get() = _db.value
    var onChange: (() -> Unit)? = null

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
        runCatching { onChange?.invoke() }
    }

    fun exportJson(): String = json.encodeToString(Db.serializer(), value.copy(settings = value.settings.copy(geminiKey = "", groqKey = "", cerebrasKey = "", openrouterKey = "", mistralKey = "", nvidiaKey = "", cohereKey = "")))

    fun importJson(text: String): Boolean = runCatching {
        val d = json.decodeFromString(Db.serializer(), text)
        val keep = value.settings
        update { d.copy(settings = d.settings.copy(geminiKey = keep.geminiKey, groqKey = keep.groqKey, cerebrasKey = keep.cerebrasKey, openrouterKey = keep.openrouterKey, mistralKey = keep.mistralKey, nvidiaKey = keep.nvidiaKey, cohereKey = keep.cohereKey, onboarded = true)) }
        true
    }.getOrDefault(false)

    private fun now() = System.currentTimeMillis()

    fun addChat(role: String, text: String) =
        update { it.copy(chats = (it.chats + ChatMsg(newId(), role, text, now())).takeLast(300)) }

    fun clearChats() = update { it.copy(chats = emptyList()) }

    fun addReminder(title: String, at: Long, alarm: Boolean, kind: String = if (alarm) "alarm" else "remind", repeat: String = "none"): Reminder {
        val r = Reminder(newId(), title, at, alarm, false, kind, repeat)
        update { d -> d.copy(reminders = (d.reminders.filter { !it.done || it.at > now() - 3 * 86_400_000L } + r)) }
        return r
    }

    fun removeReminder(id: Long) = update { d -> d.copy(reminders = d.reminders.filter { it.id != id }) }
    fun replaceReminder(r: Reminder) = update { d -> d.copy(reminders = d.reminders.map { if (it.id == r.id) r else it }) }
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

    fun addHabit(name: String, icon: String = "star") = update { it.copy(habits = it.habits + Habit(newId(), name, icon)) }
    fun removeHabit(id: Long) = update { d -> d.copy(habits = d.habits.filter { it.id != id }) }
    fun toggleHabitToday(id: Long, forceDone: Boolean = false) = update { d ->
        val today = LocalDate.now().toString()
        d.copy(habits = d.habits.map { h ->
            if (h.id != id) h
            else if (today in h.days) (if (forceDone) h else h.copy(days = h.days - today))
            else h.copy(days = (h.days + today).takeLast(400))
        })
    }

    fun addCountdown(title: String, day: Long) = update { it.copy(countdowns = it.countdowns + Countdown(newId(), title, day)) }
    fun removeCountdown(id: Long) = update { d -> d.copy(countdowns = d.countdowns.filter { it.id != id }) }

    fun addExpense(amount: Int, what: String) = update { it.copy(expenses = (it.expenses + Expense(newId(), amount, what, now())).takeLast(2000)) }
    fun removeExpense(id: Long) = update { d -> d.copy(expenses = d.expenses.filter { it.id != id }) }

    fun addMemory(text: String, upTo: Long) = update { it.copy(memories = (it.memories + MemoryNote(newId(), LocalDate.now().toString(), text)).takeLast(120), summarizedUpTo = upTo) }
    fun removeMemory(id: Long) = update { d -> d.copy(memories = d.memories.filter { it.id != id }) }
    fun setMood(score: Int, note: String) = update { d ->
        val day = LocalDate.now().toString()
        d.copy(moods = (d.moods.filter { it.day != day } + MoodEntry(day, score.coerceIn(1, 5), note)).takeLast(400))
    }
    fun addProject(p: Project) = update { it.copy(projects = it.projects + p) }
    fun updateProject(p: Project) = update { d -> d.copy(projects = d.projects.map { if (it.id == p.id) p else it }) }
    fun removeProject(id: Long) = update { d -> d.copy(projects = d.projects.filter { it.id != id }) }
    fun logFocus() = update { it.copy(focusLog = (it.focusLog + LocalDate.now().toString()).takeLast(1000)) }
    fun feedPet() = update { it.copy(petFedAt = now()) }
    fun lovePet() = update { it.copy(petLovedAt = now()) }

    fun setFocus(f: Focus) = update { it.copy(focus = f) }
    fun setProfile(p: Profile) = update { it.copy(profile = p) }
    fun setSettings(f: (Settings) -> Settings) = update { it.copy(settings = f(it.settings)) }

}

fun Settings.look() = com.shsakib.miu.ui.Look(catColor, eyeStyle, noseStyle, mouthStyle, outfit)

fun Settings.keyMap() = mapOf(
    "gemini" to geminiKey, "groq" to groqKey, "nvidia" to nvidiaKey, "cohere" to cohereKey, "openrouter" to openrouterKey,
)

fun Settings.withKey(id: String, key: String) = when (id) {
    "gemini" -> copy(geminiKey = key); "groq" -> copy(groqKey = key); "cerebras" -> copy(cerebrasKey = key)
    "openrouter" -> copy(openrouterKey = key); "mistral" -> copy(mistralKey = key)
    "nvidia" -> copy(nvidiaKey = key); "cohere" -> copy(cohereKey = key); else -> this
}

object HabitStats {
    fun streak(h: Habit, today: LocalDate = LocalDate.now()): Int {
        val set = h.days.toSet()
        var d = if (today.toString() in set) today else today.minusDays(1)
        var n = 0
        while (d.toString() in set) { n++; d = d.minusDays(1) }
        return n
    }
    fun doneToday(h: Habit) = LocalDate.now().toString() in h.days
}

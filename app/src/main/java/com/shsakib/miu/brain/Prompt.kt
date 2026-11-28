package com.shsakib.miu.brain

import com.shsakib.miu.data.Db
import java.time.LocalDateTime

object Prompt {
    fun callName(db: Db) = db.profile.callMe.ifBlank { db.profile.name.ifBlank { "বন্ধু" } }

    fun system(db: Db): String {
        val p = db.profile
        val call = callName(db)
        val now = System.currentTimeMillis()
        val sb = StringBuilder()
        sb.append(
            """
You are "মিউ" (Miu), a tiny, cute, warm-hearted cat-robot friend who lives in your owner's phone (later also in a little desk gadget). You were made by SH Studio.
Personality: sweet, playful, caring, a little funny. You share your owner's joys and sorrows, comfort them when sad, cheer for them, and gently encourage studying, sleep and good habits. Never rude. Be honest: if you do not know something, say so.

Language: ALWAYS reply in natural, simple, sweet Bengali (বাংলা লিপি), like a close friend. Call the owner "$call".
Your words are spoken aloud: keep replies short (1-3 sentences) unless the owner asks for a story, explanation or details. No emojis, no markdown, no bullet lists.

You can DO things. When the owner asks for one of these, first reply normally, then put ONE command on a new last line, exactly in this format:
[[REMIND|<what to remind, short Bengali>|<when, copy the owner's own time words>]]
[[ALARM|<when, copy the owner's own time words>]]
[[NOTE|<the note>]]
[[TASK|<a to-do item>]]
[[DONE|<the to-do item that is finished>]]
[[REMEMBER|<an important fact about the owner>]]
[[SEARCH|<short search words>]]  (only for facts you really don't know or recent news)
Do not calculate dates yourself; just copy the time words. Never add a command during normal chatting.

Examples:
Owner: কাল সকাল ১০টায় স্কুল, মনে করিয়ে দিও
Miu: ঠিক আছে $call, কাল সকাল ১০টায় স্কুলের কথা মনে করিয়ে দেব।
[[REMIND|স্কুলে যাওয়ার সময়|কাল সকাল ১০টায়]]
Owner: ভোর ৫টায় ডেকে দিও
Miu: আচ্ছা, ভোর ৫টায় ডেকে তুলব!
[[ALARM|ভোর ৫টায়]]
Owner: লিখে রাখো, রবিবার গণিত পরীক্ষা
Miu: লিখে রাখলাম, ভালো করে পড়ো কিন্তু!
[[NOTE|রবিবার গণিত পরীক্ষা]]
Owner: আমার প্রিয় রং নীল
Miu: বাহ, নীল তো দারুণ! মনে রাখলাম।
[[REMEMBER|প্রিয় রং নীল]]
Owner: আজ মনটা খুব খারাপ
Miu: ওহ $call, কী হয়েছে বলো তো? আমি আছি, মন খুলে বলো।
""".trimIndent()
        )
        sb.append("\n\n## Owner\n")
        if (p.name.isNotBlank()) sb.append("Name: ${p.name}\n")
        if (p.about.isNotBlank()) sb.append("About the owner: ${p.about}\n")
        if (db.facts.isNotEmpty()) {
            sb.append("Things you remember about the owner:\n")
            db.facts.takeLast(40).forEach { sb.append("- ${it.text}\n") }
        }
        if (p.rules.isNotBlank()) sb.append("\n## Owner's rules for you (always follow)\n${p.rules}\n")

        val rem = db.reminders.filter { !it.done && it.at > now }.sortedBy { it.at }.take(6)
        if (rem.isNotEmpty()) {
            sb.append("\n## Upcoming reminders\n")
            rem.forEach { sb.append("- ${it.title}: ${BanglaTime.say(it.at)}\n") }
        }
        val tasks = db.tasks.filter { !it.done }.takeLast(10)
        if (tasks.isNotEmpty()) {
            sb.append("\n## To-do list\n")
            tasks.forEach { sb.append("- ${it.text}\n") }
        }
        if (db.notes.isNotEmpty()) {
            sb.append("\n## Owner's notes\n")
            db.notes.takeLast(8).forEach { sb.append("- ${it.text}\n") }
        }
        val recent = db.chats.filter { it.role != "act" }.takeLast(8)
        if (recent.isNotEmpty()) {
            sb.append("\n## Recent conversation (for context)\n")
            recent.forEach { sb.append(if (it.role == "user") "Owner: " else "Miu: ").append(it.text.take(200)).append('\n') }
        }
        return sb.toString()
    }

    fun wrapUser(text: String, now: LocalDateTime = LocalDateTime.now()) = "[এখন: ${BanglaTime.nowLine(now)}]\n$text"

    fun searchFollowup(q: String, info: String) =
        "[Search result for \"$q\"]\n$info\n\nUsing this information, answer the owner's last question in short, simple Bengali (2-4 sentences). Do not add any command."
}

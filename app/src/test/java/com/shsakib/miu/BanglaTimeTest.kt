package com.shsakib.miu

import com.shsakib.miu.brain.Action
import com.shsakib.miu.brain.Actions
import com.shsakib.miu.brain.BanglaTime
import com.shsakib.miu.brain.Rules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class BanglaTimeTest {
    // Saturday 28 Nov 2026, 20:15
    private val now = LocalDateTime.of(2026, 11, 28, 20, 15)
    private fun p(s: String) = BanglaTime.parse(s, now)
    private fun at(d: Int, h: Int, m: Int = 0) = LocalDateTime.of(2026, 11, d, h, m)

    @Test fun tomorrowMorning() = assertEquals(at(29, 10), p("কাল সকাল ১০টায় স্কুল, মনে করিয়ে দিও"))
    @Test fun agamikal() = assertEquals(at(29, 7, 30), p("আগামীকাল সাড়ে সাতটায় উঠবো"))
    @Test fun relativeMinutes() = assertEquals(now.plusMinutes(30), p("৩০ মিনিট পর মনে করিয়ে দিও"))
    @Test fun relativeHours() = assertEquals(now.plusMinutes(120), p("২ ঘণ্টা পরে"))
    @Test fun halfHour() = assertEquals(now.plusMinutes(30), p("আধা ঘণ্টা পর ডাকবে"))
    @Test fun tonight() = assertEquals(at(28, 22), p("রাত ১০টায় পড়তে বসবো"))
    @Test fun ambiguousEvening() = assertEquals(at(28, 21), p("৯টায় মনে করিয়ে দিও"))
    @Test fun ambiguousNextMorning() = assertEquals(at(29, 8), p("৮টায় অ্যালার্ম"))
    @Test fun dawn() = assertEquals(at(29, 5), p("ভোর ৫টায় ডেকে দিও"))
    @Test fun afternoon() = assertEquals(at(30, 16), p("পরশু বিকেল ৪টায় খেলা"))
    @Test fun poune() = assertEquals(at(29, 8, 45), p("কাল সকাল পৌনে ৯টায়"))
    @Test fun colon() = assertEquals(at(29, 10, 30), p("কাল ১০:৩০"))
    @Test fun sundayMorning() = assertEquals(LocalDateTime.of(2026, 11, 29, 9, 0), p("রবিবার সকাল ৯টায়"))
    @Test fun monthDate() = assertEquals(LocalDateTime.of(2026, 12, 25, 8, 0), p("২৫ ডিসেম্বর সকাল ৮টা"))
    @Test fun wordNumber() = assertEquals(at(29, 10), p("কাল সকাল দশটায়"))
    @Test fun ampm() = assertEquals(at(28, 21), p("9 pm"))
    @Test fun nothing() = assertNull(p("তুমি কেমন আছো"))
    @Test fun sokalNotKal() = assertEquals(at(29, 6), p("সকাল ৬টায়"))

    @Test fun title() = assertEquals("স্কুল", Rules.title("কাল সকাল ১০টায় স্কুল, মনে করিয়ে দিও"))

    @Test fun feelTag() {
        val full = "[happy] ঠিক আছে সাকিব!"
        assertEquals(com.shsakib.miu.brain.Feel.HAPPY, Actions.feel(full))
        assertEquals("ঠিক আছে সাকিব!", Actions.visible(full).trim())
        assertEquals("", Actions.visible("[hap"))
    }

    @Test fun repeat() {
        assertEquals("daily", Rules.repeatOf("প্রতিদিন রাত ১০টায় পড়তে বসা"))
        assertEquals("weekly", Rules.repeatOf("প্রতি শুক্রবার সকালে"))
        assertEquals("none", Rules.repeatOf("কাল সকাল ১০টায় স্কুল"))
    }

    @Test fun focusTag() = assertEquals(listOf(Action.Focus(25)), Actions.parse("[happy] চালু করলাম!\n[[FOCUS|২৫]]"))

    @Test fun prayerDhaka() {
        val t = com.shsakib.miu.brain.Prayer.times(java.time.LocalDate.of(2026, 11, 29), 23.8103, 90.4125, java.time.ZoneId.of("Asia/Dhaka"))
        fun inRange(x: java.time.LocalTime, a: String, b: String) = !x.isBefore(java.time.LocalTime.parse(a)) && !x.isAfter(java.time.LocalTime.parse(b))
        org.junit.Assert.assertTrue("fajr ${t[0]}", inRange(t[0], "04:50", "05:20"))
        org.junit.Assert.assertTrue("dhuhr ${t[2]}", inRange(t[2], "11:40", "12:00"))
        org.junit.Assert.assertTrue("asr ${t[3]}", inRange(t[3], "15:15", "15:50"))
        org.junit.Assert.assertTrue("maghrib ${t[4]}", inRange(t[4], "17:05", "17:25"))
        org.junit.Assert.assertTrue("isha ${t[5]}", inRange(t[5], "18:20", "18:45"))
    }

    @Test fun wake() {
        org.junit.Assert.assertTrue(com.shsakib.miu.wake.WakeService.isWake("শোনো মিউ"))
        assertEquals(com.shsakib.miu.brain.Bn.nukta("কাল সকাল ১০টায় স্কুল"), com.shsakib.miu.wake.WakeService.stripWake("শোনো মিউ, কাল সকাল ১০টায় স্কুল"))
        org.junit.Assert.assertFalse(com.shsakib.miu.wake.WakeService.isWake("আমি স্কুলে যাব"))
    }

    @Test fun phoneTags() {
        assertEquals(listOf(Action.Expense(50, "রিকশা ভাড়া")), Actions.parse("[happy] লিখে রাখলাম।\n[[EXPENSE|৫০|রিকশা ভাড়া]]"))
        assertEquals(listOf(Action.Torch(false)), Actions.parse("[normal] বন্ধ করলাম\n[[TORCH|off]]"))
        assertEquals(listOf(Action.WhatsApp("আম্মু / Ammu", "আসছি")), Actions.parse("[happy] পাঠাচ্ছি\n[[WHATSAPP|আম্মু / Ammu|আসছি]]"))
    }

    @Test fun creator() {
        val r = Rules.instant("তোমাকে কে বানিয়েছে?", com.shsakib.miu.data.Db(), now)
        org.junit.Assert.assertTrue(r!!.contains("সাকিব"))
    }

    @Test fun keyDetect() {
        assertEquals("groq", com.shsakib.miu.brain.Providers.detect("gsk_abcdefghijklmnopqrstuvwxyz123456")?.id)
        assertEquals("gemini", com.shsakib.miu.brain.Providers.detect("AQ.Ab8RN6Jabcdefghijklmnopqrstuvwxyz")?.id)
        assertEquals("openrouter", com.shsakib.miu.brain.Providers.detect("sk-or-v1-abcdefghijklmnopqrstuvwxyz0123")?.id)
        assertEquals("nvidia", com.shsakib.miu.brain.Providers.detect("nvapi-abcdefghijklmnopqrstuvwxyz012345")?.id)
        assertNull(com.shsakib.miu.brain.Providers.detect("হ্যালো কেমন আছো"))
    }

    @Test fun searchHeuristic() {
        org.junit.Assert.assertTrue(Rules.needsSearch("আজকের খবর কী?"))
        org.junit.Assert.assertFalse(Rules.needsSearch("তুমি কেমন আছো?"))
    }

    @Test fun projectTag() = assertEquals(listOf(Action.Project("রহিম", "প্রোমো ভিডিও", "৫ ডিসেম্বর", 3000)),
        Actions.parse("[happy] রাখলাম\n[[PROJECT|রহিম|প্রোমো ভিডিও|৫ ডিসেম্বর|৩০০০]]"))

    @Test fun goAway() {
        org.junit.Assert.assertTrue(Rules.wantsGoAway("চলে যাও"))
        org.junit.Assert.assertFalse(Rules.wantsGoAway("কাল স্কুলে চলে যাবো, মনে করিয়ে দিও তো সকাল ৭টায়"))
    }

    @Test fun tags() {
        val full = "ঠিক আছে, মনে করিয়ে দেব।\n[[REMIND|স্কুল|কাল সকাল ১০টায়]]"
        assertEquals("ঠিক আছে, মনে করিয়ে দেব।", Actions.visible(full).trim())
        assertEquals(listOf(Action.Remind("স্কুল", "কাল সকাল ১০টায়")), Actions.parse(full))
    }
}

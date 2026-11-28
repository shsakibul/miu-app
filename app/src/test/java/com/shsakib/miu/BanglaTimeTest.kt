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

    @Test fun tags() {
        val full = "ঠিক আছে, মনে করিয়ে দেব।\n[[REMIND|স্কুল|কাল সকাল ১০টায়]]"
        assertEquals("ঠিক আছে, মনে করিয়ে দেব।", Actions.visible(full).trim())
        assertEquals(listOf(Action.Remind("স্কুল", "কাল সকাল ১০টায়")), Actions.parse(full))
    }
}

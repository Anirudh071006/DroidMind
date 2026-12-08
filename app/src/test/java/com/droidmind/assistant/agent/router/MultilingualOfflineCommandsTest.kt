package com.droidmind.assistant.agent.router

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MultilingualOfflineCommandsTest {
    private fun check(input: String, expected: String) = assertEquals(expected, MultilingualOfflineCommands.canonical(input))
    @Test fun batteryRoman() = check("Battery kitni hai?", "Check my battery")
    @Test fun batteryHindi() = check("बैटरी कितनी है?", "Check my battery")
    @Test fun timeRoman() = check("Abhi kitne baje hain?", "What time is it?")
    @Test fun timeHindi() = check("अभी कितने बजे हैं।", "What time is it?")
    @Test fun date() = check("aaj ki date batao", "What is the current date?")
    @Test fun app() = check("YouTube kholo", "Open YouTube")
    @Test fun appHindi() = check("यूट्यूब खोलो", "Open YouTube")
    @Test fun settings() = check("Bluetooth settings kholo", "Open Bluetooth settings")
    @Test fun timer() = check("10 minute ka timer lagao", "Set a timer for 10 minutes")
    @Test fun timerHindiDigits() = check("१० मिनट का टाइमर लगाओ", "Set a timer for 10 minutes")
    @Test fun timerHours() = check("2 ghante ka timer lagao", "Set a timer for 2 hours")
    @Test fun morningAlarm() = check("Subah 7 baje ka alarm lagao", "Set an alarm for 7:00 AM")
    @Test fun eveningAlarm() = check("शाम ७:३० बजे का अलार्म लगाओ", "Set an alarm for 7:30 PM")
    @Test fun percentage() = check("500 ka 18 percent batao", "Calculate 18% of 500")
    @Test fun multiplication() = check("125 guna 8", "Calculate 125 multiplied by 8")
    @Test fun division() = check("12 divide by 3", "Calculate 12 / 3")
    @Test fun search() = check("Google par Kotlin Flow search karo", "Search Google for kotlin flow")
    @Test fun normalization() = check("  YOUTUBE   KHOLO!!  ", "Open YouTube")
    @Test fun negation() { listOf("YouTube mat kholo", "YouTube nahi kholo", "यूट्यूब मत खोलो", "Don't open YouTube").forEach { assertNull(MultilingualOfflineCommands.canonical(it)) } }
    @Test fun compound() { listOf("YouTube kholo aur timer lagao", "battery kitni hai and open YouTube", "Google par Kotlin and open YouTube search karo").forEach { assertNull(MultilingualOfflineCommands.canonical(it)) } }
    @Test fun educational() { listOf("YouTube kaise kholo", "Explain YouTube kholo", "London mein abhi kitne baje hain", "\"YouTube kholo\"").forEach { assertNull(MultilingualOfflineCommands.canonical(it)) } }
    @Test fun mixedLanguageNegation() {
        listOf("Open YouTube mat", "YouTube nahi kholo", "यूट्यूब मत खोलो", "Set alarm नहीं").forEach {
            assertEquals(true, MultilingualOfflineCommands.isNegatedAction(it))
        }
        assertEquals(false, MultilingualOfflineCommands.isNegatedAction("YouTube kholo"))
    }
    @Test fun unsupported() { listOf("", "Hello", "Open YouTube", "Unknown app kholo", "alarm lagao", "battery kitni hai\nYouTube kholo").forEach { assertNull(MultilingualOfflineCommands.canonical(it)) } }
    @Test fun screenshotTimeAlias() = check("abhi kitne bje hai?", "What time is it?")
    @Test fun screenshotTimerAlias() = check("10 mins ka timer lgao", "Set a timer for 10 minutes")
    @Test fun shortTimeVariants() {
        listOf("kitne bje h", "abhi kitne baje h", "time btao").forEach { check(it, "What time is it?") }
    }
    @Test fun shortTimerUnits() {
        check("30 secs ka timer lga do", "Set a timer for 30 seconds")
        check("2 hrs ka timer lgado", "Set a timer for 2 hours")
    }
    @Test fun shortAlarmAndApp() {
        check("subah 7 bje ka alarm lgao", "Set an alarm for 7:00 AM")
        check("YouTube khlo", "Open YouTube")
    }
    @Test fun shortBatteryAndCalculator() {
        check("battery percent btao", "Check my battery")
        check("500 ka 18 percent btao", "Calculate 18% of 500")
    }
    @Test fun shortNegationAndCompoundRemainNonLocal() {
        listOf("YouTube mt khlo", "10 mins ka timer nhi lgao", "YouTube khlo aur timer lgao", "London mein abhi kitne bje hai?", "\"10 mins ka timer lgao\"").forEach { assertNull(MultilingualOfflineCommands.canonical(it)) }
        assertEquals(true, MultilingualOfflineCommands.isNegatedAction("YouTube mt khlo"))
        assertEquals(true, MultilingualOfflineCommands.isNegatedAction("10 mins ka timer nhi lgao"))
    }
}

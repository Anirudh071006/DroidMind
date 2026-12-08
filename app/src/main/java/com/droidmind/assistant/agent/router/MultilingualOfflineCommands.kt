package com.droidmind.assistant.agent.router

import java.text.Normalizer
import java.util.Locale

/** Whole-command aliases only. Never executes actions or calls a model. */
internal object MultilingualOfflineCommands {
    private val battery = setOf(
        "battery kitni hai", "battery kitni h", "battery percentage batao",
        "battery percent batao", "meri battery kitni hai", "phone ki battery kitni hai",
        "battery check karo", "battery kitni he", "battery percent btao",
        "battery percentage btao", "बैटरी कितनी है", "बैटरी प्रतिशत बताओ", "बैटरी चेक करो"
    )
    private val time = setOf(
        "abhi kitne baje hain",
        "abhi kitne baje hai",
        "kitne baje hain",
        "kitne baje hai",
        "kitne bje hain",
        "kitne bje hai",
        "time batao",
        "time btao",
        "abhi ka time batao",
        "abhi ka time btao",
        "abhi time kya hai",
        "abhi time kya h",
        "time kya hai",
        "time kya h",
        "अभी कितने बजे हैं",
        "अभी कितने बजे है",
        "समय बताओ",
        "अभी का समय बताओ"
    )
    private val romanTime = Regex("(?:abhi )?kitne (?:baje|bje) (?:hai|hain|h|he)")
    private val date = setOf(
        "aaj ki date batao",
        "aaj ki date btao",
        "aaj ki date kya hai",
        "aaj ki date kya h",
        "aaj ki tarikh batao",
        "aaj ki tarikh btao",
        "aaj ki tareekh batao",
        "aaj ki tareekh btao",
        "aaj ki tareekh kya hai",
        "date batao",
        "date btao",
        "आज की तारीख बताओ",
        "आज की डेट बताओ",
        "आज की तारीख क्या है",
        "आज की डेट क्या है"
    )
    private val apps = mapOf(
        "youtube" to "YouTube", "यूट्यूब" to "YouTube", "whatsapp" to "WhatsApp",
        "व्हाट्सऐप" to "WhatsApp", "instagram" to "Instagram", "इंस्टाग्राम" to "Instagram",
        "chrome" to "Chrome", "क्रोम" to "Chrome", "gmail" to "Gmail", "जीमेल" to "Gmail",
        "maps" to "Maps", "spotify" to "Spotify", "telegram" to "Telegram", "टेलीग्राम" to "Telegram",
        "camera" to "Camera",
        "कैमरा" to "Camera",
        "calculator" to "Calculator",
        "कैलकुलेटर" to "Calculator",
    )
    private val settings = mapOf(
        "wifi settings" to "Wi-Fi", "wi-fi settings" to "Wi-Fi", "वाईफाई सेटिंग्स" to "Wi-Fi",
        "bluetooth settings" to "Bluetooth", "ब्लूटूथ सेटिंग्स" to "Bluetooth",
        "battery settings" to "Battery", "display settings" to "Display",
        "sound settings" to "Sound", "location settings" to "Location",
        "storage settings" to "Storage"
    )
    private val launch = Regex(
        "(.+) (?:kholo|khlo|khol do|kholdo|" +
                "open karo|open kro|open kar do|" +
                "launch karo|launch kro|" +
                "खोलो|खोल दो)"
    )
    private val timer = Regex("([0-9]{1,6}) (second|seconds|sec|secs|minute|minutes|min|mins|hour|hours|hr|hrs|ghanta|ghante|सेकंड|मिनट|घंटा|घंटे) (?:ka timer (?:lagao|lgao|laga do|lga do|lagado|lgado)|का टाइमर लगाओ|का टाइमर लगा दो)")
    private val alarm = Regex("(subah|shaam|सुबह|शाम) ([0-9]{1,2})(?::([0-9]{2}))? (?:(?:baje|bje) ka alarm (?:lagao|lgao|laga do|lga do|lagado|lgado)|बजे का अलार्म लगाओ)")
    private const val NUM = "[0-9]{1,18}(?:\\.[0-9]{1,8})?"
    private val percent = Regex("($NUM) (?:ka|का) ($NUM) (?:percent|pratishat|प्रतिशत|%) (?:batao|btao|बताओ)")
    private val arithmetic = Regex("($NUM) (guna|गुणा|plus|जोड़|minus|घटा|divide by|भाग) ($NUM)(?: (?:batao|btao|बताओ))?")
    private val search = Regex("(?:google par|गूगल पर) ([a-z0-9][a-z0-9 ._-]{0,79}) (?:search karo|सर्च करो)")
    private val blockedSearch = Regex("\\b(?:and|then|also|open|launch|set|start|delete|not|mat|mt|nahi|nahin|nhi|aur|phir|kholo|khlo|kholdo|lagao|lgao|lagado|lgado)\\b")

    private val romanNegation = Regex("(?:^|[^a-z])(?:mat|mt|nahi|nahin|nhi)(?:$|[^a-z])")
    private val hindiNegation = Regex("(?:^|\\s)(?:मत|नहीं|नही)(?:$|\\s|[?!।])")
    private val actionWord = Regex("(?:\\b(?:open|launch|set|start|kholo|khlo|khol|kholdo|lagao|lgao|laga|lga|lagado|lgado|karo|search|battery|alarm|timer)\\b|खोलो|खोल|लगाओ|लगा|करो|अलार्म|टाइमर|बैटरी)")

    /** Conservative mixed-language negation guard; not a general semantic parser. */
    fun isNegatedAction(prompt: String): Boolean {
        val text = Normalizer.normalize(prompt, Normalizer.Form.NFC).lowercase(Locale.ROOT)
        return actionWord.containsMatchIn(text) &&
            (romanNegation.containsMatchIn(text) || hindiNegation.containsMatchIn(text))
    }

    fun canonical(prompt: String): String? {
        if (prompt.length > 512 || prompt.any { it.isISOControl() } || isNegatedAction(prompt)) return null
        val text = Normalizer.normalize(prompt, Normalizer.Form.NFC)
            .lowercase(Locale.ROOT).trim().trimEnd('?', '!', '।').trim()
            .replace(Regex("[ \\t]+"), " ")
            .map { if (it in '\u0966'..'\u096f') ('0'.code + (it - '\u0966')).toChar() else it }
            .joinToString("")
        if (text in battery) return "Check my battery"
        if (text in time || romanTime.matches(text)) return "What time is it?"
        if (text in date) return "What is the current date?"
        if (text in setOf("settings kholo", "सेटिंग्स खोलो")) return "Open settings"
        launch.matchEntire(text)?.let { m ->
            val target = m.groupValues[1]
            apps[target]?.let { return "Open $it" }
            settings[target]?.let { return "Open $it settings" }
        }
        timer.matchEntire(text)?.let { m ->
            val unit = when (m.groupValues[2]) {
                "second", "seconds", "sec", "secs", "सेकंड" -> "seconds"
                "minute", "minutes", "min", "mins", "मिनट" -> "minutes"
                else -> "hours"
            }
            return "Set a timer for ${m.groupValues[1]} $unit"
        }
        alarm.matchEntire(text)?.let { m ->
            val h = m.groupValues[2]
            val min = m.groupValues[3].ifEmpty { "00" }
            val period = if (m.groupValues[1] in setOf("subah", "सुबह")) "AM" else "PM"
            return "Set an alarm for $h:$min $period"
        }
        percent.matchEntire(text)?.let { m ->
            return "Calculate ${m.groupValues[2]}% of ${m.groupValues[1]}"
        }
        arithmetic.matchEntire(text)?.let { m ->
            val op = when (m.groupValues[2]) {
                "guna", "गुणा" -> "multiplied by"
                "plus", "जोड़" -> "+"
                "minus", "घटा" -> "-"
                else -> "/"
            }
            return "Calculate ${m.groupValues[1]} $op ${m.groupValues[3]}"
        }
        // Search terms are deliberately restricted; do not swallow compound instructions.
        search.matchEntire(text)?.let { m ->
            val term = m.groupValues[1].trim()
            if (term.isNotEmpty() && !blockedSearch.containsMatchIn(term)) {
                return "Search Google for $term"
            }
        }
        return null
    }
}

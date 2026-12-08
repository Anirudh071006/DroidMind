package com.droidmind.assistant.agent

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.droidmind.assistant.agent.router.IntentRoutingResult
import com.droidmind.assistant.di.IntentRouterEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MultilingualRouterIntegrationTest {
    private val entryPoint get() = EntryPointAccessors.fromApplication(
        InstrumentationRegistry.getInstrumentation().targetContext.applicationContext,
        IntentRouterEntryPoint::class.java
    )
    private fun offline(input: String, name: String): IntentRoutingResult.Offline {
        val ep = entryPoint
        val result = ep.intentRouter().route(input)
        assertTrue("Expected local $name, got $result", result is IntentRoutingResult.Offline)
        val local = result as IntentRoutingResult.Offline
        assertEquals(name, local.call.toolName)
        assertTrue(ep.agentToolRegistry().validateCall(local.call).isValid)
        return local
    }
    @Test fun readOnlyAliases() {
        offline("Battery kitni hai?", "get_battery_status")
        offline("बैटरी कितनी है?", "get_battery_status")
        offline("Abhi kitne baje hain?", "get_date_time")
        offline("125 guna 8", "calculate")
    }
    @Test fun timerAndAlarmArguments() {
        assertEquals(JsonPrimitive(600), offline("१० मिनट का टाइमर लगाओ", "set_timer").call.arguments["duration_seconds"])
        val alarm = offline("Subah 7 baje ka alarm lagao", "set_alarm").call
        assertEquals(JsonPrimitive(7), alarm.arguments["hour"])
        assertEquals(JsonPrimitive(0), alarm.arguments["minute"])
    }
    @Test fun userVisibleToolsStillRequireConfirmation() {
        listOf("YouTube kholo" to "open_app", "Bluetooth settings kholo" to "open_settings", "Google par Kotlin Flow search karo" to "search_web").forEach { (prompt, name) ->
            offline(prompt, name)
            assertTrue(requireNotNull(entryPoint.agentToolRegistry().getDefinition(name)).requiresConfirmation)
        }
    }
    @Test fun negativeAndCompoundAliasesAreNotLocalActions() {
        listOf("YouTube mat kholo", "यूट्यूब मत खोलो", "YouTube kholo aur timer lagao", "London mein abhi kitne baje hain").forEach {
            assertFalse(entryPoint.intentRouter().route(it) is IntentRoutingResult.Offline)
        }
    }
    @Test fun mixedNegationStaysInChat() {
        listOf("Open YouTube mat", "YouTube nahi kholo", "यूट्यूब मत खोलो").forEach {
            assertTrue(entryPoint.intentRouter().route(it) is IntentRoutingResult.Chat)
        }
    }
    @Test fun invalidTimerDoesNotFallBackToCloud() {
        val result = entryPoint.intentRouter().route("25 ghante ka timer lagao")
        assertTrue(result is IntentRoutingResult.Invalid || result is IntentRoutingResult.Clarification)
    }
    @Test fun percentageUsesCorrectOperandOrder() {
        val call = offline("500 ka 18 percent batao", "calculate").call
        assertEquals(JsonPrimitive("percent_of"), call.arguments["operation"])
        assertEquals(18.0, call.arguments["left"].toString().toDouble(), 0.0)
        assertEquals(500.0, call.arguments["right"].toString().toDouble(), 0.0)
    }
    @Test fun screenshotTimeAliasRoutesLocally() {
        offline("abhi kitne bje hai?", "get_date_time")
    }
    @Test fun screenshotTimerAliasRoutesLocallyAndRequiresApproval() {
        val result = offline("10 mins ka timer lgao", "set_timer")
        assertEquals(JsonPrimitive(600), result.call.arguments["duration_seconds"])
        assertTrue(requireNotNull(entryPoint.agentToolRegistry().getDefinition("set_timer")).requiresConfirmation)
    }
    @Test fun abbreviatedNegationStaysInChat() {
        listOf("YouTube mt khlo", "10 mins ka timer nhi lgao").forEach {
            assertTrue(entryPoint.intentRouter().route(it) is IntentRoutingResult.Chat)
        }
    }
}

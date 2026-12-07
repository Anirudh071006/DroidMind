
package com.droidmind.assistant.agent.router

import com.droidmind.assistant.agent.model.*
import com.droidmind.assistant.agent.tools.AgentTool
import com.droidmind.assistant.agent.tools.AgentToolRegistry

import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive

import org.junit.Assert.*
import org.junit.Test

class DeviceStateCommandMatcherTest {

    private val normalizer =
        IntentInputNormalizer()

    // ========================================
    // FAKE TOOL
    // ========================================

    private class FakeTool(

        override val definition: AgentToolDefinition

    ) : AgentTool {

        override suspend fun execute(
            call: AgentToolCall
        ): AgentToolResult {

            error(
                "Command matching must never execute tools."
            )
        }
    }

    // ========================================
    // TOOL DEFINITIONS
    // ========================================

    private val alarmDefinition =
        AgentToolDefinition(

            name = "set_alarm",

            description = "Requests an alarm.",

            parameters = listOf(

                AgentToolParameter(

                    name = "hour",

                    description = "Alarm hour",

                    type = AgentParameterType.INTEGER
                ),

                AgentToolParameter(

                    name = "minute",

                    description = "Alarm minute",

                    type = AgentParameterType.INTEGER
                ),

                AgentToolParameter(

                    name = "label",

                    description = "Optional alarm label",

                    type = AgentParameterType.STRING,

                    required = false
                ),

                AgentToolParameter(

                    name = "repeat_days",

                    description = "Optional repeating days",

                    type = AgentParameterType.STRING,

                    required = false
                )
            ),

            risk = AgentToolRisk.DEVICE_STATE_CHANGE,

            requiresConfirmation = true
        )

    private val timerDefinition =
        AgentToolDefinition(

            name = "set_timer",

            description = "Requests a countdown timer.",

            parameters = listOf(

                AgentToolParameter(

                    name = "duration_seconds",

                    description = "Timer duration",

                    type = AgentParameterType.INTEGER
                ),

                AgentToolParameter(

                    name = "label",

                    description = "Optional timer label",

                    type = AgentParameterType.STRING,

                    required = false
                )
            ),

            risk = AgentToolRisk.DEVICE_STATE_CHANGE,

            requiresConfirmation = true
        )

    private val registry = AgentToolRegistry(

        tools = listOf(

            FakeTool(alarmDefinition),

            FakeTool(timerDefinition)
        )
    )

    private val matcher =
        DeviceStateCommandMatcher(registry)

    // ========================================
    // TEST HELPERS
    // ========================================

    private fun match(

        prompt: String,

        commandMatcher: DeviceStateCommandMatcher =
            matcher

    ): IntentRoutingResult? {

        val input =
            normalizer.normalize(prompt)

                ?: throw AssertionError(
                    "Expected valid normalized input."
                )

        return commandMatcher.match(input)
    }

    private fun requireOffline(
        prompt: String
    ): AgentToolCall {

        val result = match(prompt)

        assertTrue(

            "Expected offline proposal for: $prompt",

            result is IntentRoutingResult.Offline
        )

        val call =
            (result as IntentRoutingResult.Offline).call

        assertTrue(
            registry.validateCall(call).isValid
        )

        val definition =
            registry.getDefinition(call.toolName)!!

        assertEquals(

            AgentToolRisk.DEVICE_STATE_CHANGE,

            definition.risk
        )

        assertTrue(
            definition.requiresConfirmation
        )

        return call
    }

    private fun verifyAlarm(

        prompt: String,

        hour: Int,

        minute: Int

    ) {

        val call = requireOffline(prompt)

        assertEquals(
            "set_alarm",
            call.toolName
        )

        assertEquals(
            2,
            call.arguments.size
        )

        assertEquals(

            hour,

            call.arguments
                .getValue("hour")
                .jsonPrimitive.int
        )

        assertEquals(

            minute,

            call.arguments
                .getValue("minute")
                .jsonPrimitive.int
        )

        assertFalse(

            call.arguments
                .getValue("hour")
                .jsonPrimitive.isString
        )
    }

    private fun verifyTimer(

        prompt: String,

        durationSeconds: Int

    ) {

        val call = requireOffline(prompt)

        assertEquals(

            "set_timer",

            call.toolName
        )

        assertEquals(

            1,

            call.arguments.size
        )

        val duration =
            call.arguments
                .getValue("duration_seconds")
                .jsonPrimitive

        assertFalse(duration.isString)

        assertEquals(

            durationSeconds,

            duration.int
        )
    }

    private fun verifyInvalid(
        prompt: String
    ) {

        assertTrue(

            "Expected invalid result for: $prompt",

            match(prompt) is IntentRoutingResult.Invalid
        )
    }

    private fun verifyClarification(
        prompt: String
    ) {

        assertTrue(

            "Expected clarification for: $prompt",

            match(prompt) is
                IntentRoutingResult.Clarification
        )
    }

    // ========================================
    // TC01: AM ALARM
    // ========================================

    @Test
    fun morningAlarms_areConvertedCorrectly() {

        verifyAlarm(
            "Set an alarm for 7 AM",
            7,
            0
        )

        verifyAlarm(
            "Set an alarm for 7:30 AM",
            7,
            30
        )
    }

    // ========================================
    // TC02: PM ALARM
    // ========================================

    @Test
    fun eveningAlarms_areConvertedCorrectly() {

        verifyAlarm(
            "Set an alarm for 7:30 PM",
            19,
            30
        )

        verifyAlarm(
            "Set an alarm for 11:45 PM",
            23,
            45
        )
    }

    // ========================================
    // TC03: MIDNIGHT AND NOON
    // ========================================

    @Test
    fun midnightAndNoon_areHandledCorrectly() {

        verifyAlarm(
            "Set an alarm for 12 AM",
            0,
            0
        )

        verifyAlarm(
            "Set an alarm for 12 PM",
            12,
            0
        )

        verifyAlarm(
            "Set an alarm for 12:30 AM",
            0,
            30
        )
    }

    // ========================================
    // TC04: 24-HOUR TIME
    // ========================================

    @Test
    fun explicit24HourTimes_areRecognized() {

        verifyAlarm(
            "Set an alarm for 06:45",
            6,
            45
        )

        verifyAlarm(
            "Set an alarm at 19:30",
            19,
            30
        )

        verifyAlarm(
            "Set an alarm for 00:00",
            0,
            0
        )

        verifyAlarm(
            "Set an alarm for 23:59",
            23,
            59
        )
    }

    // ========================================
    // TC05: POLITE AND ALTERNATIVE FORMATS
    // ========================================

    @Test
    fun politeAlarmCommands_areRecognized() {

        verifyAlarm(

            "Could you please set an alarm for 7 AM?",

            7,

            0
        )

        verifyAlarm(
            "CREATE AN ALARM AT 8:15 PM",
            20,
            15
        )

        verifyAlarm(
            "Set an alarm for 7 a.m.",
            7,
            0
        )
    }

    // ========================================
    // TC06: MISSING ALARM TIME
    // ========================================

    @Test
    fun missingAlarmTime_requiresClarification() {

        listOf(

            "Set an alarm",

            "Set an alarm for me",

            "Set an alarm for",

            "Create an alarm"

        ).forEach {

            verifyClarification(it)
        }
    }

    // ========================================
    // TC07: AMBIGUOUS ALARM TIME
    // ========================================

    @Test
    fun ambiguousAlarmTime_doesNotGuessAMorPM() {

        verifyClarification(
            "Set an alarm for 7"
        )

        verifyClarification(
            "Set an alarm for 7:30"
        )

        verifyClarification(
            "Set an alarm for 12"
        )
    }

    // ========================================
    // TC08: INVALID 12-HOUR TIMES
    // ========================================

    @Test
    fun invalid12HourTimes_areRejected() {

        listOf(

            "Set an alarm for 13 AM",

            "Set an alarm for 0 PM",

            "Set an alarm for 7:60 AM",

            "Set an alarm for 99 PM"

        ).forEach {

            verifyInvalid(it)
        }
    }

    // ========================================
    // TC09: INVALID 24-HOUR TIMES
    // ========================================

    @Test
    fun invalid24HourTimes_areRejected() {

        listOf(

            "Set an alarm for 24:00",

            "Set an alarm for 25:30",

            "Set an alarm for 06:75"

        ).forEach {

            verifyInvalid(it)
        }
    }

    // ========================================
    // TC10: SINGLE TIMER UNITS
    // ========================================

    @Test
    fun singleDurationUnits_areConvertedCorrectly() {

        verifyTimer(
            "Set a timer for 10 minutes",
            600
        )

        verifyTimer(
            "Set a timer for 45 seconds",
            45
        )

        verifyTimer(
            "Set a timer for 2 hours",
            7200
        )
    }

    // ========================================
    // TC11: COMPOUND DURATIONS
    // ========================================

    @Test
    fun compoundTimerDurations_areConvertedCorrectly() {

        verifyTimer(

            "Set a timer for 1 hour 30 minutes",

            5400
        )

        verifyTimer(

            "Set a timer for 1 hour and 30 minutes",

            5400
        )

        verifyTimer(

            "Set a timer for 1 hour 2 minutes 3 seconds",

            3723
        )

        verifyTimer(

            "Set a timer for 5 minutes and 30 seconds",

            330
        )
    }

    // ========================================
    // TC12: TIMER UNIT ALIASES
    // ========================================

    @Test
    fun timerAliases_areRecognized() {

        verifyTimer(
            "Start a timer for 10 min",
            600
        )

        verifyTimer(
            "Set a timer for 45 sec",
            45
        )

        verifyTimer(
            "Create a timer for 2 hrs",
            7200
        )

        verifyTimer(
            "Set a timer for 1h 2m 3s",
            3723
        )

        verifyTimer(
            "Please set a timer for 10mins",
            600
        )
    }

    // ========================================
    // TC13: DURATION BOUNDARIES
    // ========================================

    @Test
    fun timerDurationBoundaries_areAccepted() {

        verifyTimer(
            "Set a timer for 1 second",
            1
        )

        verifyTimer(
            "Set a timer for 24 hours",
            86400
        )

        verifyTimer(
            "Set a timer for 86400 seconds",
            86400
        )

        verifyTimer(

            "Set a timer for 23 hours 59 minutes 59 seconds",

            86399
        )
    }

    // ========================================
    // TC14: INVALID TIMER DURATIONS
    // ========================================

    @Test
    fun invalidTimerDurations_areRejected() {

        listOf(

            "Set a timer for 0 seconds",

            "Set a timer for -5 minutes",

            "Set a timer for 25 hours",

            "Set a timer for 86401 seconds",

            "Set a timer for 24 hours 1 second",

            "Set a timer for 999999999 hours"

        ).forEach {

            verifyInvalid(it)
        }
    }

    // ========================================
    // TC15: DUPLICATE OR DISORDERED UNITS
    // ========================================

    @Test
    fun incorrectDurationUnitSequences_areRejected() {

        listOf(

            "Set a timer for 5 minutes 3 minutes",

            "Set a timer for 30 seconds 2 minutes",

            "Set a timer for 1 minute 2 hours"

        ).forEach {

            verifyInvalid(it)
        }
    }

    // ========================================
    // TC16: MISSING TIMER INFORMATION
    // ========================================

    @Test
    fun missingTimerInformation_requiresClarification() {

        listOf(

            "Set a timer",

            "Set a timer for me",

            "Set a timer for",

            "Set a timer for 10"

        ).forEach {

            verifyClarification(it)
        }
    }

    // ========================================
    // TC17: COMMAND SAFETY SIGNALS
    // ========================================

    @Test
    fun unsafeOrAmbiguousContexts_areNotMatched() {

        val prompts = listOf(

            "Don't set an alarm for 7 AM",

            "Never set a timer for 10 minutes",

            "How do I set an alarm in Kotlin?",

            "Explain how to set a timer",

            "Suppose I set an alarm for 7 AM",

            "\"Set an alarm for 7 AM\"",

            "Set an alarm for 7 AM and open YouTube",

            "Set a timer for 10 minutes; open settings"
        )

        prompts.forEach { prompt ->

            assertNull(

                "Unexpected proposal for: $prompt",

                match(prompt)
            )
        }
    }

    // ========================================
    // TC18: UNSUPPORTED COMPLEX REQUESTS
    // ========================================

    @Test
    fun unsupportedFormats_areNotPartiallyMatched() {

        val prompts = listOf(

            "Hello",

            "Check my battery",

            "Set an alarm for tomorrow at 7 AM",

            "Set an alarm for 7 AM every Monday",

            "Set an alarm for 7 AM labelled Study",

            "Set a timer for 1.5 hours",

            "Set a timer for 10 minutes labelled Study",

            "Set a timer for ten minutes"
        )

        prompts.forEach { prompt ->

            assertNull(

                "Unexpected partial match for: $prompt",

                match(prompt)
            )
        }
    }

    // ========================================
    // TC19: REGISTRY AND SCHEMA PROTECTION
    // ========================================

    @Test
    fun missingToolsAndInvalidSchemas_areRejected() {

        val emptyMatcher =
            DeviceStateCommandMatcher(
                AgentToolRegistry()
            )

        assertTrue(

            match(
                "Set an alarm for 7 AM",
                emptyMatcher
            ) is IntentRoutingResult.Invalid
        )

        val incompatibleDefinition =
            timerDefinition.copy(
                parameters = emptyList()
            )

        val incompatibleRegistry =
            AgentToolRegistry(

                tools = listOf(
                    FakeTool(incompatibleDefinition)
                )
            )

        val incompatibleMatcher =
            DeviceStateCommandMatcher(
                incompatibleRegistry
            )

        assertTrue(

            match(

                "Set a timer for 10 minutes",

                incompatibleMatcher

            ) is IntentRoutingResult.Invalid
        )
    }

    // ========================================
    // TC20: SAFETY METADATA PROTECTION
    // ========================================

    @Test
    fun incompatibleSafetyMetadata_isRejected() {

        val incorrectDefinitions = listOf(

            alarmDefinition.copy(

                risk = AgentToolRisk.READ_ONLY
            ),

            alarmDefinition.copy(

                requiresConfirmation = false
            )
        )

        incorrectDefinitions.forEach { definition ->

            val customRegistry =
                AgentToolRegistry(

                    tools = listOf(
                        FakeTool(definition)
                    )
                )

            val customMatcher =
                DeviceStateCommandMatcher(
                    customRegistry
                )

            assertTrue(

                match(

                    "Set an alarm for 7 AM",

                    customMatcher

                ) is IntentRoutingResult.Invalid
            )
        }
    }
}

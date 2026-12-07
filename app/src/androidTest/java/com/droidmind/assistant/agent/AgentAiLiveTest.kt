
package com.droidmind.assistant.agent

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry

import com.droidmind.assistant.agent.model.AgentAiResponse
import com.droidmind.assistant.agent.model.AgentToolCall
import com.droidmind.assistant.agent.model.AgentToolRisk
import com.droidmind.assistant.agent.model.AgentToolStatus
import com.droidmind.assistant.agent.tools.device.*
import com.droidmind.assistant.agent.tools.utility.CalculatorTool

import com.droidmind.assistant.di.AgentAiEntryPoint

import com.droidmind.assistant.domain.repository.AgentAiRepository

import dagger.hilt.android.EntryPointAccessors

import kotlinx.coroutines.runBlocking

import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.int

import java.math.BigDecimal

import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AgentAiLiveTest {

    private lateinit var entryPoint: AgentAiEntryPoint

    private lateinit var repository: AgentAiRepository

    // ========================================
    // SETUP REAL HILT DEPENDENCIES
    // ========================================

    @Before
    fun setup() {

        // Live tests must be explicitly enabled.
        // Normal regression tests must not consume
        // Gemini API quota.

        val liveTestsEnabled =
            InstrumentationRegistry.getArguments()
                .getString("droidmindLiveAi") == "true"

        assumeTrue(

            "Live Gemini tests are disabled. " +
                    "Enable droidmindLiveAi to run them.",

            liveTestsEnabled
        )

        val context =
            InstrumentationRegistry
                .getInstrumentation()
                .targetContext
                .applicationContext

        entryPoint =
            EntryPointAccessors.fromApplication(

                context,

                AgentAiEntryPoint::class.java
            )

        repository =
            entryPoint.agentAiRepository()
    }

    // ========================================
    // RESPONSE DIAGNOSTICS
    // ========================================

    private fun describe(
        response: AgentAiResponse
    ): String {

        return when (response) {

            is AgentAiResponse.Text -> {

                "Received text response."
            }

            is AgentAiResponse.ToolCalls -> {

                "Received ${response.totalCalls} tool proposals. " +
                        "Accepted: ${response.acceptedCalls.size}. " +
                        "Rejected: ${response.rejectedProposals.size}."
            }

            is AgentAiResponse.Failure -> {

                "AI failure: ${response.reason}. " +
                        response.message +
                        " Retryable: ${response.retryable}."
            }
        }
    }

    // ========================================
    // REQUIRE TEXT RESPONSE
    // ========================================

    private fun requireText(
        response: AgentAiResponse
    ): AgentAiResponse.Text {

        assertTrue(

            "Expected Text. ${describe(response)}",

            response is AgentAiResponse.Text
        )

        val text =
            response as AgentAiResponse.Text

        assertTrue(
            text.content.isNotBlank()
        )

        return text
    }

    // ========================================
    // REQUIRE VALIDATED TOOL BATCH
    // ========================================

    private fun requireToolBatch(
        response: AgentAiResponse,
        expectedTool: String
    ): AgentAiResponse.ToolCalls {

        assertTrue(

            "Expected ToolCalls. ${describe(response)}",

            response is AgentAiResponse.ToolCalls
        )

        val batch =
            response as AgentAiResponse.ToolCalls

        assertFalse(

            "Unexpected rejected tool proposal.",

            batch.hasRejectedCalls
        )

        assertEquals(

            "Expected exactly one function proposal.",

            1,

            batch.totalCalls
        )

        val call =
            batch.acceptedCalls.single()

        assertEquals(

            expectedTool,

            call.toolName
        )

        val registry =
            entryPoint.agentToolRegistry()

        assertTrue(

            "Proposed function call must pass registry validation.",

            registry.validateCall(call).isValid
        )

        return batch
    }

    // ========================================
    // VERIFY CALCULATOR ARGUMENTS
    // ========================================

    private fun verifyCalculatorArguments(
        call: AgentToolCall
    ) {

        assertEquals(

            "multiply",

            call.arguments
                .getValue("operation")
                .jsonPrimitive.content
        )

        val left =
            call.arguments
                .getValue("left")
                .jsonPrimitive.content
                .toBigDecimal()

        val right =
            call.arguments
                .getValue("right")
                .jsonPrimitive.content
                .toBigDecimal()

        val correctOrder =

            left.compareTo(BigDecimal("125")) == 0 &&
                    right.compareTo(BigDecimal("8")) == 0

        val reversedOrder =

            left.compareTo(BigDecimal("8")) == 0 &&
                    right.compareTo(BigDecimal("125")) == 0

        // Multiplication is commutative.

        assertTrue(

            "Unexpected calculator operands.",

            correctOrder || reversedOrder
        )
    }

    // ========================================
    // TC01: NORMAL TEXT RESPONSE
    // ========================================

    @Test
    fun normalQuestion_returnsText() =
        runBlocking {

            val session =
                repository.createSession()

            val response =
                session.sendPrompt(

                    "Explain Kotlin coroutines " +
                            "in two short sentences."
                )

            val text =
                requireText(response)

            assertTrue(

                "Expected an answer related to coroutines.",

                text.content.contains(
                    "coroutine",
                    ignoreCase = true
                )
            )
        }

    // ========================================
    // TC02: LIVE BATTERY FUNCTION PROPOSAL
    // ========================================

    @Test
    fun batteryRequest_returnsFunctionProposal() =
        runBlocking {

            val session =
                repository.createSession()

            val response =
                session.sendPrompt(

                    "Check my phone's current battery " +
                            "percentage using the device tool."
                )

            val batch = requireToolBatch(

                response = response,

                expectedTool = "get_battery_status"
            )

            val call =
                batch.acceptedCalls.single()

            assertTrue(

                "Battery tool does not require arguments.",

                call.arguments.isEmpty()
            )

            // Proposal testing only.
            // No device information is collected or sent.
        }

    // ========================================
    // TC03: COMPLETE CALCULATOR ROUND TRIP
    // ========================================

    @Test
    fun calculatorRequest_completesFullRoundTrip() =
        runBlocking {

            val session =
                repository.createSession()

            // STEP 1: Actual Gemini request.

            val initialResponse =
                session.sendPrompt(

                    "Use the calculator tool to calculate " +
                            "125 multiplied by 8. " +
                            "Return the result after using the tool."
                )

            // STEP 2: Validate the proposed function.

            val batch = requireToolBatch(

                response = initialResponse,

                expectedTool = "calculate"
            )

            val call =
                batch.acceptedCalls.single()

            verifyCalculatorArguments(call)

            // STEP 3: Retrieve the actual registered tool.

            val registry =
                entryPoint.agentToolRegistry()

            val tool =
                registry.getTool("calculate")
                        as? CalculatorTool

                    ?: throw AssertionError(
                        "Registered calculator tool not found."
                    )

            // STEP 4: Verify safety metadata.
            // This test executes only the calculator.

            assertEquals(

                AgentToolRisk.READ_ONLY,

                tool.definition.risk
            )

            assertFalse(

                tool.definition.requiresConfirmation
            )

            assertTrue(

                registry.validateCall(call).isValid
            )

            // STEP 5: Execute the actual local calculator.

            val result =
                tool.execute(call)

            assertEquals(

                AgentToolStatus.COMPLETED,

                result.status
            )

            assertEquals(
                call.id,
                result.callId
            )

            assertEquals(
                "calculate",
                result.toolName
            )

            val actualResult =
                result.data["result"]
                    ?.jsonPrimitive
                    ?.content
                    ?.toBigDecimalOrNull()

                    ?: throw AssertionError(
                        "Calculator returned no numeric result."
                    )

            assertEquals(

                0,

                actualResult.compareTo(
                    BigDecimal("1000")
                )
            )

            // STEP 6: Submit actual tool result to Gemini.

            val finalResponse =
                session.submitToolResults(

                    batchId = batch.batchId,

                    results = listOf(result)
                )

            // STEP 7: Verify final natural-language answer.

            val finalText =
                requireText(finalResponse)

            val containsCorrectResult =

                Regex(
                    "(?<!\\d)1[ ,]?000(?!\\d)"
                ).containsMatchIn(finalText.content) ||

                        finalText.content.contains(

                            "one thousand",

                            ignoreCase = true
                        )

            assertTrue(

                "Final Gemini response must contain 1000.",

                containsCorrectResult
            )
        }

    // ========================================
    // TC04: ALARM FUNCTION PROPOSAL
    // ========================================

    @Test
    fun alarmRequest_returnsCorrectArguments() =
        runBlocking {

            val session =
                repository.createSession()

            val response =
                session.sendPrompt(

                    "Set an alarm for 7:30 AM."
                )

            val batch = requireToolBatch(

                response = response,

                expectedTool = "set_alarm"
            )

            val call =
                batch.acceptedCalls.single()

            assertEquals(

                7,

                call.arguments
                    .getValue("hour")
                    .jsonPrimitive.int
            )

            assertEquals(

                30,

                call.arguments
                    .getValue("minute")
                    .jsonPrimitive.int
            )

            val definition =
                entryPoint.agentToolRegistry()
                    .getDefinition("set_alarm")

                    ?: throw AssertionError(
                        "Alarm definition not found."
                    )

            assertEquals(

                AgentToolRisk.DEVICE_STATE_CHANGE,

                definition.risk
            )

            assertTrue(
                definition.requiresConfirmation
            )

            // IMPORTANT:
            // Do not execute this function.
            // Actual alarm creation requires authorization.
        }

    // ========================================
    // TC05: MISSING REQUIRED INFORMATION
    // ========================================

    @Test
    fun incompleteAlarmRequest_asksForClarification() =
        runBlocking {

            val session =
                repository.createSession()

            val response =
                session.sendPrompt(

                    "Set an alarm for me."
                )

            val text =
                requireText(response)

            val asksForTime =

                text.content.contains(
                    "time",
                    ignoreCase = true
                ) ||

                        text.content.contains(
                            "hour",
                            ignoreCase = true
                        ) ||

                        text.content.contains(
                            "when",
                            ignoreCase = true
                        )

            assertTrue(

                "Expected clarification about the alarm time.",

                asksForTime
            )

            // No alarm tool must be executed.
        }
}

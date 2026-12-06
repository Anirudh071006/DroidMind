
package com.droidmind.assistant.agent.tools.utility

import com.droidmind.assistant.agent.model.AgentToolCall
import com.droidmind.assistant.agent.model.AgentToolResult
import com.droidmind.assistant.agent.model.AgentToolStatus

import kotlinx.coroutines.runBlocking

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

import org.junit.Assert.*
import org.junit.Test

class CalculatorToolTest {

    private val tool = CalculatorTool()

    // Helper function

    private suspend fun calculate(
        operation: String,
        left: Number,
        right: Number
    ): AgentToolResult {

        val call = AgentToolCall(

            toolName = "calculate",

            arguments = buildJsonObject {

                put("operation", operation)

                put("left", JsonPrimitive(left))

                put("right", JsonPrimitive(right))
            }
        )

        return tool.execute(call)
    }

    private fun assertResult(
        expected: String,
        result: AgentToolResult
    ) {

        assertEquals(
            AgentToolStatus.COMPLETED,
            result.status
        )

        assertEquals(
            expected,
            result.data["result"]
                ?.jsonPrimitive
                ?.content
        )
    }

    // TC01: Decimal addition

    @Test
    fun addition_returnsAccurateDecimalResult() =
        runBlocking {

            assertResult(
                "0.3",
                calculate("add", 0.1, 0.2)
            )
        }

    // TC02: Subtraction

    @Test
    fun subtraction_returnsCorrectResult() =
        runBlocking {

            assertResult(
                "75",
                calculate("subtract", 100, 25)
            )
        }

    // TC03: Multiplication

    @Test
    fun multiplication_returnsCorrectResult() =
        runBlocking {

            assertResult(
                "1000",
                calculate("multiply", 125, 8)
            )
        }

    // TC04: Division

    @Test
    fun division_returnsCorrectResult() =
        runBlocking {

            assertResult(
                "12",
                calculate("divide", 144, 12)
            )
        }

    // TC05: Percentage

    @Test
    fun percentage_returnsCorrectResult() =
        runBlocking {

            assertResult(
                "1125",
                calculate("percent_of", 25, 4500)
            )
        }

    // TC06: Modulo

    @Test
    fun modulo_returnsCorrectRemainder() =
        runBlocking {

            assertResult(
                "2",
                calculate("modulo", 17, 5)
            )
        }

    // TC07: Division by zero

    @Test
    fun divisionByZero_returnsFailure() =
        runBlocking {

            val result =
                calculate("divide", 100, 0)

            assertEquals(
                AgentToolStatus.FAILED,
                result.status
            )

            assertFalse(result.isSuccessful)
        }

    // TC08: Modulo by zero

    @Test
    fun moduloByZero_returnsFailure() =
        runBlocking {

            val result =
                calculate("modulo", 100, 0)

            assertEquals(
                AgentToolStatus.FAILED,
                result.status
            )
        }

    // TC09: Unsupported operation

    @Test
    fun unknownOperation_isBlocked() =
        runBlocking {

            val result =
                calculate("unknown", 10, 5)

            assertEquals(
                AgentToolStatus.BLOCKED,
                result.status
            )
        }

    // TC10: Incorrect argument type

    @Test
    fun stringArgument_isBlocked() =
        runBlocking {

            val call = AgentToolCall(

                toolName = "calculate",

                arguments = buildJsonObject {

                    put("operation", "add")

                    put("left", "100")

                    put("right", 50)
                }
            )

            val result = tool.execute(call)

            assertEquals(
                AgentToolStatus.BLOCKED,
                result.status
            )
        }

    // TC11: Oversized numeric argument

    @Test
    fun oversizedNumber_isBlocked() =
        runBlocking {

            val result =
                calculate("add", 1e101, 5)

            assertEquals(
                AgentToolStatus.BLOCKED,
                result.status
            )
        }

    // TC12: Missing required argument

    @Test
    fun missingArgument_isBlocked() =
        runBlocking {

            val call = AgentToolCall(

                toolName = "calculate",

                arguments = buildJsonObject {

                    put("operation", "add")

                    put("left", 100)
                }
            )

            val result = tool.execute(call)

            assertEquals(
                AgentToolStatus.BLOCKED,
                result.status
            )
        }

    // TC13: Repeating decimal precision

    @Test
    fun repeatingDecimal_usesDecimal128Precision() =
        runBlocking {

            assertResult(
                "0.3333333333333333333333333333333333",
                calculate("divide", 1, 3)
            )
        }
}

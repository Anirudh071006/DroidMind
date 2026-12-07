
package com.droidmind.assistant.agent.tools.web

import com.droidmind.assistant.agent.model.AgentToolCall
import com.droidmind.assistant.agent.model.AgentToolRisk
import com.droidmind.assistant.agent.model.AgentToolStatus

import kotlinx.coroutines.runBlocking

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

import java.net.URI
import java.net.URLDecoder

import org.junit.Assert.*
import org.junit.Test

class WebSearchToolTest {

    // ========================================
    // FAKE BROWSER LAUNCHER
    // ========================================

    private val launchedUrls =
        mutableListOf<String>()

    private val tool = WebSearchTool(

        launchBrowser = { url ->

            launchedUrls.add(url)

            true
        }
    )

    // ========================================
    // HELPER FUNCTION
    // ========================================

    private fun createCall(
        query: String
    ): AgentToolCall {

        return AgentToolCall(

            toolName = "search_web",

            arguments = buildJsonObject {

                put("query", query)
            }
        )
    }

    // ========================================
    // TC01: TOOL DEFINITION
    // ========================================

    @Test
    fun toolDefinition_isCorrect() {

        assertEquals(
            "search_web",
            tool.definition.name
        )

        assertEquals(
            AgentToolRisk.USER_VISIBLE_ACTION,
            tool.definition.risk
        )

        assertTrue(
            tool.definition.requiresConfirmation
        )

        assertEquals(
            1,
            tool.definition.parameters.size
        )

        assertEquals(
            "query",
            tool.definition.parameters.first().name
        )
    }

    // ========================================
    // TC02: VALID SEARCH QUERY
    // ========================================

    @Test
    fun validQuery_returnsHandedOffResult() =
        runBlocking {

            val call =
                createCall("Kotlin tutorials")

            val result = tool.execute(call)

            assertEquals(
                AgentToolStatus.HANDED_OFF,
                result.status
            )

            assertEquals(
                call.id,
                result.callId
            )

            assertEquals(

                "https://www.google.com/search?q=Kotlin%20tutorials",

                launchedUrls.single()
            )

            assertEquals(
                "false",
                result.data["results_retrieved"]
                    ?.jsonPrimitive
                    ?.content
            )
        }

    // ========================================
    // TC03: QUERY NORMALIZATION
    // ========================================

    @Test
    fun queryWhitespace_isTrimmed() =
        runBlocking {

            val result = tool.execute(

                createCall("  Jetpack Compose  ")
            )

            assertEquals(
                AgentToolStatus.HANDED_OFF,
                result.status
            )

            assertEquals(
                "Jetpack Compose",
                result.data["query"]
                    ?.jsonPrimitive
                    ?.content
            )

            assertEquals(

                "https://www.google.com/search?q=Jetpack%20Compose",

                launchedUrls.single()
            )
        }

    // ========================================
    // TC04: SPECIAL CHARACTER ENCODING
    // ========================================

    @Test
    fun specialCharacters_areSafelyEncoded() =
        runBlocking {

            val result = tool.execute(

                createCall("C++ & Kotlin #1")
            )

            assertEquals(
                AgentToolStatus.HANDED_OFF,
                result.status
            )

            assertEquals(

                "https://www.google.com/search?q=C%2B%2B%20%26%20Kotlin%20%231",

                launchedUrls.single()
            )
        }

    // ========================================
    // TC05: UNICODE SEARCH QUERY
    // ========================================

    @Test
    fun unicodeQuery_isPreservedAfterDecoding() =
        runBlocking {

            val query =
                "कोटलिन ट्यूटोरियल"

            val result =
                tool.execute(createCall(query))

            assertEquals(
                AgentToolStatus.HANDED_OFF,
                result.status
            )

            val uri = URI(
                launchedUrls.single()
            )

            val decodedQuery =
                URLDecoder.decode(

                    uri.rawQuery.removePrefix("q="),

                    "UTF-8"
                )

            assertEquals(
                query,
                decodedQuery
            )
        }

    // ========================================
    // TC06: PREVENT URL OVERRIDE
    // ========================================

    @Test
    fun urlAsQuery_cannotOverrideSearchHost() =
        runBlocking {

            val query =
                "https://example.com/?x=1&y=2#test"

            val result =
                tool.execute(createCall(query))

            assertEquals(
                AgentToolStatus.HANDED_OFF,
                result.status
            )

            val uri = URI(
                launchedUrls.single()
            )

            assertEquals(
                "https",
                uri.scheme
            )

            assertEquals(
                "www.google.com",
                uri.host
            )

            assertEquals(
                "/search",
                uri.path
            )

            assertNull(
                uri.fragment
            )

            assertEquals(

                query,

                URLDecoder.decode(

                    uri.rawQuery.removePrefix("q="),

                    "UTF-8"
                )
            )
        }

    // ========================================
    // TC07: EMPTY SEARCH QUERY
    // ========================================

    @Test
    fun emptyOrBlankQuery_isBlocked() =
        runBlocking {

            listOf("", "   ").forEach { query ->

                val result =
                    tool.execute(createCall(query))

                assertEquals(
                    AgentToolStatus.BLOCKED,
                    result.status
                )
            }

            assertTrue(
                launchedUrls.isEmpty()
            )
        }

    // ========================================
    // TC08: QUERY LENGTH BOUNDARY
    // ========================================

    @Test
    fun queryLengthLimit_isEnforced() =
        runBlocking {

            val validResult = tool.execute(

                createCall("A".repeat(500))
            )

            assertEquals(
                AgentToolStatus.HANDED_OFF,
                validResult.status
            )

            launchedUrls.clear()

            val invalidResult = tool.execute(

                createCall("A".repeat(501))
            )

            assertEquals(
                AgentToolStatus.BLOCKED,
                invalidResult.status
            )

            assertTrue(
                launchedUrls.isEmpty()
            )
        }

    // ========================================
    // TC09: CONTROL CHARACTERS
    // ========================================

    @Test
    fun controlCharacters_areBlocked() =
        runBlocking {

            val queries = listOf(

                "Kotlin\u0000tutorials",

                "Kotlin\ntutorials",

                "Kotlin\ttutorials"
            )

            queries.forEach { query ->

                val result =
                    tool.execute(createCall(query))

                assertEquals(
                    AgentToolStatus.BLOCKED,
                    result.status
                )
            }

            assertTrue(
                launchedUrls.isEmpty()
            )
        }

    // ========================================
    // TC10: INVALID ARGUMENT SCHEMA
    // ========================================

    @Test
    fun invalidArgumentSchema_isBlocked() =
        runBlocking {

            val calls = listOf(

                // Missing required query

                AgentToolCall(
                    toolName = "search_web"
                ),

                // Incorrect query type

                AgentToolCall(

                    toolName = "search_web",

                    arguments = buildJsonObject {

                        put("query", 123)
                    }
                ),

                // Unauthorized URL override

                AgentToolCall(

                    toolName = "search_web",

                    arguments = buildJsonObject {

                        put(
                            "query",
                            "Kotlin tutorials"
                        )

                        put(
                            "url",
                            "https://example.com"
                        )
                    }
                ),

                // Incorrect tool name

                AgentToolCall(

                    toolName = "unknown_tool",

                    arguments = buildJsonObject {

                        put("query", "Kotlin")
                    }
                )
            )

            calls.forEach { call ->

                val result = tool.execute(call)

                assertEquals(
                    AgentToolStatus.BLOCKED,
                    result.status
                )
            }

            assertTrue(
                launchedUrls.isEmpty()
            )
        }

    // ========================================
    // TC11: BROWSER UNAVAILABLE
    // ========================================

    @Test
    fun unavailableBrowser_returnsFailure() =
        runBlocking {

            val unavailableTool = WebSearchTool(

                launchBrowser = {
                    false
                }
            )

            val result = unavailableTool.execute(

                createCall("Kotlin tutorials")
            )

            assertEquals(
                AgentToolStatus.FAILED,
                result.status
            )

            assertFalse(
                result.isSuccessful
            )
        }

    // ========================================
    // TC12: SECURITY EXCEPTION
    // ========================================

    @Test
    fun deniedBrowserLaunch_returnsBlockedResult() =
        runBlocking {

            val restrictedTool = WebSearchTool(

                launchBrowser = {

                    throw SecurityException(
                        "Browser launch denied"
                    )
                }
            )

            val result = restrictedTool.execute(

                createCall("Kotlin tutorials")
            )

            assertEquals(
                AgentToolStatus.BLOCKED,
                result.status
            )

            assertFalse(
                result.isSuccessful
            )
        }
}

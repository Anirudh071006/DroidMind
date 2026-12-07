
package com.droidmind.assistant.agent.tools.web

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

import com.droidmind.assistant.agent.model.*
import com.droidmind.assistant.agent.tools.AgentTool
import com.droidmind.assistant.agent.validation.AgentArgumentValidator

import dagger.hilt.android.qualifiers.ApplicationContext

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

import java.net.URLEncoder
import javax.inject.Inject

class WebSearchTool internal constructor(

    private val launchBrowser: suspend (String) -> Boolean

) : AgentTool {

    // ========================================
    // HILT CONSTRUCTOR
    // ========================================

    @Inject
    constructor(
        @ApplicationContext context: Context
    ) : this(

        launchBrowser = { url ->

            withContext(Dispatchers.Main) {

                try {

                    val intent = Intent(

                        Intent.ACTION_VIEW,

                        Uri.parse(url)

                    ).apply {

                        addCategory(
                            Intent.CATEGORY_BROWSABLE
                        )

                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK
                        )
                    }

                    context.startActivity(intent)

                    true

                } catch (e: ActivityNotFoundException) {

                    false
                }
            }
        }
    )

    private val validator = AgentArgumentValidator()

    // ========================================
    // TOOL DEFINITION
    // ========================================

    override val definition = AgentToolDefinition(

        name = "search_web",

        description =
            "Requests opening Google search results " +
                "for a user-provided search query. " +
                "Does not retrieve or summarize web results. " +
                "The query may be sent to Google. " +
                "Requires user confirmation.",

        parameters = listOf(

            AgentToolParameter(

                name = "query",

                description =
                    "The search query to send to Google. " +
                        "Maximum 500 characters. " +
                        "Do not include unrelated private information.",

                type = AgentParameterType.STRING
            )
        ),

        risk = AgentToolRisk.USER_VISIBLE_ACTION,

        requiresConfirmation = true
    )

    // ========================================
    // EXECUTE WEB SEARCH TOOL
    // ========================================

    override suspend fun execute(
        call: AgentToolCall
    ): AgentToolResult {

        // Validate request schema

        val validation =
            validator.validate(definition, call)

        if (!validation.isValid) {

            return failure(

                call = call,

                message =
                    validation.errors.joinToString("; "),

                status = AgentToolStatus.BLOCKED
            )
        }

        // Retrieve search query

        val rawQuery =
            call.arguments.getValue("query")
                .jsonPrimitive.content

        // ====================================
        // VALIDATE QUERY
        // ====================================

        if (
            rawQuery.isBlank() ||
            rawQuery.length > MAX_QUERY_LENGTH
        ) {

            return failure(

                call = call,

                message =
                    "Search query must contain " +
                        "1 to 500 characters.",

                status = AgentToolStatus.BLOCKED
            )
        }

        // Reject control characters

        if (rawQuery.any { it.isISOControl() }) {

            return failure(

                call = call,

                message =
                    "Search query contains invalid characters.",

                status = AgentToolStatus.BLOCKED
            )
        }

        val query = rawQuery.trim()

        // ====================================
        // BUILD SAFE SEARCH URL
        // ====================================

        val encodedQuery =
            URLEncoder.encode(
                query,
                "UTF-8"
            ).replace("+", "%20")

        val searchUrl =
            "$SEARCH_BASE_URL$encodedQuery"

        // ====================================
        // REQUEST BROWSER LAUNCH
        // ====================================

        return try {

            val launched =
                launchBrowser(searchUrl)

            if (!launched) {

                return failure(

                    call = call,

                    message =
                        "No compatible browser or web " +
                            "application is available."
                )
            }

            // =================================
            // STRUCTURED TOOL RESPONSE
            // =================================

            AgentToolResult(

                callId = call.id,

                toolName = definition.name,

                status = AgentToolStatus.HANDED_OFF,

                message =
                    "Requested Google search results for " +
                        "\"$query\". Check your browser " +
                        "to view the results.",

                data = buildJsonObject {

                    put("query", query)

                    put(
                        "search_engine",
                        "Google"
                    )

                    put(
                        "search_url",
                        searchUrl
                    )

                    put(
                        "launch_requested",
                        true
                    )

                    put(
                        "results_retrieved",
                        false
                    )
                }
            )

        } catch (e: SecurityException) {

            failure(

                call = call,

                message =
                    "Android denied the web search request.",

                status = AgentToolStatus.BLOCKED
            )
        }
    }

    // ========================================
    // FAILURE RESPONSE
    // ========================================

    private fun failure(

        call: AgentToolCall,

        message: String,

        status: AgentToolStatus =
            AgentToolStatus.FAILED

    ): AgentToolResult {

        return AgentToolResult(

            callId = call.id,

            toolName = call.toolName,

            status = status,

            message = message
        )
    }

    // ========================================
    // CONSTANTS
    // ========================================

    private companion object {

        const val MAX_QUERY_LENGTH = 500

        const val SEARCH_BASE_URL =
            "https://www.google.com/search?q="
    }
}

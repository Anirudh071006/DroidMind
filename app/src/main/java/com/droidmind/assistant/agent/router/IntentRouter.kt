
package com.droidmind.assistant.agent.router

/**
 * Determines the appropriate processing route
 * for a user request.
 *
 * Implementations must:
 *
 * 1. Perform routing locally without network requests.
 *
 * 2. Never execute Android tools directly.
 *
 * 3. Preserve the original user input when forwarding
 *    requests to an AI repository.
 *
 * 4. Avoid guessing missing tool arguments.
 *
 * 5. Avoid generating action proposals from educational,
 *    hypothetical or negated commands.
 *
 * 6. Return a clarification when required information
 *    is missing or ambiguous.
 *
 * 7. Validate locally generated tool calls against
 *    the registered tool definitions.
 *
 * Authorization and tool execution are responsibilities
 * of separate application layers.
 */
interface IntentRouter {

    /**
     * Classifies the supplied user prompt.
     *
     * @param prompt Original user input.
     *
     * @return The appropriate routing decision.
     */
    fun route(
        prompt: String
    ): IntentRoutingResult
}

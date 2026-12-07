
package com.droidmind.assistant.di

import com.droidmind.assistant.agent.gemini.GeminiFunctionMapper
import com.droidmind.assistant.agent.gemini.GeminiFunctionCallParser
import com.droidmind.assistant.agent.gemini.GeminiFunctionResultMapper
import com.droidmind.assistant.agent.tools.AgentToolRegistry

import com.droidmind.assistant.data.repository.GeminiAgentRepositoryImpl

import com.droidmind.assistant.domain.repository.AgentAiRepository
import com.droidmind.assistant.domain.repository.AiRepository

import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface AgentAiEntryPoint {

    // Agent repository interface
    fun agentAiRepository(): AgentAiRepository

    // Concrete implementation
    fun geminiAgentRepository(): GeminiAgentRepositoryImpl

    // Existing chatbot repository
    fun aiRepository(): AiRepository

    // Existing tool registry
    fun agentToolRegistry(): AgentToolRegistry

    // Gemini function declaration mapper
    fun geminiFunctionMapper(): GeminiFunctionMapper

    // Gemini function call parser
    fun geminiFunctionCallParser(): GeminiFunctionCallParser

    // Gemini function result mapper
    fun geminiFunctionResultMapper(): GeminiFunctionResultMapper
}

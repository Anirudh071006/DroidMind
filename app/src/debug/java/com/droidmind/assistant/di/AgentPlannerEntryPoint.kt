package com.droidmind.assistant.di

import com.droidmind.assistant.agent.planner.AgentTaskPlanner
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface AgentPlannerEntryPoint {
    fun agentTaskPlanner(): AgentTaskPlanner
}

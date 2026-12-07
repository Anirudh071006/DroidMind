package com.droidmind.assistant.di

import com.droidmind.assistant.agent.planner.AgentTaskPlanner
import com.droidmind.assistant.agent.planner.DefaultAgentTaskPlanner
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class AgentPlannerModule {
    @Binds
    abstract fun bindAgentTaskPlanner(implementation: DefaultAgentTaskPlanner): AgentTaskPlanner
}

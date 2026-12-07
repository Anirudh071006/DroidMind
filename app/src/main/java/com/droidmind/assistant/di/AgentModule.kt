
package com.droidmind.assistant.di

import com.droidmind.assistant.agent.tools.AgentToolRegistry

import com.droidmind.assistant.agent.tools.device.BatteryStatusTool
import com.droidmind.assistant.agent.tools.device.AppLaunchTool
import com.droidmind.assistant.agent.tools.device.SettingsTool
import com.droidmind.assistant.agent.tools.device.AlarmTool
import com.droidmind.assistant.agent.tools.device.TimerTool

import com.droidmind.assistant.agent.tools.utility.CalculatorTool
import com.droidmind.assistant.agent.tools.utility.DateTimeTool

import com.droidmind.assistant.agent.tools.web.WebSearchTool

import com.droidmind.assistant.agent.validation.AgentArgumentValidator

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AgentModule {

    // ========================================
    // AGENT ARGUMENT VALIDATOR
    // ========================================

    @Provides
    @Singleton
    fun provideAgentArgumentValidator():
            AgentArgumentValidator {

        return AgentArgumentValidator()
    }

    // ========================================
    // CENTRAL AGENT TOOL REGISTRY
    // ========================================

    @Provides
    @Singleton
    fun provideAgentToolRegistry(

        batteryStatusTool: BatteryStatusTool,

        calculatorTool: CalculatorTool,

        dateTimeTool: DateTimeTool,

        appLaunchTool: AppLaunchTool,

        settingsTool: SettingsTool,

        alarmTool: AlarmTool,

        timerTool: TimerTool,

        webSearchTool: WebSearchTool,

        validator: AgentArgumentValidator

    ): AgentToolRegistry {

        return AgentToolRegistry(

            tools = listOf(

                batteryStatusTool,

                calculatorTool,

                dateTimeTool,

                appLaunchTool,

                settingsTool,

                alarmTool,

                timerTool,

                webSearchTool
            ),

            validator = validator
        )
    }
}

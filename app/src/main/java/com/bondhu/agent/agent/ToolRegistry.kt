package com.bondhu.agent.agent

import android.content.Context
import com.bondhu.agent.agent.accessibility.AccessibilityTools
import com.bondhu.agent.agent.file.FileTools
import com.bondhu.agent.agent.reminder.ReminderTools
import com.bondhu.agent.agent.selfupdate.SelfUpdateTools
import com.bondhu.agent.data.SettingsRepository
import com.bondhu.agent.data.chat.ChatDao
import com.bondhu.agent.data.skills.SkillStore
import com.bondhu.agent.data.files.DocumentGenerator
import com.bondhu.agent.data.files.FileStore
import com.bondhu.agent.data.files.ImageGenerator
import com.bondhu.agent.data.provider.ToolSchema
import com.bondhu.agent.reminders.ReminderScheduler
import kotlinx.coroutines.flow.MutableStateFlow

class ToolRegistry(
    context: Context,
    fileStore: FileStore,
    documents: DocumentGenerator,
    images: ImageGenerator,
    dao: ChatDao,
    scheduler: ReminderScheduler,
    repository: SettingsRepository,
    skills: SkillStore,
    openSkill: MutableStateFlow<String?>
) {

    private val definitions: List<ToolDefinition> =
        AccessibilityTools(context).definitions() +
            FileTools(fileStore, documents, images).definitions() +
            ReminderTools(dao, scheduler).definitions() +
            SelfUpdateTools(repository, skills, openSkill).definitions()

    fun all(): List<ToolDefinition> = definitions

    fun find(name: String): ToolDefinition? = definitions.firstOrNull { it.name == name }

    fun modelSchemas(): List<ToolSchema> = definitions.map {
        ToolSchema(name = it.name, description = it.modelDescription, parameters = it.parameters)
    }
}

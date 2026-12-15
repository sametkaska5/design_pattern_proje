package com.ikcu.campusquest.domain.builder

import com.ikcu.campusquest.domain.composite.QuestGroupNode
import com.ikcu.campusquest.domain.composite.QuestTaskNode
import com.ikcu.campusquest.domain.model.QuestDefinition

/**
 * Senaryo oluşturma/yükleme sırasında tespit edilen yapısal hatalar.
 */
class ScenarioValidationException(message: String) : IllegalArgumentException(message)

/**
 * Doğrulanmış, oynanabilir senaryo modeli.
 */
data class Scenario(
    val id: String,
    val title: String,
    val description: String,
    val groups: List<QuestGroupNode>,
    val tasksById: Map<String, QuestDefinition>,
    val orderedTaskIds: List<String>
) {
    val maxPossibleScore: Int get() = tasksById.size * 100
}

/**
 * Builder Tasarım Deseni:
 * Senaryo içeriğini adım adım bir araya getirir; 
 */
class ScenarioBuilder {
    private var id: String = ""
    private var title: String = ""
    private var description: String = ""
    private val groupSpecs = linkedMapOf<String, GroupSpec>()
    private val taskList = mutableListOf<QuestDefinition>()

    private data class GroupSpec(
        val id: String,
        val title: String,
        val description: String
    )

    fun setId(id: String) = apply { this.id = id.trim() }

    fun setTitle(title: String) = apply { this.title = title.trim() }

    fun setDescription(description: String) = apply { this.description = description.trim() }

    fun addGroup(id: String, title: String, description: String = "") = apply {
        val cleanId = id.trim()
        if (cleanId.isEmpty()) {
            throw ScenarioValidationException("Grup kimliği boş olamaz.")
        }
        if (groupSpecs.containsKey(cleanId)) {
            throw ScenarioValidationException("Yinelenen grup tanımlayıcısı: '$cleanId'.")
        }
        groupSpecs[cleanId] = GroupSpec(cleanId, title.trim(), description.trim())
    }

    fun addTask(task: QuestDefinition) = apply {
        taskList.add(task)
    }

    fun build(): Scenario {
        validateHeader()
        val tasksById = validateTasks()
        validatePrerequisites(tasksById)
        detectCycles(tasksById)
        val groups = createGroupNodes()

        return Scenario(
            id = id,
            title = title,
            description = description,
            groups = groups,
            tasksById = tasksById,
            orderedTaskIds = tasksById.keys.toList()
        )
    }

    private fun validateHeader() {
        if (id.isEmpty()) throw ScenarioValidationException("Senaryo kimliği boş olamaz.")
        if (title.isEmpty()) throw ScenarioValidationException("Senaryo başlığı boş olamaz.")
        if (groupSpecs.isEmpty()) throw ScenarioValidationException("En az bir görev grubu tanımlanmalıdır.")
        if (taskList.isEmpty()) throw ScenarioValidationException("Senaryoda en az bir görev bulunmalıdır.")
    }

    private fun validateTasks(): Map<String, QuestDefinition> {
        val tasksById = linkedMapOf<String, QuestDefinition>()
        val seenStationCodes = hashSetOf<String>()

        for (task in taskList) {
            if (task.id.isBlank()) {
                throw ScenarioValidationException("Görev kimliği boş olamaz.")
            }
            if (tasksById.containsKey(task.id)) {
                throw ScenarioValidationException("Yinelenen görev tanımlayıcısı: '${task.id}'.")
            }
            if (!seenStationCodes.add(task.stationCode.uppercase())) {
                throw ScenarioValidationException("Yinelenen istasyon kodu: '${task.stationCode}'.")
            }
            if (!groupSpecs.containsKey(task.groupId)) {
                throw ScenarioValidationException("Görev '${task.id}' bilinmeyen bir gruba ('${task.groupId}') atanmış.")
            }
            if (task.hints.isEmpty() || task.hints.size > 2) {
                throw ScenarioValidationException("Görev '${task.id}' için 1 veya 2 ipucu tanımlanmalıdır.")
            }
            tasksById[task.id] = task
        }
        return tasksById
    }

    private fun validatePrerequisites(tasksById: Map<String, QuestDefinition>) {
        for (task in taskList) {
            for (prereqId in task.prerequisiteIds) {
                if (prereqId == task.id) {
                    throw ScenarioValidationException("Görev '${task.id}' kendisini önkoşul olarak gösteremez.")
                }
                if (!tasksById.containsKey(prereqId)) {
                    throw ScenarioValidationException(
                        "Görev '${task.id}' bilinmeyen önkoşula referans veriyor: '$prereqId'."
                    )
                }
            }
        }
    }

    private fun createGroupNodes(): List<QuestGroupNode> {
        val groupNodes = groupSpecs.values.associate { spec ->
            spec.id to QuestGroupNode(spec.id, spec.title, spec.description)
        }
        for (task in taskList) {
            groupNodes.getValue(task.groupId).addChild(QuestTaskNode(task))
        }
        return groupNodes.values.toList()
    }

    private fun detectCycles(tasksById: Map<String, QuestDefinition>) {
        val visiting = hashSetOf<String>() // Şu an kontrol edilen yol üzerindeki görevler
        val visited = hashSetOf<String>()  // Döngü olmadığı kesinleşen görevler

        fun checkTask(taskId: String) {
            if (taskId in visited) return
            if (!visiting.add(taskId)) {
                throw ScenarioValidationException(
                    "Döngüsel önkoşul bağımlılığı tespit edildi (görev: '$taskId')."
                )
            }
            for (prereqId in tasksById.getValue(taskId).prerequisiteIds) {
                checkTask(prereqId)
            }
            visiting.remove(taskId)
            visited.add(taskId)
        }

        for (taskId in tasksById.keys) {
            checkTask(taskId)
        }
    }
}

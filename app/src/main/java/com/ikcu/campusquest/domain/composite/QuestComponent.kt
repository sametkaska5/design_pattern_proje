package com.ikcu.campusquest.domain.composite

import com.ikcu.campusquest.domain.model.QuestDefinition
import com.ikcu.campusquest.domain.model.QuestStatus
import com.ikcu.campusquest.domain.model.TaskProgress

/**
 * Composite Tasarım Deseni:
 * Tekil görevleri (QuestTaskNode) ve görev gruplarını (QuestGroupNode)
 * ortak bir arayüz üzerinden ele alır. Grup hiyerarşisi önkoşullardan bağımsızdır.
 */
interface QuestComponent {
    val id: String
    val title: String
    fun totalTaskCount(): Int
    fun completedCount(progressMap: Map<String, TaskProgress>): Int
    fun completionRatio(progressMap: Map<String, TaskProgress>): Float {
        val total = totalTaskCount()
        if (total == 0) return 0f
        return completedCount(progressMap).toFloat() / total.toFloat()
    }
    fun isCompleted(progressMap: Map<String, TaskProgress>): Boolean {
        val total = totalTaskCount()
        return total > 0 && completedCount(progressMap) == total
    }
}

/**
 * Yaprak (Leaf) düğüm: Tekil bir görevi temsil eder.
 */
class QuestTaskNode(
    val definition: QuestDefinition
) : QuestComponent {
    override val id: String get() = definition.id
    override val title: String get() = definition.title

    override fun totalTaskCount(): Int = 1

    override fun completedCount(progressMap: Map<String, TaskProgress>): Int {
        return if (progressMap[definition.id]?.status == QuestStatus.COMPLETED) 1 else 0
    }
}

/**
 * Bileşik (Composite) düğüm: Adlandırılmış bir görev grubunu temsil eder.
 * Grup tamamlanması, içerdiği alt bileşenlerin durumundan dinamik olarak hesaplanır.
 */
class QuestGroupNode(
    override val id: String,
    override val title: String,
    val description: String
) : QuestComponent {
    private val _children = mutableListOf<QuestComponent>()
    val children: List<QuestComponent> get() = _children.toList()

    fun addChild(component: QuestComponent) {
        _children.add(component)
    }

    override fun totalTaskCount(): Int = _children.sumOf { it.totalTaskCount() }

    override fun completedCount(progressMap: Map<String, TaskProgress>): Int =
        _children.sumOf { it.completedCount(progressMap) }
}

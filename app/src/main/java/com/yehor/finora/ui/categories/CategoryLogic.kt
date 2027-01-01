package com.yehor.finora.ui.categories

import com.yehor.finora.data.repo.DeletionImpact
import com.yehor.finora.data.repo.ReassignTarget
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.category.CategoryNode
import com.yehor.finora.domain.category.CategoryRules
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.category.SiblingGroup
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.ui.common.CategoryPickerModel
import com.yehor.finora.ui.common.PickerMode
import com.yehor.finora.ui.common.PickerRow

object CategoryFormLogic {
    const val NAME_MAX = 50

    enum class NameError { EMPTY, TOO_LONG }

    fun nameError(name: String): NameError? {
        val n = name.trim()
        return when {
            n.isEmpty() -> NameError.EMPTY
            n.length > NAME_MAX -> NameError.TOO_LONG
            else -> null
        }
    }

    /** [level] is 0 for a top-level row. "Add subcategory" is not offered on level 3 rows (C11). */
    fun canAddSubcategory(level: Int): Boolean = level + 1 < CategoryRules.MAX_DEPTH

    /** What the bottom button of the form says; the blockers explain why it is disabled. */
    enum class CtaState { CREATE, SAVE, NAME_MISSING, NAME_TOO_LONG, PARENT_INVALID }

    fun ctaState(isEdit: Boolean, nameError: NameError?, parentCheck: CategoryRules.ParentCheck): CtaState = when {
        nameError == NameError.EMPTY -> CtaState.NAME_MISSING
        nameError == NameError.TOO_LONG -> CtaState.NAME_TOO_LONG
        parentCheck != CategoryRules.ParentCheck.OK -> CtaState.PARENT_INVALID
        isEdit -> CtaState.SAVE
        else -> CtaState.CREATE
    }
}

object CategoryListLogic {

    /** What [query] finds among the categories of [type], on every level, each with its own level and nothing to open. */
    fun found(tree: CategoryTree, type: CategoryType, query: String): List<PickerRow> =
        CategoryPickerModel.rows(tree, type, PickerMode.Assign(), expanded = emptySet(), query)
            .map { it.copy(level = tree.depthOf(it.category.id) - 1, hasChildren = false) }

    /** Splits the flat visible rows into one group per top-level category with its visible subtree. */
    fun groups(rows: List<PickerRow>): List<List<PickerRow>> {
        val out = ArrayList<MutableList<PickerRow>>()
        for (row in rows) {
            if (row.level == 0 || out.isEmpty()) out += mutableListOf(row) else out.last() += row
        }
        return out
    }

    /**
     * Every row of [type]'s tree in display order, as if every parent were expanded, so a collapsed subtree can
     * stay composed and animate open and shut. Each row's `expanded` is its real state in [expanded].
     */
    fun fullRows(tree: CategoryTree, type: CategoryType, expanded: Set<Long>): List<PickerRow> {
        val all = HashSet<Long>()
        fun collect(node: CategoryNode) {
            all += node.category.id
            node.children.forEach(::collect)
        }
        tree.rootsOf(type).forEach(::collect)
        return CategoryPickerModel.rows(tree, type, PickerMode.Assign(), all, query = "")
            .map { it.copy(expanded = it.category.id in expanded) }
    }

    /**
     * [expanded] after a tap on the chevron of [id]. With [alone] one branch is open at a time: opening it shuts every other
     * one, and its own parents stay open.
     */
    fun toggled(tree: CategoryTree, expanded: Set<Long>, id: Long, alone: Boolean): Set<Long> = when {
        id in expanded -> expanded - id
        !alone -> expanded + id
        else -> tree.ancestorsOf(id).mapTo(hashSetOf(id)) { it.id }
    }

    /**
     * The ids of [fullRows] that show under [expanded]: a top-level row always, any other only when its parent shows
     * and is expanded. [fullRows] lists parents before their children.
     */
    fun shownIds(fullRows: List<PickerRow>, expanded: Set<Long>): Set<Long> {
        val out = HashSet<Long>()
        for (row in fullRows) {
            val parent = row.category.parentId
            if (parent == null || (parent in out && parent in expanded)) out += row.category.id
        }
        return out
    }
}

/** State of the delete dialog (design 5.6). Names are resolved by the ViewModel from the current tree. */
data class DeleteDialogState(
    val categoryId: Long,
    val categoryName: String,
    val type: CategoryType,
    val impact: DeletionImpact,
    val target: ReassignTarget,
    val suggestedName: String?,
    val targetName: String?,
    val failed: Boolean = false,
    val icon: String? = null,
    val color: Long? = null,
)

enum class DeleteTargetOption { SUGGESTED, UNCATEGORIZED, OTHER }

object DeleteDialogLogic {

    /** The suggested target (the parent, or Uncategorized) is preselected. */
    fun initialTarget(impact: DeletionImpact): ReassignTarget =
        impact.suggestedTarget?.let { ReassignTarget.To(it) } ?: ReassignTarget.Uncategorized

    /** Direct operations and schedules need a destination; subcategories move up on their own (C8). */
    fun needsTarget(impact: DeletionImpact): Boolean = impact.directOperationCount > 0 || impact.scheduleCount > 0

    fun nothingToMove(impact: DeletionImpact): Boolean =
        impact.directOperationCount == 0 && impact.childCount == 0 && impact.scheduleCount == 0

    fun selectedOption(state: DeleteDialogState): DeleteTargetOption = when (val t = state.target) {
        ReassignTarget.Uncategorized -> DeleteTargetOption.UNCATEGORIZED
        is ReassignTarget.To ->
            if (t.categoryId == state.impact.suggestedTarget) DeleteTargetOption.SUGGESTED else DeleteTargetOption.OTHER
    }
}

object CategoryOrderLogic {

    /** Roots per type and children per node, in tree order. Empty groups are left out. */
    fun groups(tree: CategoryTree): Map<SiblingGroup, List<Long>> {
        val out = LinkedHashMap<SiblingGroup, List<Long>>()
        fun walk(nodes: List<CategoryNode>, group: SiblingGroup) {
            if (nodes.isNotEmpty()) out[group] = nodes.map { it.category.id }
            for (n in nodes) walk(n.children, SiblingGroup(n.category.type, n.category.id))
        }
        for (type in CategoryType.entries) walk(tree.rootsOf(type), SiblingGroup(type, null))
        return out
    }

    /** True when some group of [type] has at least two members. */
    fun canReorder(tree: CategoryTree, type: CategoryType): Boolean =
        groups(tree).any { (group, ids) -> group.type == type && ids.size >= 2 }

    /**
     * [categories] with each sibling group following its [draft]. Draft ids missing from the list are dropped and
     * members the draft does not know keep their incoming order after the drafted ones.
     */
    fun applyDraft(categories: List<Category>, draft: Map<SiblingGroup, List<Long>>): List<Category> {
        val queues = categories.groupBy { SiblingGroup(it.type, it.parentId) }.mapValues { (group, members) ->
            val byId = members.associateBy { it.id }
            val drafted = draft[group].orEmpty().mapNotNull { byId[it] }.distinctBy { it.id }
            val placed = drafted.mapTo(HashSet()) { it.id }
            ArrayDeque(drafted + members.filter { it.id !in placed })
        }
        return categories.map { queues.getValue(SiblingGroup(it.type, it.parentId)).removeFirst() }
    }
}

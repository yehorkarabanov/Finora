package com.yehor.finora.domain.category

import com.yehor.finora.domain.model.CategoryType

/** Categories that share a [type] and a [parentId] (null for the top level) and are ordered among themselves. */
data class SiblingGroup(val type: CategoryType, val parentId: Long?)

package com.yehor.finora.ui.navigation

import com.yehor.finora.domain.guide.GuideTopic
import kotlinx.serialization.Serializable

/** The guide's table of contents. */
@Serializable data object Guide : FinoraRoute

/** One chapter of the guide: a full-screen story with its own buttons. The topic travels by [name], which never changes. */
@Serializable
data class GuideChapterRoute(private val name: String) : FinoraRoute {
    constructor(topic: GuideTopic) : this(topic.name)

    val topic: GuideTopic get() = GuideTopic.valueOf(name)

    override val showsBottomBar: Boolean get() = false
}

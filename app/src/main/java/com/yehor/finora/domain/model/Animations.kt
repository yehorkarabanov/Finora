package com.yehor.finora.domain.model

/** How much of the app moves. */
enum class Animations(val storageValue: String) {
    ALL("all"),

    /** Short fades, nothing moves. */
    FEWER("fewer"),
    OFF("off");

    companion object {
        /** A missing or unknown value means [ALL]. */
        fun fromStorage(value: String?): Animations = entries.firstOrNull { it.storageValue == value } ?: ALL
    }
}

/** How full the battery is, in percent, if the phone says so, and whether the phone is saving power. */
data class Battery(val level: Int? = null, val isSaving: Boolean = false)

/** What the user chose: [choice], and below how many percent of battery [Animations.ALL] become fewer; 0 is never. */
data class AnimationSettings(val choice: Animations = Animations.ALL, val fewerBelow: Int = DEFAULT_LEVEL) {

    /** What is shown with this much [battery]. A phone that saves power counts as one with a low battery. */
    fun shownWith(battery: Battery): Animations {
        val isLow = battery.isSaving || battery.level != null && battery.level < fewerBelow
        return if (choice == Animations.ALL && fewerBelow > 0 && isLow) Animations.FEWER else choice
    }

    companion object {
        const val DEFAULT_LEVEL = 20
        const val HIGHEST_LEVEL = 50
        const val LEVEL_STEP = 5

        fun levelFromStorage(value: String?): Int = value?.toIntOrNull()?.takeIf { it in 0..HIGHEST_LEVEL } ?: DEFAULT_LEVEL
    }
}

package com.yehor.finora.designsystem.motion

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.MotionDurationScale
import com.yehor.finora.domain.model.Animations

/** How much of the app moves. Ask `rememberReduceMotion()`, which also knows what the phone wants. */
internal val LocalAnimations: ProvidableCompositionLocal<Animations> = compositionLocalOf { Animations.ALL }

/**
 * The speed of everything that is animated in the app's window and in the sheets and dialogs over it. The phone has a setting for
 * it, and without animations in the app everything is at its end at once, also the short fades that fewer animations leave.
 */
object AnimationSpeed : MotionDurationScale {
    @Volatile private var ofPhone = 1f
    @Volatile var isOff = false

    override val scaleFactor: Float get() = if (isOff) 0f else ofPhone

    /** Reads the phone's setting again; it can only change while the app is away. */
    fun readFrom(context: Context) {
        ofPhone = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }
}

/** Material's own components without motion: a sheet is there at once. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal object StillMotion : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = snap()
}

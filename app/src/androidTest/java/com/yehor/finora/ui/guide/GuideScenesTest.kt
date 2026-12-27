package com.yehor.finora.ui.guide

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.ui.guide.scenes.WelcomeChapter
import com.yehor.finora.ui.guide.stage.Beat
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.guide.stage.GuideStage
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * Walks through every moment of a chapter: whatever a step's marker taps, rings or zooms in on has to be on the drawn
 * screen at that moment, chapters of features that are not in the app yet included.
 *
 * With the runner argument `guideShots=true` it also saves a picture of every moment to the app's external files, with the
 * marker where it goes next.
 */
@RunWith(Parameterized::class)
internal class GuideScenesTest(private val name: String, private val chapter: GuideChapter, private val style: StyleId) {

    @get:Rule
    val rule = createComposeRule()

    private var moment by mutableStateOf(0 to 0)
    private var scene = GuideScene()

    @Test
    fun everythingTheMarkerTouchesIsThere() {
        val args = InstrumentationRegistry.getArguments()
        val shots = args.getString("guideShots") == "true"
        val dark = args.getString("guideTheme") != "light"
        rule.setContent {
            PreviewTheme(dark, style) {
                key(moment) {
                    scene = GuideScene(moment.first, moment.second).apply { still = true }
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        GuideStage(chapter, scene, description = null, Modifier.fillMaxSize())
                    }
                }
            }
        }
        val missing = mutableListOf<String>()
        chapter.steps.forEachIndexed { step, content ->
            for (beat in 0..content.beats.size) {
                rule.runOnIdle { moment = step to beat }
                rule.waitForIdle()
                val (touched, at) = when (val next = content.beats.getOrNull(beat)) {
                    is Beat.Tap -> next.anchor to Offset(next.x, next.y)
                    is Beat.Swipe -> next.anchor to Offset(next.fromX, next.y)
                    is Beat.Pinch -> next.anchor to Offset(0.5f, 0.5f)
                    is Beat.Wait, null -> null to Offset.Zero
                }
                rule.runOnIdle {
                    listOfNotNull(touched, content.spotAt(beat), content.closeUp)
                        .filter { name -> scene.centerOf(name)?.let { it.x in 0f..1f && it.y in 0f..1f } != true }
                        .forEach { missing += "step ${step + 1}, beat $beat: $it" }
                }
                if (shots) {
                    touched?.let { scene.bounds(it) }?.let { point(it, at) }
                    save("$name-${step + 1}-$beat")
                }
            }
        }
        assertEquals("not on the screen", emptyList<String>(), missing)
    }

    /**
     * A page can be turned at any moment, and a finished step starts over. The sheets and screens it closes are drawn until they are
     * gone, now by the numbers of the step after.
     */
    @Test
    fun everyMomentCanBeLeft() {
        // What is drawn by the numbers of a step is the same in every look, and this walk is long.
        assumeTrue(style == StyleId.entries.first())
        rule.mainClock.autoAdvance = false
        rule.setContent { PreviewTheme(dark = true, style = style) { GuideStage(chapter, scene, description = null, Modifier.fillMaxSize()) } }
        chapter.steps.forEachIndexed { step, content ->
            val last = content.beats.size
            for (beat in 0..last) {
                val after = listOfNotNull(step - 1, step + 1, step.takeIf { beat == last })
                for (next in after.filter { it in chapter.steps.indices }) {
                    draw(step, beat)
                    draw(next, beat = 0)
                }
            }
        }
    }

    /** A few frames of the moment: enough for what it opens to be there, and for what it closes to be on its way. */
    private fun draw(step: Int, beat: Int) {
        rule.runOnUiThread { scene.show(step, beat) }
        repeat(FRAMES) { rule.mainClock.advanceTimeByFrame() }
    }

    /** Puts the marker where it goes next, so that a picture shows whether it hits what it is meant for. */
    private fun point(target: Rect, at: Offset) = rule.runOnUiThread {
        runBlocking {
            scene.marker.position.snapTo(Offset(target.left + target.width * at.x, target.top + target.height * at.y))
            scene.marker.shown.snapTo(1f)
        }
    }

    private fun save(file: String) {
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null), "guide").apply { mkdirs() }
        // The first window of a run is not always drawn within the two seconds a capture waits for it.
        val picture = runCatching { rule.onRoot().captureToImage() }.getOrElse { rule.onRoot().captureToImage() }
        val image = picture.asAndroidBitmap()
        File(dir, "$file.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    companion object {
        private const val FRAMES = 2

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun chapters(): List<Array<Any>> =
            StyleId.entries.flatMap { style ->
                GuideTopic.entries.map { arrayOf<Any>("${it.name}-$style", it.chapter, style) } + listOf(arrayOf("WELCOME-$style", WelcomeChapter, style))
            }
    }
}

package com.yehor.finora.designsystem

import android.app.Application
import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.yehor.finora.designsystem.theme.LocalPreviewStyle
import com.yehor.finora.domain.model.StyleId
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import sergio.sastre.composable.preview.scanner.android.AndroidComposablePreviewScanner
import sergio.sastre.composable.preview.scanner.android.AndroidPreviewInfo
import sergio.sastre.composable.preview.scanner.core.preview.ComposablePreview

/**
 * Takes a picture of every `@Preview` with Robolectric on this computer, without an emulator: one PNG of the whole
 * height of each. Started by `scripts/preview-shots-jvm.ps1`, whose parameters arrive here in the
 * environment variables `PREVIEW_*`; without `PREVIEW_DIR` the class is left out of the unit tests (app/build.gradle.kts).
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// The plain Application keeps Hilt and the background work of the app out of a picture.
@Config(sdk = [37], application = Application::class)
class PreviewShotsJvmTest(private val name: String, private val preview: ComposablePreview<AndroidPreviewInfo>) {

    private val folder = File(requireNotNull(System.getenv("PREVIEW_DIR")) { "PREVIEW_DIR is not set" })
    private val style = System.getenv("PREVIEW_STYLE")?.let(StyleId::valueOf) ?: StyleId.FINORA
    private val info = preview.previewInfo

    /** The screen of the test emulator, as high as the preview asks. It has to be set before the activity starts. */
    @get:Rule(order = 0)
    val screen = object : ExternalResource() {
        override fun before() {
            val width = info.widthDp.takeIf { it > 0 } ?: WIDTH
            val height = info.heightDp.takeIf { it > 0 } ?: HEIGHT
            RuntimeEnvironment.setQualifiers("en-rUS-w${width}dp-h${height}dp-mdpi")
            RuntimeEnvironment.setFontScale(System.getenv("PREVIEW_FONT_SCALE")?.toFloat() ?: 1f)
        }
    }

    @get:Rule(order = 1)
    val rule = createComposeRule()

    @Test
    fun picture() {
        rule.setContent {
            // Charts are drawn whole in a preview, without their animation.
            CompositionLocalProvider(LocalInspectionMode provides true, LocalPreviewStyle provides style) {
                val background = if (info.showBackground && info.backgroundColor != 0L) Color(info.backgroundColor) else Color.White
                Box(Modifier.fillMaxSize().background(background)) { preview() }
            }
        }
        rule.waitForIdle()
        // A dialog or a sheet is a window of its own.
        val windows = rule.onAllNodes(isRoot())
        repeat(windows.fetchSemanticsNodes().size) { window ->
            val suffix = if (window == 0) "" else "-w${window + 1}"
            val file = File(folder, "$name$suffix.png")
            windows[window].captureRoboImage(file.path)
            check(!isBlank(file)) { "${file.name} is blank" }
        }
    }

    /** A picture of one colour means that nothing was drawn, and two such pictures would compare as equal. */
    private fun isBlank(file: File): Boolean {
        val picture = requireNotNull(BitmapFactory.decodeFile(file.path))
        val pixels = IntArray(picture.width * picture.height)
        picture.getPixels(pixels, 0, picture.width, 0, 0, picture.width, picture.height)
        return pixels.all { it == pixels[0] }
    }

    companion object {
        private const val WIDTH = 320
        private const val HEIGHT = 1000

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun previews(): List<Array<Any>> {
            val only = System.getenv("PREVIEW_ONLY")?.let(::Regex)
            val all = AndroidComposablePreviewScanner()
                .scanPackageTrees("com.yehor.finora")
                .includePrivatePreviews()
                .getPreviews()
                // A preview with a parameter is one picture for every value.
                .map { preview ->
                    val file = preview.declaringClass.substringAfterLast('.').removeSuffix("Kt")
                    val value = preview.previewIndex?.let { "_$it" }.orEmpty()
                    "$file.${preview.methodName}$value" to preview
                }
            check(all.size >= 160) { "only ${all.size} previews found" }
            val shots = all.filter { only?.containsMatchIn(it.first) != false }.sortedBy { it.first }
            check(shots.isNotEmpty()) { "no preview is called $only" }
            val twice = shots.groupBy { it.first }.filterValues { it.size > 1 }
            check(twice.isEmpty()) { "two previews have one name: ${twice.keys}" }
            return shots.map { arrayOf(it.first, it.second) }
        }
    }
}

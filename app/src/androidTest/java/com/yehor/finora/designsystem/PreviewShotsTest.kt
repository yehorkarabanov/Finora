package com.yehor.finora.designsystem

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.currentComposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.designsystem.theme.LocalPreviewStyle
import com.yehor.finora.designsystem.theme.StyleId
import java.io.File
import java.lang.reflect.Method
import java.lang.reflect.Modifier.isStatic
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

/**
 * Takes a picture of every `@Preview` without parameters, to compare the look before and after a change. Runs only with
 * the runner argument `previewShots=true`; `scripts/preview-shots.ps1` starts it, collects the pictures and compares them.
 * `previewStyle` and `previewFontScale` take the pictures of another style or of larger text, `previewOnly` those whose name has
 * a match for this regular expression.
 */
class PreviewShotsTest {

    @get:Rule
    val rule = createComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val folder = File(context.getExternalFilesDir(null), "previews")

    private val arguments = InstrumentationRegistry.getArguments()
    private val style = arguments.getString("previewStyle")?.let(StyleId::valueOf) ?: StyleId.FINORA
    private val fontScale = arguments.getString("previewFontScale")?.toFloat() ?: 1f

    private val only = arguments.getString("previewOnly")?.let(::Regex)

    private var shown by mutableStateOf<Shot?>(null)

    @Test
    fun everyPreview() {
        assumeTrue(arguments.getString("previewShots") == "true")
        val all = previews()
        assertTrue("only ${all.size} previews found", all.size >= 160)
        val catalog = all.count { it.name.startsWith("ComponentCatalog.") }
        assertTrue("$catalog previews of the catalog found", catalog == 4)
        val shots = all.filter { only?.containsMatchIn(it.name) != false }
        assertTrue("no preview is called $only", shots.isNotEmpty())

        folder.deleteRecursively()
        folder.mkdirs()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            shown?.let { shot ->
                key(shot.name) {
                    // Charts are drawn whole in a preview, without their animation.
                    CompositionLocalProvider(
                        LocalInspectionMode provides true,
                        LocalPreviewStyle provides style,
                        LocalDensity provides Density(LocalDensity.current.density, fontScale),
                    ) {
                        Box(Modifier.verticalScroll(shot.scroll)) {
                            Box(Modifier.requiredHeight(shot.height.dp)) { shot.draw(currentComposer) }
                        }
                    }
                }
            }
        }
        shots.forEach { shot ->
            try {
                take(shot)
            } catch (e: Throwable) {
                throw AssertionError("${shot.name} could not be drawn", e)
            }
        }
    }

    private fun take(shot: Shot) {
        setClock()
        rule.runOnUiThread { shown = shot }
        rule.mainClock.advanceTimeBy(SETTLE_MS, ignoreFrameDuration = true)
        rule.waitForIdle()
        var page = 0
        while (true) {
            val windows = rule.onAllNodes(isRoot())
            // A dialog or a sheet covers the page and does not scroll with it: once is enough.
            val last = if (page == 0) windows.fetchSemanticsNodes().lastIndex else 0
            for (window in 0..last) save(windows[window], "${shot.name}-$page" + if (window == 0) "" else "-w${window + 1}")
            if (shot.scroll.value >= shot.scroll.maxValue) return
            rule.runOnUiThread { shot.scroll.dispatchRawDelta(shot.scroll.viewportSize.toFloat()) }
            rule.mainClock.advanceTimeByFrame()
            rule.waitForIdle()
            page++
        }
    }

    /** Previews show today's date and time. With the same moment in every run, pictures of different days can be compared. */
    private fun setClock() {
        shell("cmd time_detector set_auto_detection_enabled false")
        shell("cmd alarm set-time $NOON")
        val off = abs(System.currentTimeMillis() - NOON)
        assertTrue("the clock of the emulator is $off ms off", off < 10_000)
    }

    /** Waits for the end of [command]: its output closes then. */
    private fun shell(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes() }
    }

    private fun save(window: SemanticsNodeInteraction, file: String) {
        // The first window of a run is not always drawn within the two seconds a capture waits for it.
        val picture = runCatching { window.captureToImage() }.getOrElse { window.captureToImage() }
        File(folder, "$file.png").outputStream().use { picture.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** [draw] is the preview itself, called the way the compiler calls it. */
    private class Shot(val name: String, val height: Int, val draw: (Composer) -> Unit) {
        val scroll = ScrollState(0)
    }

    private fun previews(): List<Shot> {
        @Suppress("DEPRECATION") // Nothing else lists the classes of an app.
        val classes = dalvik.system.DexFile(context.packageCodePath).entries().toList()
        return classes
            .filter { it.startsWith("com.yehor.finora.") && it.endsWith("Kt") }
            .flatMap { Class.forName(it, false, context.classLoader).declaredMethods.toList() }
            .filter(::isPreview)
            .map { method ->
                method.isAccessible = true
                val file = method.declaringClass.simpleName.removeSuffix("Kt")
                Shot("$file.${method.name}", if (file == "ComponentCatalog") CATALOG_HEIGHT else HEIGHT) { composer ->
                    method.invoke(null, composer, 0)
                }
            }
            .sortedBy { it.name }
    }

    private fun isPreview(method: Method): Boolean =
        isStatic(method.modifiers) &&
            method.parameterTypes.contentEquals(arrayOf(Composer::class.java, Int::class.javaPrimitiveType)) &&
            PreviewName.containsMatchIn(method.name)

    private companion object {
        /** 26 December 2026, 12:00 UTC. */
        const val NOON = 1_798_286_400_000L
        const val SETTLE_MS = 2000L
        const val HEIGHT = 1000
        const val CATALOG_HEIGHT = 26000
        val PreviewName = Regex("Preview|Light$|Dark$")
    }
}

package com.yehor.finora

import com.yehor.finora.data.cloudbackup.CloudBackup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** What may leave the phone through Android's backup: the snapshot directory and nothing else. */
class BackupConfigurationTest {

    private fun parse(path: String): Element =
        DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File(path)).documentElement

    private fun children(parent: Element): List<Element> =
        (0 until parent.childNodes.length).mapNotNull { parent.childNodes.item(it) as? Element }

    private val sections = children(parse("src/main/res/xml/data_extraction_rules.xml")).associateBy { it.tagName }
    private val manifest = File("src/main/AndroidManifest.xml").readText()

    @Test
    fun onlyTheSnapshotDirectoryIsIncluded() {
        assertEquals(setOf("cloud-backup", "device-transfer"), sections.keys)
        sections.values.forEach { section ->
            // One <include> makes Android leave out everything that is not included.
            val rule = children(section).single()
            assertEquals("include", rule.tagName)
            assertEquals("file", rule.getAttribute("domain"))
            assertEquals(CloudBackup.DIRECTORY, rule.getAttribute("path"))
        }
    }

    @Test
    fun theCloudCopyIsOnlyMadeEncrypted() {
        assertEquals("true", sections.getValue("cloud-backup").getAttribute("disableIfNoEncryptionCapabilities"))
    }

    @Test
    fun manifestUsesTheAgentAndTheRules() {
        assertTrue(manifest.contains("""android:dataExtractionRules="@xml/data_extraction_rules""""))
        assertTrue(manifest.contains("""android:allowBackup="true""""))
        assertTrue(manifest.contains("""android:backupAgent=".data.cloudbackup.FinoraBackupAgent""""))
        // Without it Android would ask the agent for key-value data and get nothing.
        assertTrue(manifest.contains("""android:fullBackupOnly="true""""))
        assertTrue(manifest.contains("PROPERTY_USE_RESTRICTED_BACKUP_MODE"))
        assertFalse(manifest.contains("android:fullBackupContent"))
    }
}

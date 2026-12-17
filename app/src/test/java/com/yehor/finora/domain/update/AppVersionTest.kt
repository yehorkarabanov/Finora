package com.yehor.finora.domain.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionTest {

    @Test
    fun `parses release versions and tags`() {
        assertEquals(AppVersion(1, 3, 0), AppVersion.parse("1.3.0"))
        assertEquals(AppVersion(1, 3, 0), AppVersion.parse("v1.3.0"))
        assertEquals("1.10.2", AppVersion.parse("v1.10.2").toString())
    }

    @Test
    fun `rejects dev builds and odd tags`() {
        listOf("0.0.0-dev", "1.3", "1.3.0-rc1", "", "latest", "v1.3.0.1").forEach {
            assertNull(it, AppVersion.parse(it))
        }
    }

    @Test
    fun `compares numerically, not as text`() {
        assertTrue(AppVersion.isNewer("1.10.0", "1.9.9"))
        assertTrue(AppVersion.isNewer("v2.0.0", "1.99.99"))
        assertTrue(AppVersion.isNewer("1.3.1", "1.3.0"))
        assertFalse(AppVersion.isNewer("1.3.0", "1.3.0"))
        assertFalse(AppVersion.isNewer("1.2.9", "1.3.0"))
    }

    @Test
    fun `a dev build or unknown latest is never out of date`() {
        assertFalse(AppVersion.isNewer("1.3.0", "0.0.0-dev"))
        assertFalse(AppVersion.isNewer(null, "1.3.0"))
    }
}

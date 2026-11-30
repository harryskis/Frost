package com.frost.update

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdateRulesTest {
    private fun release(version: String, prerelease: Boolean, minecraft: String = "26.3", draft: Boolean = false, jar: Boolean = true) =
        UpdateRules.Release(
            tag = "v$version",
            name = "Frost v$version for $minecraft",
            prerelease = prerelease,
            draft = draft,
            assets = if (jar) listOf(UpdateRules.Asset("frost-$version.jar", "https://example.invalid/frost-$version.jar", 10, null)) else emptyList(),
        )

    private val releases = listOf(
        release("0.4.0-beta.10", prerelease = true),
        release("0.4.0-beta.9", prerelease = true),
        release("0.3.0", prerelease = false),
        release("0.2.0", prerelease = false, minecraft = "26.1.2"),
    )

    @Test
    fun `versions compare the semantic-versioning way`() {
        assertTrue(UpdateRules.compareVersions("0.4.0", "0.4.0-beta.5")!! > 0)
        assertTrue(UpdateRules.compareVersions("0.4.0-beta.10", "0.4.0-beta.9")!! > 0)
        assertTrue(UpdateRules.compareVersions("0.4.0-beta.1", "0.3.0")!! > 0)
        assertTrue(UpdateRules.compareVersions("0.10.0", "0.9.9")!! > 0)
        assertTrue(UpdateRules.compareVersions("1.0.0-alpha", "1.0.0-beta")!! < 0)
        assertTrue(UpdateRules.compareVersions("1.0.0-beta", "1.0.0-beta.1")!! < 0)
        assertEquals(0, UpdateRules.compareVersions("v0.4.0", "0.4.0"))
        assertEquals(0, UpdateRules.compareVersions("0.4", "0.4.0"))
        assertNull(UpdateRules.compareVersions("latest", "0.4.0"))
    }

    @Test
    fun `betas get the newest beta, releases only full releases`() {
        assertEquals("0.4.0-beta.10", UpdateRules.choose(releases, "0.4.0-beta.5", "26.3", allowReleases = true, allowBetas = true)?.version)
        assertEquals("0.4.0-beta.10", UpdateRules.choose(releases, "0.3.0", "26.3", allowReleases = false, allowBetas = true)?.version)
        assertEquals("0.3.0", UpdateRules.choose(releases, "0.2.0", "26.3", allowReleases = true, allowBetas = false)?.version)
        assertNull(UpdateRules.choose(releases, "0.3.0", "26.3", allowReleases = false, allowBetas = false))
    }

    @Test
    fun `never installs an older or the same version`() {
        // A beta of 0.4.0 is newer than the 0.3.0 release, so Releases alone leaves it be.
        assertNull(UpdateRules.choose(releases, "0.4.0-beta.5", "26.3", allowReleases = true, allowBetas = false))
        assertNull(UpdateRules.choose(releases, "0.4.0-beta.10", "26.3", allowReleases = true, allowBetas = true))
        // But the full 0.4.0 release does replace its betas.
        val withRelease = releases + release("0.4.0", prerelease = false)
        assertEquals("0.4.0", UpdateRules.choose(withRelease, "0.4.0-beta.10", "26.3", allowReleases = true, allowBetas = false)?.version)
    }

    @Test
    fun `skips drafts, other Minecraft versions, and releases with no jar`() {
        val skipped = listOf(
            release("0.5.0", prerelease = false, draft = true),
            release("0.6.0", prerelease = false, minecraft = "26.4"),
            release("0.7.0", prerelease = false, jar = false),
            release("0.4.1", prerelease = false),
        )
        assertEquals("0.4.1", UpdateRules.choose(skipped, "0.4.0", "26.3", allowReleases = true, allowBetas = true)?.version)
        assertNull(UpdateRules.minecraftVersionOf("Frost v0.1.0 Beta"))
        assertEquals("26.3", UpdateRules.minecraftVersionOf("Frost v0.4.0-beta.5 for 26.3"))
    }

    @Test
    fun `the Windows script only moves the new jar in once the old one is gone`() {
        val script = UpdateRules.windowsInstallScript(1234, "C:\\mods\\frost-0.4.0.jar", "C:\\Temp\\it's.jar", "C:\\mods\\frost-0.4.1.jar")
        assertTrue(script.startsWith("Wait-Process -Id 1234"))
        assertTrue("'C:\\Temp\\it''s.jar'" in script)
        assertTrue(script.indexOf("Remove-Item") < script.indexOf("Move-Item"))
        assertTrue("if (-not (Test-Path -LiteralPath 'C:\\mods\\frost-0.4.0.jar')) { Move-Item" in script)
    }
}

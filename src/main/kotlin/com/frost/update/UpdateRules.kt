package com.frost.update

/**
 * The decisions behind [AutoUpdater], kept free of Minecraft and network types so they're
 * unit-testable: comparing versions, picking which GitHub release to install, and the script
 * that swaps the jar on Windows.
 */
object UpdateRules {
    /** A file attached to a release; [sha256] is GitHub's digest of it, when it gives one. */
    data class Asset(val name: String, val url: String, val size: Long, val sha256: String?)

    /** One GitHub release. [name] is its title, like "Frost v0.4.0-beta.5 for 26.3". */
    data class Release(val tag: String, val name: String, val prerelease: Boolean, val draft: Boolean, val assets: List<Asset>)

    /** The release to install: [version] without the tag's "v", and its jar. */
    data class Update(val version: String, val prerelease: Boolean, val asset: Asset)

    private data class Version(val core: List<Int>, val pre: List<String>)

    // The end of a release title, "... for 26.3": the Minecraft version its jar is built for.
    private val FOR_MINECRAFT = Regex("""\bfor (\S+)$""")

    private fun parse(text: String): Version? {
        val clean = text.trim().removePrefix("v").substringBefore('+')
        val core = clean.substringBefore('-').split('.').map { it.toIntOrNull() ?: return null }
        val pre = if ('-' in clean) clean.substringAfter('-').split('.') else emptyList()
        if (pre.any { it.isEmpty() }) return null
        return Version(core, pre)
    }

    /**
     * Compares two versions like "0.4.0" and "0.4.0-beta.5" the semantic-versioning way: a beta
     * comes before its release, and "beta.10" after "beta.9". Null if either can't be read.
     */
    fun compareVersions(first: String, second: String): Int? {
        val a = parse(first) ?: return null
        val b = parse(second) ?: return null
        for (i in 0 until maxOf(a.core.size, b.core.size)) {
            val diff = a.core.getOrElse(i) { 0 }.compareTo(b.core.getOrElse(i) { 0 })
            if (diff != 0) return diff
        }
        if (a.pre.isEmpty() || b.pre.isEmpty()) return b.pre.size.coerceAtMost(1) - a.pre.size.coerceAtMost(1)
        for (i in 0 until minOf(a.pre.size, b.pre.size)) {
            val diff = comparePart(a.pre[i], b.pre[i])
            if (diff != 0) return diff
        }
        return a.pre.size.compareTo(b.pre.size)
    }

    private fun comparePart(first: String, second: String): Int {
        val a = first.toIntOrNull()
        val b = second.toIntOrNull()
        return when {
            a != null && b != null -> a.compareTo(b)
            a != null -> -1
            b != null -> 1
            else -> first.compareTo(second)
        }
    }

    /** The Minecraft version a release's title says it's for, or null if it doesn't say. */
    fun minecraftVersionOf(releaseName: String): String? = FOR_MINECRAFT.find(releaseName.trim())?.groupValues?.get(1)

    /** Whether the Releases and Betas toggles let a release of this kind in. */
    fun allows(prerelease: Boolean, releases: Boolean, betas: Boolean): Boolean = if (prerelease) betas else releases

    /**
     * The newest release worth installing over [current] on Minecraft [minecraft]: published,
     * of a kind the toggles allow, built for this Minecraft version, newer than what's running,
     * and with its frost-<version>.jar attached. Null if there's none.
     */
    fun choose(releases: List<Release>, current: String, minecraft: String, allowReleases: Boolean, allowBetas: Boolean): Update? = releases
        .asSequence()
        .filter { !it.draft && allows(it.prerelease, allowReleases, allowBetas) }
        .filter { minecraftVersionOf(it.name) == minecraft }
        .mapNotNull { release ->
            val version = release.tag.removePrefix("v")
            if ((compareVersions(version, current) ?: return@mapNotNull null) <= 0) return@mapNotNull null
            val jar = release.assets.firstOrNull { it.name == "frost-$version.jar" } ?: return@mapNotNull null
            Update(version, release.prerelease, jar)
        }
        .maxWithOrNull { a, b -> compareVersions(a.version, b.version) ?: 0 }

    private fun powershellQuote(path: String) = "'" + path.replace("'", "''") + "'"

    // How many times, a quarter second apart, to try deleting the old jar after the game closes.
    private const val DELETE_ATTEMPTS = 40

    /**
     * The PowerShell that finishes an update on Windows, which keeps the running jar locked until
     * the game has closed: waits for process [pid] to end, deletes the [current] jar, and only
     * once it's gone moves the [download] into place as [target]. Moving it in while the old one
     * is still there would leave two Frosts in the mods folder, which stops the game loading.
     */
    fun windowsInstallScript(pid: Long, current: String, download: String, target: String): String {
        val old = powershellQuote(current)
        return listOf(
            "Wait-Process -Id $pid -ErrorAction SilentlyContinue",
            "for (\$i = 0; \$i -lt $DELETE_ATTEMPTS -and (Test-Path -LiteralPath $old); \$i++) { " +
                "Remove-Item -LiteralPath $old -Force -ErrorAction SilentlyContinue; Start-Sleep -Milliseconds 250 }",
            "if (-not (Test-Path -LiteralPath $old)) { " +
                "Move-Item -LiteralPath ${powershellQuote(download)} -Destination ${powershellQuote(target)} -Force }",
        ).joinToString("; ")
    }
}

package com.frost.update

import com.frost.Frost
import com.frost.config.ModConfig
import com.frost.util.TextUtils
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.loader.api.FabricLoader
import net.fabricmc.loader.api.metadata.ModOrigin
import net.minecraft.network.chat.Component
import org.slf4j.LoggerFactory
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.time.Duration
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Auto Update: checks Frost's GitHub releases when the game starts and every hour after,
 * downloads a newer jar in the background - releases, betas or both, as chosen - and checks it
 * against GitHub's SHA-256. The swap happens when the game closes: the new jar goes into the
 * mods folder and the old one is deleted. On Windows the running jar stays locked until the game
 * has fully exited, so a hidden PowerShell finishes it (see [UpdateRules.windowsInstallScript]).
 *
 * Modelled on NoammAddons' UpdateChecker.
 */
object AutoUpdater {
    private val logger = LoggerFactory.getLogger("frost.update")
    private const val RELEASES_URL = "https://api.github.com/repos/harryskis/Frost/releases?per_page=30"
    private const val FIRST_CHECK_DELAY_SECONDS = 5L
    private const val CHECK_INTERVAL_MINUTES = 60L
    private const val HTTP_OK = 200

    private val client: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()

    private val worker = Executors.newSingleThreadScheduledExecutor { task ->
        Thread(task, "Frost updater").apply { isDaemon = true }
    }

    /** A downloaded update waiting for the game to close: [download] replaces [current] as [target]. */
    private data class Pending(val update: UpdateRules.Update, val download: Path, val current: Path, val target: Path)

    @Volatile private var pending: Pending? = null

    // Chat lines from the worker thread, shown once there's a player to show them to.
    private val notices = ConcurrentLinkedQueue<String>()

    fun register() {
        worker.scheduleWithFixedDelay({ check(manual = false) }, FIRST_CHECK_DELAY_SECONDS, CHECK_INTERVAL_MINUTES * 60, TimeUnit.SECONDS)
        Runtime.getRuntime().addShutdownHook(Thread(::install, "Frost update install"))
        ClientTickEvents.END_CLIENT_TICK.register { client ->
            val player = client.player ?: return@register
            while (true) {
                val line = notices.poll() ?: break
                player.sendSystemMessage(Component.literal(TextUtils.FROST_TAG + line))
            }
        }
    }

    /** The menu's Check Now: checks straight away, and says in chat what it found. */
    fun checkNow() {
        worker.execute { check(manual = true) }
    }

    private fun notify(line: String) {
        notices.add(line)
    }

    private fun currentVersion(): String? =
        FabricLoader.getInstance().getModContainer(Frost.MOD_ID).orElse(null)?.metadata?.version?.friendlyString

    private fun minecraftVersion(): String? =
        FabricLoader.getInstance().getModContainer("minecraft").orElse(null)?.metadata?.version?.friendlyString

    /** The jar Frost is running from, or null when it isn't one - such as in a development run. */
    private fun currentJar(): Path? {
        if (FabricLoader.getInstance().isDevelopmentEnvironment) return null
        val origin = FabricLoader.getInstance().getModContainer(Frost.MOD_ID).orElse(null)?.origin ?: return null
        if (origin.kind != ModOrigin.Kind.PATH) return null
        return origin.paths.singleOrNull()?.takeIf { Files.isRegularFile(it) && it.fileName.toString().endsWith(".jar") }
    }

    private fun check(manual: Boolean) {
        try {
            if (!ModConfig.isAutoUpdateEnabled()) {
                if (manual) notify("§cTurn on Auto Update first.")
                return
            }
            val releases = ModConfig.isAutoUpdateReleases()
            val betas = ModConfig.isAutoUpdateBetas()
            if (!releases && !betas) {
                if (manual) notify("§cTurn on Releases or Betas to get updates.")
                return
            }
            val current = currentVersion()
            val jar = currentJar()
            val minecraft = minecraftVersion()
            if (current == null || jar == null || minecraft == null) {
                if (manual) notify("§cFrost isn't running from a jar in your mods folder, so it can't update itself.")
                return
            }

            val update = UpdateRules.choose(fetchReleases(), current, minecraft, releases, betas)
            if (update == null) {
                if (manual) notify("§aFrost is up to date (§f$current§a).")
                return
            }
            if (pending?.update?.version == update.version) {
                if (manual) notify("§aFrost §f${update.version}§a is downloaded - it'll be installed when you close the game.")
                return
            }

            val download = download(update.asset)
            pending?.download?.let { Files.deleteIfExists(it) }
            pending = Pending(update, download, jar, jar.resolveSibling(update.asset.name))
            logger.info("Downloaded Frost ${update.version}, to install on close")
            notify("§aDownloaded Frost §f${update.version}§a - it'll be installed when you close the game.")
        } catch (e: Exception) {
            logger.warn("Couldn't check for updates", e)
            if (manual) notify("§cCouldn't check for updates: ${e.message}")
        }
    }

    private fun request(url: String): HttpRequest.Builder = HttpRequest.newBuilder(URI.create(url))
        .timeout(Duration.ofMinutes(2))
        .header("User-Agent", "Frost-Updater")

    private fun fetchReleases(): List<UpdateRules.Release> {
        val response = client.send(
            request(RELEASES_URL).header("Accept", "application/vnd.github+json").GET().build(),
            HttpResponse.BodyHandlers.ofString(),
        )
        check(response.statusCode() == HTTP_OK) { "GitHub answered ${response.statusCode()}" }
        return JsonParser.parseString(response.body()).asJsonArray.map { it.asJsonObject }.map(::parseRelease)
    }

    private fun parseRelease(json: JsonObject) = UpdateRules.Release(
        tag = json.get("tag_name")?.asString.orEmpty(),
        name = json.get("name")?.takeIf { !it.isJsonNull }?.asString.orEmpty(),
        prerelease = json.get("prerelease")?.asBoolean ?: false,
        draft = json.get("draft")?.asBoolean ?: false,
        assets = json.getAsJsonArray("assets")?.map { it.asJsonObject }?.map { asset ->
            UpdateRules.Asset(
                name = asset.get("name").asString,
                url = asset.get("browser_download_url").asString,
                size = asset.get("size")?.asLong ?: -1,
                sha256 = asset.get("digest")?.takeIf { !it.isJsonNull }?.asString?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:"),
            )
        }.orEmpty(),
    )

    /** Downloads [asset] to a temporary file, refusing it unless its size and SHA-256 match GitHub's. */
    private fun download(asset: UpdateRules.Asset): Path {
        val response = client.send(request(asset.url).GET().build(), HttpResponse.BodyHandlers.ofByteArray())
        check(response.statusCode() == HTTP_OK) { "download answered ${response.statusCode()}" }
        val bytes = response.body()
        if (asset.size >= 0) check(bytes.size.toLong() == asset.size) { "download was ${bytes.size} bytes, expected ${asset.size}" }
        asset.sha256?.let { expected ->
            val actual = MessageDigest.getInstance("SHA-256").digest(bytes).toHexString()
            check(actual.equals(expected, ignoreCase = true)) { "download's checksum didn't match" }
        }
        return Files.createTempFile("frost-update-", ".jar").also { Files.write(it, bytes) }
    }

    /** On close: puts the downloaded jar in place of the running one, if Auto Update still wants it. */
    private fun install() {
        val update = pending ?: return
        try {
            val stillWanted = ModConfig.isAutoUpdateEnabled() &&
                UpdateRules.allows(update.update.prerelease, ModConfig.isAutoUpdateReleases(), ModConfig.isAutoUpdateBetas())
            if (!stillWanted || !Files.exists(update.download)) {
                Files.deleteIfExists(update.download)
                return
            }
            logger.info("Installing Frost ${update.update.version} as ${update.target}")
            if (System.getProperty("os.name").startsWith("Windows")) {
                val script = UpdateRules.windowsInstallScript(
                    ProcessHandle.current().pid(),
                    update.current.toAbsolutePath().toString(),
                    update.download.toAbsolutePath().toString(),
                    update.target.toAbsolutePath().toString(),
                )
                ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden", "-Command", script).start()
            } else {
                // Elsewhere a jar in use can be deleted, so it's done here.
                Files.deleteIfExists(update.current)
                Files.move(update.download, update.target, StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (e: Exception) {
            logger.warn("Couldn't install the Frost update", e)
        }
    }
}

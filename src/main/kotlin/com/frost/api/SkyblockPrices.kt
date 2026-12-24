package com.frost.api

import com.frost.util.TextUtils
import com.google.gson.JsonParser
import org.slf4j.LoggerFactory
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.CompletableFuture

/**
 * Live Skyblock item prices, for Auto Croesus. Bazaar items go by their instant-sell price (what
 * selling one straight away would get, the price a Dungeon Chest Key is usually quoted at), and
 * everything else by its lowest BIN. Neither needs an API key. Kept for 10 minutes at a time.
 */
object SkyblockPrices {
    private val logger = LoggerFactory.getLogger("frost.prices")
    private val client: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()

    private const val BAZAAR_URL = "https://api.hypixel.net/v2/skyblock/bazaar"
    private const val ITEMS_URL = "https://api.hypixel.net/v2/resources/skyblock/items"

    // Moulberry's lowestbin.json, which most mods used, has been down. Hysky's names pets as
    // LVL_1_LEGENDARY_SPIRIT, which Tricked's leaves out, so both are merged.
    private val BIN_URLS = listOf("https://hysky.de/api/auctions/lowestbins", "https://lb.tricked.dev/lowestbins")
    private const val MAX_AGE_MILLIS = 10 * 60 * 1000L

    @Volatile private var bazaar: Map<String, Double> = emptyMap()
    @Volatile private var bins: Map<String, Double> = emptyMap()
    @Volatile private var idsByName: Map<String, String> = emptyMap()
    @Volatile private var tiersById: Map<String, String> = emptyMap()
    @Volatile private var updatedAt = 0L
    private var pending: CompletableFuture<Boolean>? = null

    val isFresh: Boolean get() = bazaar.isNotEmpty() && System.currentTimeMillis() - updatedAt < MAX_AGE_MILLIS

    /** Fetches everything again, or joins a fetch already going. True if the Bazaar came back,
     * which is the least that's needed - a missing BIN list only leaves auction items unpriced. */
    @Synchronized
    fun refresh(): CompletableFuture<Boolean> {
        pending?.takeIf { !it.isDone }?.let { return it }
        val bazaarFetch = get(BAZAAR_URL).thenApply { it?.let(::parseBazaar) }
        val binFetches = BIN_URLS.map { url -> get(url).thenApply { it?.let(::parseBins) } }
        val itemsFetch = if (idsByName.isEmpty()) get(ITEMS_URL).thenApply { it?.let(::parseItems) } else CompletableFuture.completedFuture(null)
        val all = listOf(bazaarFetch, itemsFetch) + binFetches
        val future = CompletableFuture.allOf(*all.toTypedArray()).thenApply {
            val newBazaar = bazaarFetch.join() ?: return@thenApply false
            bazaar = newBazaar
            val newBins = binFetches.mapNotNull { it.join() }
            if (newBins.isNotEmpty()) bins = newBins.fold(HashMap()) { merged, next -> merged.apply { putAll(next) } }
            itemsFetch.join()?.let { (ids, tiers) ->
                idsByName = ids
                tiersById = tiers
            }
            updatedAt = System.currentTimeMillis()
            logger.info("Prices updated: ${bazaar.size} Bazaar, ${bins.size} BIN, ${idsByName.size} item names")
            true
        }.exceptionally { e ->
            logger.warn("Couldn't update prices", e)
            false
        }
        pending = future
        return future
    }

    /** The coins one of [id] sells for on the Bazaar straight away, or null if it can't be. */
    fun bazaarSellPrice(id: String): Double? = bazaar[id]?.takeIf { it > 0 }

    /** [id]'s Bazaar instant-sell price, or else its lowest BIN. Something on the Bazaar that
     * nobody has a buy order for, like most junk books, is worth nothing. Null for an item that's
     * in neither, which could be anything. */
    fun value(id: String): Double? = bazaarSellPrice(id) ?: bins[id] ?: bazaar[id]

    /** The Skyblock ID of the item called [name], or null if no item has that name. */
    fun idForName(name: String): String? = idsByName[name]

    /** [id]'s rarity, like "EPIC", or null if it isn't known. */
    fun tierOf(id: String): String? = tiersById[id]

    private fun get(url: String): CompletableFuture<String?> {
        val request = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .timeout(Duration.ofSeconds(20))
            .header("User-Agent", "Frost")
            .GET()
            .build()
        return client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
            .thenApply { response -> response.body().takeIf { response.statusCode() == 200 } }
            .exceptionally { e ->
                logger.warn("Couldn't fetch $url: ${e.message}")
                null
            }
    }

    private fun parseBazaar(body: String): Map<String, Double>? = runCatching {
        val products = JsonParser.parseString(body).asJsonObject.getAsJsonObject("products")
        products.entrySet().mapNotNull { (id, product) ->
            // 0 when it has no buy orders, which is kept to tell it apart from an unknown item.
            val price = product.asJsonObject.getAsJsonObject("quick_status")?.get("sellPrice")?.asDouble ?: return@mapNotNull null
            id to price.coerceAtLeast(0.0)
        }.toMap()
    }.getOrNull()

    private fun parseBins(body: String): Map<String, Double>? = runCatching {
        JsonParser.parseString(body).asJsonObject.entrySet().associate { (id, price) -> id to price.asDouble }
    }.getOrNull()

    // Each name's ID, and each ID's rarity. Starred dungeon items share their plain version's name, and a
    // chest only ever holds the plain one.
    private fun parseItems(body: String): Pair<Map<String, String>, Map<String, String>>? = runCatching {
        val result = HashMap<String, String>()
        val tiers = HashMap<String, String>()
        for (item in JsonParser.parseString(body).asJsonObject.getAsJsonArray("items")) {
            val obj = item.asJsonObject
            val id = obj.get("id")?.asString ?: continue
            val name = obj.get("name")?.asString?.let(TextUtils::stripFormatting) ?: continue
            obj.get("tier")?.asString?.let { tiers[id] = it }
            if (!id.startsWith("STARRED_")) result.putIfAbsent(name, id)
        }
        result to tiers
    }.getOrNull()
}

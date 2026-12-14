package com.keiranhaas.stream

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

class AdBlocker(context: Context) {

    private val file = File(context.filesDir, "blocklist2.txt")

    @Volatile
    private var domains: Set<String> = BUNDLED
    private val learned: MutableSet<String> = ConcurrentHashMap.newKeySet()

    suspend fun load() = withContext(Dispatchers.IO) {
        val extra = if (file.exists()) file.readLines().toHashSet() else emptySet()
        domains = BUNDLED + extra
    }

    suspend fun refreshIfStale() = withContext(Dispatchers.IO) {
        val ageMs = System.currentTimeMillis() - file.lastModified()
        if (file.exists() && ageMs < Config.FILTER_REFRESH_HOURS * 3_600_000L) return@withContext
        val found = HashSet<String>()
        for (url in Config.FILTER_LIST_URLS) {
            try {
                download(url) { line -> parse(line)?.let { found.add(it) } }
            } catch (e: Exception) {
            }
        }
        if (found.size > 500) {
            file.writeText(found.joinToString("\n"))
            domains = BUNDLED + found
        }
    }

    fun shouldBlock(host: String): Boolean =
        Hosts.matches(host, domains) ||
                Hosts.matches(host, learned) ||
                Hosts.matches(host, Config.EXTRA_BLOCKED) ||
                host.contains("adexchange")

    fun learn(host: String) {
        learned.add(host.lowercase())
    }

    private val recent = java.util.concurrent.ConcurrentLinkedDeque<String>()

    private val adPattern = Regex(
        "(popunder|pop-under|popads|clickunder|/adserver|/ads?[/._?-]|[/._-]ads?\\.js|adsbygoogle|/banners?/|prebid|vast\\.xml|/vpaid)",
        RegexOption.IGNORE_CASE
    )

    fun shouldBlockRequest(url: String, host: String, thirdParty: Boolean): Boolean {
        if (shouldBlock(host)) return true
        return thirdParty && adPattern.containsMatchIn(url)
    }

    fun record(host: String, blocked: Boolean) {
        recent.addFirst((if (blocked) "X " else "  ") + host)
        while (recent.size > 40) recent.removeLast()
    }

    fun recentSummary(): String = recent.toList().distinct().take(12).joinToString("\n")

    private fun download(url: String, onLine: (String) -> Unit) {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            connection.inputStream.bufferedReader().useLines { it.forEach(onLine) }
        } finally {
            connection.disconnect()
        }
    }

    private val abpRule = Regex("""^\|\|([a-z0-9.-]+)\^(?:\$(.*))?$""")
    private val plainHost = Regex("""^[a-z0-9][a-z0-9.-]*\.[a-z]{2,}$""")
    private val allowedOptions = setOf("third-party", "3p", "popup", "script", "subdocument")

    private fun parse(line: String): String? {
        val l = line.trim().lowercase()
        if (l.isEmpty() || l.startsWith("!") || l.startsWith("[") || l.startsWith("#") || l.startsWith("@@")) return null
        abpRule.matchEntire(l)?.let { m ->
            val options = m.groupValues[2]
            val ok = options.isEmpty() || options.split(',').all { it in allowedOptions }
            return if (ok) m.groupValues[1] else null
        }
        return if (plainHost.matches(l)) l else null
    }

    companion object {
        private val BUNDLED = setOf(
            "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com",
            "popads.net", "popcash.net", "propellerads.com", "propellerclick.com", "exoclick.com",
            "exosrv.com", "juicyads.com", "trafficjunky.net", "adsterra.com", "hilltopads.net",
            "clickadu.com", "adcash.com", "a-ads.com", "adnxs.com", "adsrvr.org", "pubmatic.com",
            "rubiconproject.com", "openx.net", "criteo.com", "taboola.com", "outbrain.com", "mgid.com",
            "revcontent.com", "onclickads.net", "onclasrv.com", "clickaine.com", "adskeeper.com",
            "ad-maven.com", "admaven.com", "richpush.co", "monetag.com", "yllix.com", "bidvertiser.com",
            "revenuehits.com", "zedo.com", "smartadserver.com", "adform.net", "adtng.com",
            "tsyndicate.com", "amazon-adsystem.com", "moatads.com", "serving-sys.com", "advertising.com",
            "adsco.re", "ero-advertising.com", "realsrv.com", "magsrv.com", "popunder.net"
        )
    }
}

class AdBridge(
    private val blocker: AdBlocker,
    private val policy: SitePolicy,
    private val onBlocked: () -> Unit
) {
    @android.webkit.JavascriptInterface
    fun report(host: String) {
        val h = host.lowercase()
        if (h.length > 100 || !h.contains('.')) return
        if (policy.isAllowed(h)) return
        blocker.learn(h)
    }

    @android.webkit.JavascriptInterface
    fun blocked() {
        onBlocked()
    }
}
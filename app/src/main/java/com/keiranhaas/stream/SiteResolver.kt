package com.keiranhaas.stream

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Collections

class SiteResolver(context: Context) {

    private val prefs = context.getSharedPreferences("stream", Context.MODE_PRIVATE)

    val report: MutableList<String> = Collections.synchronizedList(mutableListOf<String>())

    private class Page(val finalUrl: String, val body: String)

    suspend fun resolve(onStatus: (String) -> Unit): String? = withContext(Dispatchers.IO) {
        report.clear()
        onStatus("Reading site lists…")
        val links = LinkedHashMap<String, String>()
        for (source in Config.SOURCE_PAGES) {
            val page = get(source) ?: continue
            val found = extractLinks(page.finalUrl, page.body)
            report.add("${short(source)}: ${found.size} links")
            for (link in found) {
                links.putIfAbsent(normalize(link), link)
            }
        }

        val candidates = links.values.take(Config.MAX_CANDIDATES)
        if (candidates.isNotEmpty()) {
            onStatus("Checking ${candidates.size} sites…")
            val found = firstOperational(candidates)
            if (found != null) {
                prefs.edit().putString("last", found).apply()
                return@withContext found
            }
        }

        onStatus("Trying last working site…")
        prefs.getString("last", null)?.let { check(it) }
    }

    private suspend fun firstOperational(candidates: List<String>): String? = coroutineScope {
        val jobs = candidates.map { async(Dispatchers.IO) { check(it) } }
        for (job in jobs) {
            val result = job.await()
            if (result != null) {
                jobs.forEach { it.cancel() }
                return@coroutineScope result
            }
        }
        null
    }

    private fun short(url: String): String =
        url.removePrefix("https://").removePrefix("www.").trimEnd('/').take(32)

    private fun check(url: String): String? {
        val page = get(url) ?: return null
        if (!page.finalUrl.startsWith("https://", ignoreCase = true)) {
            report.add("${short(url)}: redirected to non-https")
            return null
        }
        val lower = page.body.lowercase()
        if (page.body.length < Config.MIN_PAGE_CHARS) {
            report.add("${short(url)}: too short (${page.body.length})")
            return null
        }
        if (!lower.contains("<body")) {
            report.add("${short(url)}: no body tag")
            return null
        }
        val marker = Config.ERROR_MARKERS.firstOrNull { lower.contains(it) }
        if (marker != null) {
            report.add("${short(url)}: marker \"$marker\"")
            return null
        }
        return page.finalUrl
    }

    private fun get(url: String): Page? {
        var connection: HttpURLConnection? = null
        return try {
            connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = Config.CONNECT_TIMEOUT_MS
            connection.readTimeout = Config.READ_TIMEOUT_MS
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", Config.USER_AGENT)
            connection.setRequestProperty("Accept", "text/html,application/xhtml+xml")
            val code = connection.responseCode
            if (code !in 200..299) {
                report.add("${short(url)}: HTTP $code")
                return null
            }
            val finalUrl = connection.url.toString()
            val body = connection.inputStream.use { it.readLimited(Config.MAX_PAGE_BYTES) }
            Page(finalUrl, body)
        } catch (e: Exception) {
            report.add("${short(url)}: ${e.javaClass.simpleName}")
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun InputStream.readLimited(max: Int): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (out.size() < max) {
            val n = read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
        }
        return out.toString("UTF-8")
    }

    private val hrefRegex =
        Regex("""<a\s[^>]*?href\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)

    private fun hostRoot(url: String): String? = try {
        URI(url).host?.let { Hosts.root(it) }
    } catch (e: Exception) {
        null
    }

    private fun extractLinks(base: String, html: String): List<String> {
        val keyword = Config.LINK_KEYWORD.lowercase()
        val sourceRoots = Config.SOURCE_PAGES.mapNotNull { hostRoot(it) }.toSet()
        return hrefRegex.findAll(html).mapNotNull { match ->
            val raw = match.groupValues[1].replace("&amp;", "&").trim()
            val absolute = try {
                URI(base).resolve(raw).toString()
            } catch (e: Exception) {
                null
            }
            absolute?.takeIf {
                val root = hostRoot(it)
                it.startsWith("https://", ignoreCase = true) &&
                    it.lowercase().contains(keyword) &&
                    root != null && root !in sourceRoots
            }
        }.toList()
    }

    private fun normalize(link: String): String = try {
        val uri = URI(link)
        val host = (uri.host ?: return link.lowercase()).lowercase().removePrefix("www.")
        val port = if (uri.port > 0) ":${uri.port}" else ""
        val path = (uri.rawPath ?: "").trimEnd('/')
        val query = uri.rawQuery?.let { "?$it" } ?: ""
        host + port + path + query
    } catch (e: Exception) {
        link.lowercase()
    }
}
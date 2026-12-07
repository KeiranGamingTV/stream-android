package com.keiranhaas.stream

import android.net.Uri

object Hosts {
    private val secondLevel = setOf("co", "com", "org", "net", "gov", "edu", "ac")

    fun root(host: String): String {
        val h = host.lowercase().trimEnd('.')
        val parts = h.split('.')
        if (parts.size <= 2) return h
        val n = if (parts[parts.size - 2] in secondLevel && parts.last().length == 2) 3 else 2
        return parts.takeLast(n).joinToString(".")
    }

    fun matches(host: String, domains: Set<String>): Boolean {
        if (domains.isEmpty()) return false
        var h = host.lowercase()
        while (true) {
            if (h in domains) return true
            val i = h.indexOf('.')
            if (i < 0) return false
            h = h.substring(i + 1)
        }
    }
}

class SitePolicy(startUrl: String) {
    val siteRoot: String = Hosts.root(Uri.parse(startUrl).host.orEmpty())

    fun isAllowed(host: String): Boolean =
        Hosts.root(host) == siteRoot || Hosts.matches(host, Config.ALLOWED_HOSTS)
}
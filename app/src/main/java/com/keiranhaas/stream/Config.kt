package com.keiranhaas.stream

object Config {
    val SOURCE_PAGES = listOf(
        "https://gostreameast.link",
        "https://gostreameast.is"
    )

    const val LINK_KEYWORD = "streameast"

    val ALLOWED_HOSTS = setOf("streamea.st")

    val EXTRA_BLOCKED = setOf(
        "daffytrainel.com",
        "adexchangeclear.com",
        "acscdn.com",
        "yamaexchange.com",
        "usrpubtrck.com",
        "cloudflareinsights.com"
    )

    val BLOCKED_PATHS = setOf("/config.js")

    const val CONNECT_TIMEOUT_MS = 6000
    const val READ_TIMEOUT_MS = 8000
    const val MAX_CANDIDATES = 12
    const val MIN_PAGE_CHARS = 1000
    const val MAX_PAGE_BYTES = 1_500_000

    val ERROR_MARKERS = listOf(
        "domain is for sale",
        "this domain is parked",
        "account suspended",
        "default web server page",
        "403 forbidden",
        "404 not found",
        "502 bad gateway",
        "503 service",
        "error 1016",
        "origin dns error",
        "checking your browser"
    )

    val FILTER_LIST_URLS = listOf(
        "https://easylist.to/easylist/easylist.txt",
        "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=nohtml&showintro=0&mimetype=plaintext",
        "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/wildcard/popupads-onlydomains.txt",
        "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/wildcard/nsfw-onlydomains.txt"
    )
    const val FILTER_REFRESH_HOURS = 24L

    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
}
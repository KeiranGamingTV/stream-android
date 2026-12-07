package com.keiranhaas.stream

object Config {
    val SOURCE_PAGES = listOf(
        "https://REPLACE-WITH-FIRST-SOURCE-SITE.com",
        "https://REPLACE-WITH-SECOND-SOURCE-SITE.com"
    )

    const val LINK_KEYWORD = "REPLACE_WITH_KEYWORD"

    val ALLOWED_HOSTS = setOf<String>()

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
        "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=nohtml&showintro=0&mimetype=plaintext"
    )
    const val FILTER_REFRESH_HOURS = 24L

    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
}
package com.sikoro.videomusicdownloader.logic

import java.net.URLEncoder

/** Percent-encoding helpers that match the web app's encodeURIComponent usage. */
object UrlEncoding {
    fun encodeQuery(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    fun encodePath(value: String): String =
        encodeQuery(value).replace("%2F", "/")
}

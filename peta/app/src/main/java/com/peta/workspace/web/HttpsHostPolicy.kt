package com.peta.workspace.web

import java.net.URI
import java.util.Locale

/** One explicitly approved HTTPS hostname; never wildcard or accept credentials/nonstandard ports. */
object HttpsHostPolicy {
    fun host(url: String): String? = runCatching {
        val u = URI(url)
        if (!u.scheme.equals("https", true) || u.rawUserInfo != null || (u.port != -1 && u.port != 443)) return null
        u.host?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
    }.getOrNull()

    fun allowed(url: String, approvedHost: String): Boolean =
        host(url)?.let { approvedHost.isNotBlank() && it == approvedHost.lowercase(Locale.ROOT) } == true
}

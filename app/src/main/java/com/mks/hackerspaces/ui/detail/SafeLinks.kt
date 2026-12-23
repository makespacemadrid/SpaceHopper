package com.mks.hackerspaces.ui.detail

import java.net.URI

/*
 * Everything a space publishes comes from third parties, so nothing is opened unless its scheme
 * is one that only shows something or opens a chat: no intent:, file:, content:, javascript:...
 * Besides http(s), mailto, tel and geo, the chat schemes xmpp:, irc:, ircs: and matrix: are
 * allowed because the spec publishes addresses in them and they can only join a conversation.
 */

private val SCHEME = Regex("^([a-zA-Z][a-zA-Z0-9+.-]*):(.*)$")
private val BARE_DOMAIN = Regex("^([a-z0-9-]+\\.)+[a-z]{2,}(/.*)?$", RegexOption.IGNORE_CASE)
private val EMAIL = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

/** The URI to open for a published [raw] value, or null if it must not be opened. */
fun safeUri(raw: String?): String? {
    val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    if (value.any { it.isWhitespace() || it.isISOControl() }) return null
    val match = SCHEME.matchEntire(value) ?: return value.takeIf { BARE_DOMAIN.matches(it) }?.let { "https://$it" }
    val scheme = match.groupValues[1].lowercase()
    val rest = match.groupValues[2]
    return when (scheme) {
        "http", "https" -> "$scheme:$rest".takeIf { rest.startsWith("//") && rest.length > 2 && rest[2] != '/' }
        "webcal" -> safeUri("https:$rest")
        // Without the query, which could prefill a message or attach something
        "mailto" -> mailto(rest.substringBefore('?'))
        "tel" -> tel(rest)
        "geo", "xmpp", "irc", "ircs", "matrix" -> "$scheme:$rest".takeIf { rest.isNotEmpty() }
        else -> null
    }
}

fun mailto(address: String?): String? = address?.trim()?.takeIf { EMAIL.matches(it) }?.let { "mailto:$it" }

/** Digits and a leading "+" only: `*` and `#` would form dialler codes. */
fun tel(number: String?): String? {
    val text = number?.trim() ?: return null
    if (text.any { !it.isDigit() && it !in "+-(). /" }) return null
    val digits = text.filter { it.isDigit() }
    return digits.takeIf { it.length >= 3 }?.let { "tel:" + (if (text.startsWith("+")) "+" else "") + it }
}

/** Where to look at a `geo` point; the label is the space name. */
fun geoUri(lat: Double, lon: Double, label: String): String =
    "geo:$lat,$lon?q=$lat,$lon(${encode(label.replace('(', ' ').replace(')', ' '))})"

private fun encode(value: String) = java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")

private val HANDLE = Regex("^@?([A-Za-z0-9_.-]+)$")

private fun handle(value: String, base: String): String? =
    safeUri(value).takeIf { "://" in value || '/' in value }
        ?: HANDLE.matchEntire(value.trim())?.let { base + it.groupValues[1] }

enum class ContactKind { EMAIL, PHONE, MATRIX, MASTODON, IRC, MAILING_LIST, TELEGRAM, DISCORD, XMPP, TWITTER, FACEBOOK, INSTAGRAM }

/** Turns a contact, published as an address, a handle or a URL, into something to open. */
fun contactUri(kind: ContactKind, value: String): String? {
    val text = value.trim()
    val web = safeUri(text)?.takeIf { it.startsWith("http") && ("://" in text || '/' in text) }
    return when (kind) {
        ContactKind.EMAIL -> mailto(text.removePrefix("mailto:"))
        ContactKind.PHONE -> tel(text.removePrefix("tel:"))
        ContactKind.MAILING_LIST -> web ?: mailto(text.removePrefix("mailto:")) ?: safeUri(text)
        ContactKind.MATRIX -> web ?: text.takeIf { it.length > 1 && it[0] in "#@!" && ':' in it }
            ?.let { "https://matrix.to/#/" + it.replace("#", "%23") } ?: safeUri(text)
        ContactKind.MASTODON -> web ?: text.removePrefix("@").split('@').takeIf { it.size == 2 }
            ?.let { (user, host) -> safeUri("https://$host/@$user") }
        ContactKind.IRC -> safeUri(text)?.takeIf { it.startsWith("irc") || it.startsWith("http") }
        ContactKind.XMPP -> if (EMAIL.matches(text)) "xmpp:$text" else safeUri(text)
        ContactKind.DISCORD -> safeUri(text)
        ContactKind.TELEGRAM -> handle(text, "https://t.me/")
        ContactKind.TWITTER -> handle(text, "https://x.com/")
        ContactKind.FACEBOOK -> handle(text, "https://www.facebook.com/")
        ContactKind.INSTAGRAM -> handle(text, "https://www.instagram.com/")
    }
}

/** Images are only ever fetched from the web: a published "file:" logo must not be read. */
fun webImage(url: String?): String? = url?.takeIf {
    runCatching { URI(it).scheme?.lowercase() }.getOrNull() in setOf("http", "https")
}

package com.mks.hackerspaces.data.labs

private val BLOCK_TAG = Regex("(?i)<\\s*(br|/p|/div|/li|/h[1-6])[^>]*>")
private val TAG = Regex("<[^<>]*>")
private val MARKDOWN_LINK = Regex("!?\\[([^\\]]*)]\\(([^()\\s]*)[^()]*\\)")
private val LINE_MARK = Regex("(?m)^[ \\t]*(#{1,6}[ \\t]*|>[ \\t]?)")
private val EMPHASIS = Regex("(\\*\\*|__|~~|`)")
private val ENTITY = Regex("&(#x[0-9a-fA-F]{1,6}|#[0-9]{1,7}|[a-zA-Z]{2,8});")
private val NAMED = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ")

/**
 * fablabs.io descriptions are free text that may carry HTML or Markdown. The app shows them as
 * plain text, so the markup is removed; nothing in them is ever interpreted.
 */
fun plainText(raw: String?, maxLength: Int = 2000): String? {
    if (raw == null) return null
    val text = raw.replace("\r", "")
        .replace(BLOCK_TAG, "\n")
        .replace(TAG, "")
        .replace(MARKDOWN_LINK, "$1")
        .replace(LINE_MARK, "")
        .replace(EMPHASIS, "")
        .replace(ENTITY) { match ->
            val name = match.groupValues[1]
            if (name.startsWith("#")) {
                val code = if (name.startsWith("#x")) name.drop(2).toIntOrNull(16) else name.drop(1).toIntOrNull()
                code?.takeIf { Character.isValidCodePoint(it) }?.let { String(Character.toChars(it)) } ?: ""
            } else NAMED[name.lowercase()] ?: match.value
        }
        .replace(Regex("[ \\t\\u00A0]+"), " ")
        .replace(Regex(" ?\n ?"), "\n")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
    if (text.isEmpty()) return null
    return if (text.length <= maxLength) text else text.take(maxLength).trimEnd() + "…"
}

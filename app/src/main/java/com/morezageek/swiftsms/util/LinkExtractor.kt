package com.morezageek.swiftsms.util

object LinkExtractor {

    data class LinkMatch(
        val start: Int,
        val end: Int,
        val displayText: String,
        val url: String
    )

    // Matches http(s)://..., www...., and common domain links like mci.ir/etebar without matching numbers like 1.0.3
    private val urlRegex = Regex(
        """(?i)(?:https?://[^\s<>'"()\[\]{}]+|(?<![\w/@])www\.[^\s<>'"()\[\]{}]+|(?<![\w/@])(?:[a-z0-9-]+\.)+(?:ir|com|org|net|io|app|me|co|ly|gg|tv|info|xyz|shop|dev|ai|edu|gov)(?:/[^\s<>'"()\[\]{}]*)?)"""
    )

    private val trailingPunctuation = setOf('.', ',', '!', '?', ':', ';', '،', '؛', ')', ']', '}', '»', '"', '\'')

    fun extractLinks(text: String): List<LinkMatch> {
        if (text.isBlank()) return emptyList()
        val matches = ArrayList<LinkMatch>()
        for (match in urlRegex.findAll(text)) {
            var end = match.range.last + 1
            while (end > match.range.first && text[end - 1] in trailingPunctuation) {
                end--
            }
            if (end <= match.range.first) continue
            val raw = text.substring(match.range.first, end)
            val normalizedUrl = if (raw.startsWith("http://", ignoreCase = true) ||
                raw.startsWith("https://", ignoreCase = true)
            ) {
                raw
            } else {
                "https://$raw"
            }
            matches.add(
                LinkMatch(
                    start = match.range.first,
                    end = end,
                    displayText = raw,
                    url = normalizedUrl
                )
            )
        }
        return matches
    }
}

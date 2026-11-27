package dev.audy.app.data

import java.net.URLDecoder
import java.nio.charset.StandardCharsets

data class M3uEntry(
    val uri: String,
    val customTitle: String? = null,
)

object M3uCodec {
    fun parse(content: String): List<M3uEntry> {
        val entries = mutableListOf<M3uEntry>()
        val seen = HashSet<String>()
        var pendingTitle: String? = null
        for (rawLine in content.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                val comma = line.indexOf(',')
                pendingTitle = if (comma >= 0 && comma + 1 < line.length) {
                    line.substring(comma + 1).trim().takeIf { it.isNotEmpty() }
                } else {
                    null
                }
            } else if (!line.startsWith("#")) {
                if (seen.add(line)) {
                    entries.add(M3uEntry(uri = line, customTitle = pendingTitle))
                }
                pendingTitle = null
            }
        }
        return entries
    }

    fun serialize(entries: List<M3uEntry>): String {
        if (entries.isEmpty()) return ""
        val hasTitles = entries.any { !it.customTitle.isNullOrBlank() }
        val sb = StringBuilder()
        if (hasTitles) sb.append("#EXTM3U\n")
        for (entry in entries) {
            val custom = entry.customTitle?.trim()
            if (!custom.isNullOrEmpty()) {
                sb.append("#EXTINF:-1,").append(custom).append('\n')
            }
            sb.append(entry.uri).append('\n')
        }
        return sb.toString()
    }

    fun defaultTitleForUri(uri: String): String {
        val decoded = runCatching {
            URLDecoder.decode(uri, StandardCharsets.UTF_8.name())
        }.getOrDefault(uri)
        val segment = decoded.substringAfterLast('/').substringAfterLast(':')
        val dot = segment.lastIndexOf('.')
        return if (dot > 0) segment.substring(0, dot) else segment.ifBlank { uri }
    }
}

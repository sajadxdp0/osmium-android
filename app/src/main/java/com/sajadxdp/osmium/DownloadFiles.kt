package com.sajadxdp.osmium

import java.io.File

internal object DownloadFiles {
    private val invalidCharacters = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")

    fun sanitizeFilename(name: String?): String {
        val cleaned = name.orEmpty()
            .replace(invalidCharacters, "_")
            .trim()
            .trimStart('.')
            .take(120)
            .trimEnd('.', ' ')
        return cleaned.ifBlank { "download" }
    }

    fun create(directory: File, name: String): File? {
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val extension = if (dot > 0) name.substring(dot) else ""
        var index = 0
        while (index < 1_000) {
            val suffix = if (index == 0) "" else "-$index"
            val candidate = File(directory, "$base$suffix$extension")
            try {
                if (candidate.createNewFile()) return candidate
            } catch (error: Exception) {
                return null
            }
            index += 1
        }
        return null
    }
}

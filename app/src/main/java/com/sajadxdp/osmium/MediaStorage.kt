package com.sajadxdp.osmium

import android.content.Context
import java.io.File
import java.io.InputStream
import java.util.Locale

enum class MediaKind(val folder: String, val label: String, private val mimePrefix: String) {
    IMAGE("images", "Images", "image/"),
    VIDEO("videos", "Videos", "video/"),
    AUDIO("audio", "Audio", "audio/");

    companion object {
        fun fromMimeType(value: String?): MediaKind? {
            val mimeType = value.orEmpty().substringBefore(';').trim().lowercase(Locale.ROOT)
            if (!mimeType.matches(Regex("[a-z0-9!#$&^_.+-]+/[a-z0-9!#$&^_.+-]+"))) return null
            return entries.firstOrNull { mimeType.startsWith(it.mimePrefix) }
        }

        fun fromFolder(folder: String): MediaKind? = entries.firstOrNull { it.folder == folder }
    }
}

internal data class StoredMedia(
    val id: String,
    val name: String,
    val mimeType: String,
    val kind: MediaKind,
    val sizeBytes: Long,
    val modifiedAt: Long,
)

internal object MediaStorage {
    private const val METADATA_DIRECTORY = ".osmium-metadata"

    fun root(context: Context): File = File(context.getExternalFilesDir(null) ?: context.filesDir, "Osmium/media")

    fun save(context: Context, name: String, mimeType: String, body: InputStream): StoredMedia? =
        save(root(context), name, mimeType, body)

    fun save(root: File, name: String, mimeType: String, body: InputStream): StoredMedia? {
        val normalizedMime = mimeType.substringBefore(';').trim().lowercase(Locale.ROOT)
        val kind = MediaKind.fromMimeType(normalizedMime) ?: return null
        val directory = File(root, kind.folder)
        if (!directory.isDirectory && !directory.mkdirs()) return null
        val file = DownloadFiles.create(directory, DownloadFiles.sanitizeFilename(name)) ?: return null
        val metadataDirectory = File(directory, METADATA_DIRECTORY)
        val metadata = File(metadataDirectory, "${file.name}.mime")
        return try {
            body.use { input -> file.outputStream().use { output -> input.copyTo(output) } }
            if (!metadataDirectory.isDirectory && !metadataDirectory.mkdirs()) {
                error("Could not create media metadata directory")
            }
            if (!metadata.createNewFile()) error("Could not create media metadata")
            metadata.writeText(normalizedMime, Charsets.UTF_8)
            StoredMedia(
                id = "${kind.folder}/${file.name}",
                name = file.name,
                mimeType = normalizedMime,
                kind = kind,
                sizeBytes = file.length(),
                modifiedAt = file.lastModified(),
            )
        } catch (_: Exception) {
            file.delete()
            metadata.delete()
            null
        }
    }

    fun list(root: File): List<StoredMedia> = MediaKind.entries
        .flatMap { kind ->
            File(root, kind.folder).listFiles().orEmpty().mapNotNull { file ->
                if (!file.isFile) return@mapNotNull null
                // Downloads reserve their final name before streaming; a missing sidecar means not indexed yet.
                val metadata = metadataFor(file) ?: return@mapNotNull null
                val mimeType = runCatching { metadata.readText(Charsets.UTF_8).trim() }.getOrNull()
                    ?: return@mapNotNull null
                if (MediaKind.fromMimeType(mimeType) != kind) return@mapNotNull null
                StoredMedia(
                    id = "${kind.folder}/${file.name}",
                    name = file.name,
                    mimeType = mimeType,
                    kind = kind,
                    sizeBytes = file.length(),
                    modifiedAt = file.lastModified(),
                )
            }
        }
        .sortedByDescending(StoredMedia::modifiedAt)

    fun resolve(root: File, id: String): File? {
        val separator = id.indexOf('/')
        if (separator <= 0 || separator != id.lastIndexOf('/')) return null
        val kind = MediaKind.fromFolder(id.substring(0, separator)) ?: return null
        val name = id.substring(separator + 1)
        if (name.isBlank() || name == "." || name == "..") return null
        val directory = File(root, kind.folder).canonicalFile
        val file = File(directory, name).canonicalFile
        if (file.parentFile != directory || !file.isFile || metadataFor(file) == null) return null
        return file
    }

    fun delete(root: File, id: String): Boolean {
        val file = resolve(root, id) ?: return false
        val deleted = file.delete()
        metadataFor(file)?.delete()
        return deleted
    }

    private fun metadataFor(file: File): File? {
        val current = File(File(file.parentFile, METADATA_DIRECTORY), "${file.name}.mime")
        if (current.isFile) return current
        val legacy = File(file.path + ".mime")
        return legacy.takeIf { it.isFile }
    }
}

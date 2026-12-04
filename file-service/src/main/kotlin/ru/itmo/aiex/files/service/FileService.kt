package ru.itmo.aiex.files.service

import ru.itmo.aiex.files.entity.StoredFile
import java.io.InputStream
import java.time.Instant
import java.util.UUID

class FileService(private val storage: FileStorage) {
    fun upload(ownerId: UUID, name: String, size: Long, content: InputStream): StoredFile {
        if (size !in 1..MAX_SIZE) throw InvalidFileException()
        val safeName = name.substringAfterLast('/').substringAfterLast('\\').filter { !it.isISOControl() }.take(MAX_NAME_LENGTH).ifBlank { "file" }
        val file = StoredFile(UUID.randomUUID(), ownerId, safeName, size, Instant.now())
        storage.save(file, content)
        return file
    }

    fun metadata(ownerId: UUID, id: UUID): StoredFile = storage.find(id)?.takeIf { it.ownerId == ownerId } ?: throw FileMissingException()

    fun download(ownerId: UUID, id: UUID): Pair<StoredFile, InputStream> {
        val file = metadata(ownerId, id)
        return file to storage.open(id)
    }

    companion object {
        private const val MAX_NAME_LENGTH = 200
        const val MAX_SIZE = 10L * 1024 * 1024
    }
}

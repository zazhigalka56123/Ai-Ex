package ru.itmo.aiex.files.dto

import ru.itmo.aiex.files.entity.StoredFile
import java.time.Instant
import java.util.UUID

data class FileResponse(val id: UUID, val ownerId: UUID, val name: String, val size: Long, val createdAt: Instant)

fun StoredFile.toResponse(): FileResponse = FileResponse(id, ownerId, name, size, createdAt)

package ru.itmo.aiex.files.entity

import java.time.Instant
import java.util.UUID

data class StoredFile(val id: UUID, val ownerId: UUID, val name: String, val size: Long, val createdAt: Instant)

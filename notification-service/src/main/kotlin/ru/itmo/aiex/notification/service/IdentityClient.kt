package ru.itmo.aiex.notification.service

import ru.itmo.aiex.iam.dto.UserView
import java.util.UUID

interface IdentityClient {
    fun findActive(id: UUID, traceId: String): UserView?
}

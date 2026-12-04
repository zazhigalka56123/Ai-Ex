package ru.itmo.aiex.notification.repository

import reactor.core.publisher.Flux
import reactor.core.publisher.Mono
import ru.itmo.aiex.notification.entity.Notification
import ru.itmo.aiex.notification.service.NotificationCommand
import java.util.UUID

interface NotificationStore {
    fun deliver(id: UUID, command: NotificationCommand): Mono<UUID>
    fun findPage(recipientId: UUID, size: Int, offset: Long, ascending: Boolean): Flux<Notification>
    fun countByRecipient(recipientId: UUID): Mono<Long>
    fun count(): Mono<Long>
}

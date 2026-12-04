package ru.itmo.aiex.notification.service

import org.springframework.stereotype.Service
import reactor.core.publisher.Flux
import reactor.core.publisher.Mono
import ru.itmo.aiex.notification.entity.Notification
import ru.itmo.aiex.notification.repository.NotificationStore
import java.util.UUID

@Service
class NotificationService(private val notifications: NotificationStore) {
    fun deliver(id: UUID, command: NotificationCommand): Mono<UUID> = notifications.deliver(id, command)

    fun findNotifications(recipientId: UUID, size: Int, offset: Long, ascending: Boolean): Flux<Notification> =
        notifications.findPage(recipientId, size, offset, ascending)

    fun countNotifications(recipientId: UUID): Mono<Long> = notifications.countByRecipient(recipientId)

    fun collectMetrics(): Mono<Map<String, Long>> = notifications.count().map { mapOf("notifications.sent" to it) }
}

package ru.itmo.aiex.notification.repository

import org.slf4j.LoggerFactory
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.stereotype.Repository
import reactor.core.publisher.Flux
import reactor.core.publisher.Mono
import ru.itmo.aiex.notification.entity.Notification
import ru.itmo.aiex.notification.service.NotificationCommand
import tools.jackson.databind.json.JsonMapper
import java.util.UUID

@Repository
class NotificationStoreAdapter(
    private val database: DatabaseClient,
    private val notifications: NotificationRepository,
    private val json: JsonMapper,
) : NotificationStore {
    private val log = LoggerFactory.getLogger(javaClass)

    override fun deliver(id: UUID, command: NotificationCommand): Mono<UUID> = database.sql(
        """
        INSERT INTO notifications (id, recipient_id, type, payload, created_at)
        VALUES (:id, :recipient, :type, :payload, now())
        ON CONFLICT (id) DO NOTHING
        """.trimIndent(),
    ).bind("id", id)
        .bind("recipient", command.recipientId)
        .bind("type", command.type.name)
        .bind("payload", json.writeValueAsString(command.payload))
        .fetch().rowsUpdated()
        .doOnNext { inserted -> if (inserted > 0) log.info("Notification {} delivered to {}", id, command.recipientId) }
        .thenReturn(id)

    override fun findPage(recipientId: UUID, size: Int, offset: Long, ascending: Boolean): Flux<Notification> = if (ascending) {
        notifications.findPageAscending(recipientId, size, offset)
    } else {
        notifications.findPageDescending(recipientId, size, offset)
    }

    override fun countByRecipient(recipientId: UUID): Mono<Long> = notifications.countByRecipient(recipientId)

    override fun count(): Mono<Long> = notifications.count()
}

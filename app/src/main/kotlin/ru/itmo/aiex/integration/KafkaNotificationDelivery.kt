package ru.itmo.aiex.integration

import org.springframework.kafka.core.KafkaTemplate
import org.springframework.stereotype.Component
import ru.itmo.aiex.notification.entity.NotificationType
import ru.itmo.aiex.notification.service.NotificationCommand
import ru.itmo.aiex.notification.service.NotificationDelivery
import ru.itmo.aiex.notification.service.NotificationEvent
import ru.itmo.aiex.notification.service.NotificationTopics
import tools.jackson.databind.json.JsonMapper
import java.util.UUID
import java.util.concurrent.TimeUnit

@Component
class KafkaNotificationDelivery(private val kafka: KafkaTemplate<String, String>, private val json: JsonMapper) : NotificationDelivery {
    override fun deliver(id: UUID, command: NotificationCommand) {
        val topic = when (command.type) {
            NotificationType.CONSULTATION_REQUESTED, NotificationType.CONSULTATION_STATUS_CHANGED -> NotificationTopics.CONSULTATIONS
            NotificationType.FLAG_RESOLVED -> NotificationTopics.MODERATION
            else -> NotificationTopics.LIFECYCLE
        }
        kafka.send(topic, command.recipientId.toString(), json.writeValueAsString(NotificationEvent(id, command)))
            .get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    }

    private companion object {
        const val SEND_TIMEOUT_SECONDS = 15L
    }
}

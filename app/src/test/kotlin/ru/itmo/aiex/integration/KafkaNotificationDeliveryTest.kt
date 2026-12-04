package ru.itmo.aiex.integration

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.kafka.support.SendResult
import ru.itmo.aiex.notification.entity.NotificationType
import ru.itmo.aiex.notification.service.NotificationCommand
import ru.itmo.aiex.notification.service.NotificationEvent
import ru.itmo.aiex.notification.service.NotificationTopics
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.kotlinModule
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException

class KafkaNotificationDeliveryTest {
    private val kafka = mockk<KafkaTemplate<String, String>>()
    private val json = JsonMapper.builder().addModule(kotlinModule()).build()
    private val delivery = KafkaNotificationDelivery(kafka, json)

    @Test
    fun `каждая группа уведомлений отправляется в свой топик с исходным id`() {
        every { kafka.send(any<String>(), any<String>(), any<String>()) } returns
            CompletableFuture.completedFuture(mockk<SendResult<String, String>>())
        val recipient = UUID.randomUUID()
        for (type in NotificationType.entries) {
            val id = UUID.randomUUID()
            val command = NotificationCommand(recipient, type, emptyMap())
            val topic = when (type) {
                NotificationType.CONSULTATION_REQUESTED, NotificationType.CONSULTATION_STATUS_CHANGED -> NotificationTopics.CONSULTATIONS
                NotificationType.FLAG_RESOLVED -> NotificationTopics.MODERATION
                else -> NotificationTopics.LIFECYCLE
            }
            delivery.deliver(id, command)
            verify { kafka.send(topic, recipient.toString(), json.writeValueAsString(NotificationEvent(id, command))) }
        }
    }

    @Test
    fun `ошибка подтверждения отправки не скрывается от outbox`() {
        every { kafka.send(any<String>(), any<String>(), any<String>()) } returns CompletableFuture.failedFuture(IllegalStateException("offline"))
        assertThatThrownBy { delivery.deliver(UUID.randomUUID(), NotificationCommand(UUID.randomUUID(), NotificationType.PERSONA_READY, emptyMap())) }
            .isInstanceOf(ExecutionException::class.java)
    }
}

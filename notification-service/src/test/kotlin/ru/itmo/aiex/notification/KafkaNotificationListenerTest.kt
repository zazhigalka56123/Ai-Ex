package ru.itmo.aiex.notification

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import reactor.core.publisher.Mono
import ru.itmo.aiex.notification.entity.NotificationType
import ru.itmo.aiex.notification.integration.KafkaNotificationListener
import ru.itmo.aiex.notification.service.NotificationCommand
import ru.itmo.aiex.notification.service.NotificationEvent
import ru.itmo.aiex.notification.service.NotificationService
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.kotlinModule
import java.util.UUID

class KafkaNotificationListenerTest {
    private val service = mockk<NotificationService>()
    private val json = JsonMapper.builder().addModule(kotlinModule()).build()
    private val listener = KafkaNotificationListener(service, json)
    private val event = NotificationEvent(UUID.randomUUID(), NotificationCommand(UUID.randomUUID(), NotificationType.PERSONA_READY, emptyMap()))

    @Test
    fun `ошибка сохранения возвращается контейнеру для повторной доставки`() {
        every { service.deliver(event.id, event.command) } returns Mono.error(IllegalStateException("database offline"))
        assertThatThrownBy { listener.receive(json.writeValueAsString(event)) }.isInstanceOf(IllegalStateException::class.java)
        every { service.deliver(event.id, event.command) } returns Mono.just(event.id)
        listener.receive(json.writeValueAsString(event))
        verify(exactly = 2) { service.deliver(event.id, event.command) }
    }

    @Test
    fun `неизвестная версия не доставляется`() {
        assertThatThrownBy { listener.receive(json.writeValueAsString(event.copy(version = 2))) }.isInstanceOf(IllegalArgumentException::class.java)
        verify(exactly = 0) { service.deliver(any(), any()) }
    }
}

package ru.itmo.aiex.notification.integration

import org.apache.kafka.common.TopicPartition
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer
import org.springframework.kafka.listener.DefaultErrorHandler
import org.springframework.stereotype.Component
import org.springframework.util.backoff.FixedBackOff
import ru.itmo.aiex.notification.service.NotificationEvent
import ru.itmo.aiex.notification.service.NotificationService
import ru.itmo.aiex.notification.service.NotificationTopics
import tools.jackson.databind.json.JsonMapper
import java.time.Duration

@Component
class KafkaNotificationListener(private val service: NotificationService, private val json: JsonMapper) {
    @KafkaListener(topics = [NotificationTopics.LIFECYCLE, NotificationTopics.CONSULTATIONS, NotificationTopics.MODERATION])
    fun receive(payload: String) {
        val event = json.readValue(payload, NotificationEvent::class.java)
        require(event.version == 1) { "Unsupported notification event version" }
        service.deliver(event.id, event.command).block(Duration.ofSeconds(DELIVERY_TIMEOUT_SECONDS))
    }

    private companion object {
        const val DELIVERY_TIMEOUT_SECONDS = 10L
    }
}

@Configuration(proxyBeanMethods = false)
class KafkaNotificationConfiguration {
    @Bean
    fun notificationErrorHandler(kafka: KafkaTemplate<String, String>): DefaultErrorHandler {
        val recoverer = DeadLetterPublishingRecoverer(kafka) { record, _ -> TopicPartition(record.topic() + ".DLT", record.partition()) }
        recoverer.setFailIfSendResultIsError(true)
        return DefaultErrorHandler(recoverer, FixedBackOff(RETRY_DELAY_MS, RETRY_COUNT))
    }

    private companion object {
        const val RETRY_DELAY_MS = 2000L
        const val RETRY_COUNT = 4L
    }
}

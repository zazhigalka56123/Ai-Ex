package ru.itmo.aiex.notification.service

import java.util.UUID

fun interface NotificationDelivery {
    fun deliver(id: UUID, command: NotificationCommand)
}

data class NotificationEvent(val id: UUID, val command: NotificationCommand, val version: Int = 1)

object NotificationTopics {
    const val LIFECYCLE = "aiex.notifications.lifecycle.v1"
    const val CONSULTATIONS = "aiex.notifications.consultations.v1"
    const val MODERATION = "aiex.notifications.moderation.v1"
}

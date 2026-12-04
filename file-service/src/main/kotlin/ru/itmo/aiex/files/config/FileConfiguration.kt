package ru.itmo.aiex.files.config

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import ru.itmo.aiex.files.service.FileService
import ru.itmo.aiex.files.service.FileStorage

@Configuration(proxyBeanMethods = false)
class FileConfiguration {
    @Bean
    fun fileService(storage: FileStorage): FileService = FileService(storage)
}

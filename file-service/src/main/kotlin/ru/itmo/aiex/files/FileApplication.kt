package ru.itmo.aiex.files

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.context.annotation.Import
import ru.itmo.aiex.common.web.SecurityConfiguration
import ru.itmo.aiex.common.web.TraceIdFilter

@SpringBootApplication
@Import(SecurityConfiguration::class, TraceIdFilter::class)
class FileApplication

@Suppress("SpreadOperator")
fun main(args: Array<String>) {
    runApplication<FileApplication>(*args)
}

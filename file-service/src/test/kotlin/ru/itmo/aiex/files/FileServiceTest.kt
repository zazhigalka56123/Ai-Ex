package ru.itmo.aiex.files

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import ru.itmo.aiex.files.repository.LocalFileStorage
import ru.itmo.aiex.files.service.FileMissingException
import ru.itmo.aiex.files.service.FileService
import ru.itmo.aiex.files.service.InvalidFileException
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.kotlinModule
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID

class FileServiceTest {
    @TempDir lateinit var directory: Path

    private fun service() = FileService(LocalFileStorage(directory.toString(), JsonMapper.builder().addModule(kotlinModule()).build()))

    @Test
    fun `файл переживает создание нового адаптера и доступен только владельцу`() {
        val owner = UUID.randomUUID()
        val content = "Привет".toByteArray()
        val file = service().upload(owner, "../../hello.txt", content.size.toLong(), content.inputStream())
        assertThat(file.name).isEqualTo("hello.txt")
        val (metadata, stream) = service().download(owner, file.id)
        assertThat(metadata).isEqualTo(file)
        stream.use { assertThat(it.readAllBytes()).isEqualTo(content) }
        assertThatThrownBy { service().download(UUID.randomUUID(), file.id) }.isInstanceOf(FileMissingException::class.java)
    }

    @Test
    fun `некорректный размер не оставляет частичный файл`() {
        assertThatThrownBy { service().upload(UUID.randomUUID(), "test", 1, byteArrayOf(1, 2).inputStream()) }
            .isInstanceOf(InvalidFileException::class.java)
        Files.list(directory).use { assertThat(it.count()).isZero() }
        assertThatThrownBy { service().upload(UUID.randomUUID(), "test", FileService.MAX_SIZE + 1, byteArrayOf().inputStream()) }
            .isInstanceOf(InvalidFileException::class.java)
        assertThatThrownBy { service().upload(UUID.randomUUID(), "test", 0, byteArrayOf().inputStream()) }
            .isInstanceOf(InvalidFileException::class.java)
    }
}

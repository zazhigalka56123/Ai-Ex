package ru.itmo.aiex.files.repository

import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import ru.itmo.aiex.files.entity.StoredFile
import ru.itmo.aiex.files.service.FileStorage
import ru.itmo.aiex.files.service.InvalidFileException
import tools.jackson.databind.json.JsonMapper
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.UUID

@Component
class LocalFileStorage(@Value("\${ai-ex.files.directory:./data/files}") directory: String, private val json: JsonMapper) : FileStorage {
    private val root = Files.createDirectories(Path.of(directory).toAbsolutePath().normalize())

    override fun save(file: StoredFile, content: InputStream) {
        val temporary = Files.createTempDirectory(root, ".upload-")
        try {
            Files.newOutputStream(temporary.resolve("content")).use { output ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var total = 0L
                while (true) {
                    val count = content.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > file.size) throw InvalidFileException()
                    output.write(buffer, 0, count)
                }
                if (total != file.size) throw InvalidFileException()
            }
            Files.writeString(temporary.resolve("metadata.json"), json.writeValueAsString(file))
            Files.move(temporary, root.resolve(file.id.toString()), StandardCopyOption.ATOMIC_MOVE)
        } finally {
            Files.deleteIfExists(temporary.resolve("content"))
            Files.deleteIfExists(temporary.resolve("metadata.json"))
            Files.deleteIfExists(temporary)
        }
    }

    override fun find(id: UUID): StoredFile? {
        val metadata = root.resolve(id.toString()).resolve("metadata.json")
        return if (Files.exists(metadata)) json.readValue(Files.readString(metadata), StoredFile::class.java) else null
    }

    override fun open(id: UUID): InputStream = Files.newInputStream(root.resolve(id.toString()).resolve("content"))
}

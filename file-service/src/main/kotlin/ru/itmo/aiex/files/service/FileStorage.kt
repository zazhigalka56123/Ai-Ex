package ru.itmo.aiex.files.service

import ru.itmo.aiex.files.entity.StoredFile
import java.io.InputStream
import java.util.UUID

interface FileStorage {
    fun save(file: StoredFile, content: InputStream)
    fun find(id: UUID): StoredFile?
    fun open(id: UUID): InputStream
}

class FileMissingException : RuntimeException("Файл не найден")
class InvalidFileException : RuntimeException("Размер файла должен быть от 1 байта до 10 МиБ")

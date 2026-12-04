package ru.itmo.aiex.files.controller

import jakarta.servlet.http.HttpServletRequest
import org.springframework.core.io.InputStreamResource
import org.springframework.http.ContentDisposition
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatusCode
import org.springframework.http.MediaType
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestPart
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.multipart.MaxUploadSizeExceededException
import org.springframework.web.multipart.MultipartFile
import ru.itmo.aiex.common.error.ErrorCode
import ru.itmo.aiex.common.web.TraceIdFilter
import ru.itmo.aiex.files.dto.FileResponse
import ru.itmo.aiex.files.dto.toResponse
import ru.itmo.aiex.files.service.FileMissingException
import ru.itmo.aiex.files.service.FileService
import ru.itmo.aiex.files.service.InvalidFileException
import java.net.URI
import java.nio.charset.StandardCharsets
import java.util.UUID

@RestController
@RequestMapping("/api/v1/files")
class FileController(private val service: FileService) {
    @PostMapping(consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    fun upload(@AuthenticationPrincipal jwt: Jwt, @RequestPart file: MultipartFile): ResponseEntity<FileResponse> {
        val stored = file.inputStream.use { service.upload(UUID.fromString(jwt.subject), file.originalFilename ?: "file", file.size, it) }
        return ResponseEntity.created(URI.create("/api/v1/files/${stored.id}")).body(stored.toResponse())
    }

    @GetMapping("/{id}/metadata")
    fun metadata(@AuthenticationPrincipal jwt: Jwt, @PathVariable id: UUID): FileResponse =
        service.metadata(UUID.fromString(jwt.subject), id).toResponse()

    @GetMapping("/{id}")
    fun download(@AuthenticationPrincipal jwt: Jwt, @PathVariable id: UUID): ResponseEntity<InputStreamResource> {
        val (file, content) = service.download(UUID.fromString(jwt.subject), id)
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM).contentLength(file.size)
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(file.name, StandardCharsets.UTF_8).build().toString())
            .header("X-Content-Type-Options", "nosniff")
            .body(InputStreamResource(content))
    }
}

@RestControllerAdvice
class FileExceptionHandler {
    @ExceptionHandler(FileMissingException::class)
    fun missing(request: HttpServletRequest): ProblemDetail = problem(ErrorCode.NOT_FOUND, "Файл не найден", request)

    @ExceptionHandler(InvalidFileException::class, MaxUploadSizeExceededException::class)
    fun invalid(request: HttpServletRequest): ProblemDetail =
        problem(ErrorCode.FILE_TOO_LARGE, "Размер файла должен быть от 1 байта до 10 МиБ", request)

    private fun problem(code: ErrorCode, detail: String, request: HttpServletRequest): ProblemDetail =
        ProblemDetail.forStatusAndDetail(HttpStatusCode.valueOf(code.httpStatus), detail).apply {
            type = URI.create("https://ai-ex.itmo.ru/errors/${code.slug}")
            title = code.title
            instance = URI.create(request.requestURI)
            setProperty("code", code.name)
            setProperty("traceId", request.getAttribute(TraceIdFilter.MDC_KEY))
        }
}

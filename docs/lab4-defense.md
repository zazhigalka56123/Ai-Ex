# ЛР4: Kafka, уведомления и файлы

## Запуск

```sh
docker compose up -d --build --wait --wait-timeout 600
```

На машинах с отдельным Compose используйте `docker-compose`. Нужны JDK 21 для локальной сборки и свободное место для образов. Секреты задаются в `.env`, как описано в README.

Для Colima на Mac с 8 ядрами и 8 ГиБ RAM стенд запускался с `colima start --cpu 6 --memory 5` (изменение ресурсов работающей VM требует `colima stop`). При нехватке ресурсов сначала завершите локальную сборку и фоновые индексации IDE. Kafka UI использует образ Kafbat; кластер и топики доступны без запуска бизнес-сервисов: `docker compose up -d kafka-ui`.

- Kafka UI: http://localhost:8090 — кластер `ai-ex`, Brokers, Topics, Consumers, Messages.
- Gateway: http://localhost:8081 (или `GATEWAY_PORT`).
- Swagger: http://localhost:8081/swagger-ui.html, раздел `files`.
- Kafka с хоста: `localhost:19092,localhost:29092,localhost:39092`.

Порты Kafka и UI доступны только на loopback. Это локальный учебный стенд с PLAINTEXT; внешние клиенты используют Gateway с JWT.

## Взаимодействие

```mermaid
flowchart LR
    Core[Core: бизнес-транзакция] --> Outbox[(PostgreSQL: notification_outbox)]
    Outbox --> Producer[Kafka adapter]
    Producer --> Kafka[Kafka: 3 брокера KRaft]
    Kafka --> Consumer[Notifications: Kafka listener]
    Consumer --> Store[(PostgreSQL: история уведомлений)]
    Consumer --> DLT[DLT после повторных ошибок]
    Gateway --> Files[File service]
    Files --> Volume[(file-data)]
    UI[Kafka UI] --> Kafka
```

Существующие доменные события core преобразуются в `NotificationCommand` и записываются в outbox в той же транзакции. Dispatcher вызывает порт `NotificationDelivery`; Kafka-адаптер подтверждает отправку с `acks=all` до удаления outbox-записи. При ошибке запись остаётся и повторяется через 10 секунд. При сбое между отправкой и удалением возможна повторная доставка: Notifications сохраняет запись с исходным UUID и `ON CONFLICT DO NOTHING`.

Listener ждёт завершения записи в PostgreSQL, прежде чем Kafka фиксирует offset. После четырёх повторов с интервалом две секунды сообщение отправляется в соответствующий `.DLT`. Если отправка в DLT не подтверждена, исходное сообщение не считается обработанным. DLT нужно разбирать и повторно отправлять после устранения причины; автоматического бесконечного воспроизведения DLT нет.

Топики (каждый: 3 partition, replication factor 3, min.insync.replicas 2):

| Топик | События |
| --- | --- |
| `aiex.notifications.lifecycle.v1` | Импорт, готовность и архивирование персоны |
| `aiex.notifications.consultations.v1` | Запрос и изменение статуса консультации |
| `aiex.notifications.moderation.v1` | Результат модерации |
| `<topic>.DLT` | Необработанные сообщения соответствующего топика |

Ключ сообщения — UUID получателя. Порядок обеспечивается внутри partition одного топика; глобального порядка между топиками нет. JSON содержит `id`, `version=1`, `command`. Consumer group — `notification-service-v1`. Auto-create отключён, топики создаёт одноразовый `kafka-init`. Данные каждого брокера сохраняются в собственном томе. Три узла одновременно являются брокерами и KRaft-контроллерами, ZooKeeper не нужен. При потере одного узла кластер сохраняет quorum и возможность записи; при потере двух новые события остаются в outbox.

HTTP остаётся для запросов, требующих немедленного ответа: JWT/login, актуальный статус пользователя в IAM, метрики, загрузка и скачивание байтов. Бинарные файлы в Kafka не передаются. Старый HTTP endpoint доставки уведомлений удалён.

## Файловый сервис

`file-service` регистрируется в Eureka, получает настройки от Config Server и доступен через Gateway. Данные и метаданные сохраняются на отдельном томе `file-data`, директория задаётся `FILE_STORAGE_DIRECTORY`.

| Метод | URL | Назначение |
| --- | --- | --- |
| POST | `/api/v1/files` | Multipart поле `file`, ответ 201 и Location |
| GET | `/api/v1/files/{id}` | Скачать собственный файл |
| GET | `/api/v1/files/{id}/metadata` | Метаданные собственного файла |

Все операции требуют пользовательский Bearer JWT. Чужой и отсутствующий файл возвращают 404. UUID генерируется сервером, имя не используется как путь; компоненты пути и управляющие символы удаляются. Размер — от 1 байта до 10 МиБ. Содержимое отдаётся как attachment с `application/octet-stream` и `nosniff`. Данные копируются потоком с проверкой реального размера. Каталог с данными и метаданными публикуется атомарным перемещением; при ошибке незавершённая загрузка удаляется. После аварийного завершения процесса могут остаться скрытые `.upload-*` каталоги, которые не доступны через API.

```sh
# TOKEN — JWT, полученный через POST /api/v1/auth/login
curl -H "Authorization: Bearer $TOKEN" -F 'file=@README.md' http://localhost:8081/api/v1/files
curl -H "Authorization: Bearer $TOKEN" http://localhost:8081/api/v1/files/FILE_UUID/metadata
curl -H "Authorization: Bearer $TOKEN" -o downloaded.md http://localhost:8081/api/v1/files/FILE_UUID
```

## Архитектура и проверки

Сохранён принятый в проекте стиль пакетов `entity`, `service`, `repository`, `controller`, `integration`, `config`. Core и IAM уже используют интерфейсы репозиториев и адаптеры Spring Data. Kafka находится в integration, бизнес-сервисы core продолжают работать через `NotificationPort`. Dispatcher зависит от `NotificationDelivery`, а не KafkaTemplate. Notifications использует порт `NotificationStore`; SQL и сериализация перенесены в адаптер. Ядро файлового сервиса (`entity`, `service`, `FileStorage`) не зависит от Spring, HTTP, Kafka или файловой системы; связывание выполняет конфигурация. Это проверяет ArchUnit. Существующий стиль core/IAM с JPA-аннотациями сущностей и Spring-транзакциями сохранён.

```sh
./gradlew test bootJar ktlintCheck detekt
python3 scripts/smoke-lab4.py
```

Smoke читает локальный `.env` без вывода секретов, проверяет загрузку/скачивание, чужой доступ, доставку уведомлений, три брокера, replication factor и ISR. Для старого расширенного сценария IAM/Circuit Breaker остаётся `scripts/smoke-lab2.py --resilience` (секреты нужно экспортировать в окружение).

Для демонстрации отказоустойчивости остановите один брокер, создайте и архивируйте персону через API, дождитесь уведомления и верните брокер:

```sh
docker compose stop kafka-3
# Создание/архивирование персоны, GET /api/v1/notifications
docker compose start kafka-3
```

В UI видно уменьшение ISR до двух и восстановление до трёх. Остановка Notifications не блокирует core: сообщения остаются в Kafka и обрабатываются после запуска consumer. При остановке двух брокеров запись не подтверждается и outbox удерживает события. Не удаляйте volumes при демонстрации восстановления.

Настройка ошибок потребителя соответствует [Spring Kafka](https://docs.spring.io/spring-kafka/reference/kafka/annotation-error-handling.html); схема KRaft основана на [примере Apache Kafka](https://github.com/apache/kafka/blob/trunk/docker/examples/docker-compose-files/cluster/combined/plaintext/docker-compose.yml).

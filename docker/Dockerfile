FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
COPY . .
RUN ./gradlew --no-daemon --console=plain bootJar -x test

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S ai-ex && adduser -S -G ai-ex ai-ex
RUN mkdir -p /app/data && chown ai-ex:ai-ex /app/data
WORKDIR /app
ARG MODULE=app
COPY --from=build --chown=ai-ex:ai-ex /workspace/${MODULE}/build/libs/service.jar /app/service.jar
USER ai-ex
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar service.jar"]

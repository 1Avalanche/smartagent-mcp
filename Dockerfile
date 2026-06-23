FROM eclipse-temurin:17-jdk-alpine AS builder

WORKDIR /build
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle ./gradle
COPY src ./src

RUN ./gradlew installDist --no-daemon -q

FROM eclipse-temurin:17-jre-alpine

WORKDIR /app
COPY --from=builder /build/build/install/github-mcp-server ./

EXPOSE 8080

ENTRYPOINT ["./bin/github-mcp-server"]

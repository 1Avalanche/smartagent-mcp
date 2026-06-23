# --- build stage ---
FROM gradle:8.13-jdk21 AS builder

WORKDIR /app

COPY . .

RUN gradle installDist --no-daemon

# --- runtime stage ---
FROM eclipse-temurin:21-jre

WORKDIR /app

COPY --from=builder /app/build/install/github-mcp-server /app

ENV MCP_TRANSPORT_MODE=HTTP
ENV MCP_HTTP_PORT=8080

EXPOSE 8080

CMD ["bin/github-mcp-server"]
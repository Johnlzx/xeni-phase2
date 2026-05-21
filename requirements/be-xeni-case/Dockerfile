# syntax=docker/dockerfile:1.4

# Stage 1: Build the application
FROM maven:3.9-amazoncorretto-25 AS builder

ARG GITHUB_USER
ARG GITHUB_TOKEN
# This token is used to force cache invalidation for snapshot dependency updates
# When building with force_snapshot_refresh=true, this will be set to a unique value
# to ensure Maven always checks for the latest snapshot versions
ARG SNAPSHOT_REFRESH_TOKEN=default

WORKDIR /app

# Copy dependency files and source code
# Single-step build is faster than dependency:go-offline + install
# Testing shows: dependency:go-offline (449s) + install (21s) = 470s
# vs direct install with cache mount: 171s (2.7x faster)
COPY pom.xml settings.xml ./
COPY src ./src

# Build the application with cache mount and parallel compilation
# The cache mount persists Maven repository across builds
# -T 1C enables parallel compilation (1 thread per CPU core)
# The echo statement ensures this layer is rebuilt when SNAPSHOT_REFRESH_TOKEN changes
RUN --mount=type=cache,target=/root/.m2,id=maven-repo-cache,sharing=locked \
    echo "Cache buster: SNAPSHOT_REFRESH_TOKEN=${SNAPSHOT_REFRESH_TOKEN}" && \
    mvn clean package -DskipTests -s settings.xml -T 1C

# Stage 2: Extract layers (Spring Boot layered JAR)
FROM eclipse-temurin:25-jre-alpine AS extractor
WORKDIR /app
COPY --from=builder /app/target/*.jar app.jar
RUN java -Djarmode=layertools -jar app.jar extract

# Stage 3: Runtime image (JRE only, not JDK)
FROM eclipse-temurin:25-jre-alpine

# Version injected at build time (e.g., 1.1.0-abc1234-42)
ARG VERSION=0.0.0
ENV VERSION=${VERSION}

LABEL org.opencontainers.image.title="be-xeni-case" \
      org.opencontainers.image.version="${VERSION}" \
      org.opencontainers.image.source="https://github.com/cosxai/be-xeni-case" \
      org.opencontainers.image.vendor="COSX AI"

WORKDIR /app

# Create non-root user for security
RUN addgroup -g 1001 appgroup && \
    adduser -D -u 1001 -G appgroup appuser

# Install fonts for PDF rendering (docx4j/FOP requires fonts)
# Includes Noto Sans CJK for Chinese/Japanese/Korean character support
# Separate RUN commands as per best practice (chaining can cause fc-cache issues)
RUN apk add --no-cache fontconfig ttf-dejavu font-noto font-noto-cjk ttf-liberation

# Build font cache (separate command for reliability)
RUN fc-cache -f

# Set XDG_CACHE_HOME to /tmp for fontconfig cache (fixes "No writable cache directories" error)
# This is the recommended solution for non-root users in containers
# See: https://github.com/asciidoctor/docker-asciidoctor/issues/470
ENV XDG_CACHE_HOME=/tmp

# Copy layers separately (dependencies change less often than application code)
# This enables Docker layer caching - only changed layers are rebuilt
COPY --from=extractor --chown=appuser:appgroup /app/dependencies/ ./
COPY --from=extractor --chown=appuser:appgroup /app/spring-boot-loader/ ./
COPY --from=extractor --chown=appuser:appgroup /app/snapshot-dependencies/ ./
COPY --from=extractor --chown=appuser:appgroup /app/application/ ./

# Switch to non-root user
USER appuser

# Expose application port
EXPOSE 8080

# Configure JVM memory settings via environment variable
# File I/O intensive service (PDF processing, image conversion, document extraction):
# - Larger heap (1.5GB) for processing large documents and images in memory
# - Increased DirectMemory (512MB) for NIO file operations and image buffers
# - G1GC with larger regions for better handling of large objects (images, PDFs)
# - Increased Metaspace for docx4j/Apache POI/PDFBox class loading
ENV JAVA_OPTS="-Xms2000m -Xmx2000m \
    -XX:MaxMetaspaceSize=384m \
    -XX:+UseG1GC \
    -XX:G1HeapRegionSize=4m \
    -XX:MaxGCPauseMillis=200 \
    -XX:MaxDirectMemorySize=512m \
    -XX:+UseStringDeduplication \
    -Djava.awt.headless=true"

# Use exec form to support graceful shutdown
# Using JarLauncher for layered JAR instead of -jar
CMD ["sh", "-c", "exec java $JAVA_OPTS org.springframework.boot.loader.launch.JarLauncher"]
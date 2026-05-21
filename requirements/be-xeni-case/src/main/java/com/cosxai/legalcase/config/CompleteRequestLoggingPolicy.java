package com.cosxai.legalcase.config;

import com.azure.core.http.HttpPipelineCallContext;
import com.azure.core.http.HttpPipelineNextPolicy;
import com.azure.core.http.HttpResponse;
import com.azure.core.http.policy.HttpPipelinePolicy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
public class CompleteRequestLoggingPolicy implements HttpPipelinePolicy {

    /**
     * Pattern to detect base64 data URLs (e.g., data:image/jpeg;base64,...)
     */
    private static final Pattern BASE64_DATA_URL_PATTERN = Pattern
        .compile("(\"data:image/[a-zA-Z]+;base64,)([A-Za-z0-9+/=]{100,})(\")", Pattern.DOTALL);

    /**
     * Pattern to detect base64 strings in JSON fields
     */
    private static final Pattern BASE64_FIELD_PATTERN = Pattern
        .compile("(\"[a-zA-Z_][a-zA-Z0-9_]*\"\\s*:\\s*\")([A-Za-z0-9+/=]{100,})(\")", Pattern.DOTALL);

    /**
     * Whether to log full base64 content (default: false) Set via
     * spring.ai.logging.log-base64-content=true to enable
     */
    private final boolean logBase64Content;

    /**
     * Max length to show for truncated base64 content
     */
    private static final int BASE64_PREVIEW_LENGTH = 50;

    /**
     * Constructor with configurable base64 logging
     */
    public CompleteRequestLoggingPolicy(boolean logBase64Content) {
        this.logBase64Content = logBase64Content;
    }

    /**
     * Default constructor - base64 logging disabled
     */
    public CompleteRequestLoggingPolicy() {
        this(false);
    }

    @Override
    public Mono<HttpResponse> process(HttpPipelineCallContext context, HttpPipelineNextPolicy next) {
        long startTime = System.currentTimeMillis();

        // 构建完整的请求日志
        StringBuilder requestLog = new StringBuilder();
        requestLog
            .append("\n╔═══════════════════════════════════════════════════════════════════════════════════════\n");
        requestLog.append("║ COMPLETE HTTP REQUEST\n");
        requestLog.append("╠═══════════════════════════════════════════════════════════════════════════════════════\n");

        // Request Line
        requestLog.append(String.format("║ %s %s HTTP/1.1\n", context.getHttpRequest().getHttpMethod(),
                context.getHttpRequest().getUrl()));
        requestLog.append("╠═══════════════════════════════════════════════════════════════════════════════════════\n");

        // Headers
        requestLog.append("║ REQUEST HEADERS:\n");
        requestLog.append("╟───────────────────────────────────────────────────────────────────────────────────────\n");
        context.getHttpRequest().getHeaders().forEach(header -> {
            String value = header.getValue();
            // 隐藏敏感信息
            if (header.getName().toLowerCase().contains("key")
                    || header.getName().toLowerCase().contains("authorization")) {
                value = "***REDACTED***";
            }
            requestLog.append(String.format("║ %s: %s\n", header.getName(), value));
        });

        // Body
        requestLog.append("╠═══════════════════════════════════════════════════════════════════════════════════════\n");
        requestLog.append("║ REQUEST BODY:\n");
        requestLog.append("╟───────────────────────────────────────────────────────────────────────────────────────\n");

        AtomicReference<String> bodyContent = new AtomicReference<>("");

        if (context.getHttpRequest().getBody() != null) {
            return context.getHttpRequest().getBody().collect(ByteArrayOutputStream::new, (baos, byteBuffer) -> {
                try {
                    byte[] bytes = new byte[byteBuffer.remaining()];
                    byteBuffer.get(bytes);
                    baos.write(bytes);
                    // 重置 buffer 位置以便后续使用
                    byteBuffer.position(byteBuffer.position() - bytes.length);
                }
                catch (Exception e) {
                    log.error("Error reading request body", e);
                }
            }).flatMap(baos -> {
                String body = baos.toString(StandardCharsets.UTF_8);
                bodyContent.set(body);

                // Sanitize base64 content if logging is disabled
                if (!logBase64Content) {
                    body = sanitizeBase64Content(body);
                }

                // 格式化 JSON
                try {
                    body = formatJson(body);
                }
                catch (Exception e) {
                    // 如果不是 JSON，保持原样
                }

                // 添加缩进
                String[] lines = body.split("\n");
                for (String line : lines) {
                    requestLog.append("║ ").append(line).append("\n");
                }

                requestLog.append(
                        "╚═══════════════════════════════════════════════════════════════════════════════════════\n");
                log.info(requestLog.toString());

                // 继续处理请求
                return next.process();
            }).doOnSuccess(response -> logResponse(response, startTime)).doOnError(error -> logError(error, startTime));
        }
        else {
            requestLog.append("║ (empty body)\n");
            requestLog
                .append("╚═══════════════════════════════════════════════════════════════════════════════════════\n");
            log.info(requestLog.toString());

            return next.process()
                .doOnSuccess(response -> logResponse(response, startTime))
                .doOnError(error -> logError(error, startTime));
        }
    }

    private void logResponse(HttpResponse response, long startTime) {
        long duration = System.currentTimeMillis() - startTime;

        StringBuilder responseLog = new StringBuilder();
        responseLog
            .append("\n╔═══════════════════════════════════════════════════════════════════════════════════════\n");
        responseLog.append("║ HTTP RESPONSE\n");
        responseLog
            .append("╠═══════════════════════════════════════════════════════════════════════════════════════\n");
        responseLog.append(
                String.format("║ Status: %d %s\n", response.getStatusCode(), getStatusText(response.getStatusCode())));
        responseLog.append(String.format("║ Duration: %d ms\n", duration));
        responseLog
            .append("╠═══════════════════════════════════════════════════════════════════════════════════════\n");
        responseLog.append("║ RESPONSE HEADERS:\n");
        responseLog
            .append("╟───────────────────────────────────────────────────────────────────────────────────────\n");

        response.getHeaders()
            .forEach(header -> responseLog.append(String.format("║ %s: %s\n", header.getName(), header.getValue())));

        responseLog
            .append("╚═══════════════════════════════════════════════════════════════════════════════════════\n");
        log.info(responseLog.toString());

        // 记录响应体（如果需要）
        if (log.isTraceEnabled()) {
            response.getBodyAsByteArray().subscribe(bytes -> {
                String body = new String(bytes, StandardCharsets.UTF_8);
                try {
                    body = formatJson(body);
                }
                catch (Exception e) {
                    // 保持原样
                }
                log.trace("Response Body:\n{}", body);
            });
        }
    }

    private void logError(Throwable error, long startTime) {
        long duration = System.currentTimeMillis() - startTime;

        StringBuilder errorLog = new StringBuilder();
        errorLog.append("\n╔═══════════════════════════════════════════════════════════════════════════════════════\n");
        errorLog.append("║ REQUEST FAILED\n");
        errorLog.append("╠═══════════════════════════════════════════════════════════════════════════════════════\n");
        errorLog.append(String.format("║ Duration: %d ms\n", duration));
        errorLog.append(String.format("║ Error: %s\n", error.getMessage()));
        errorLog.append("╚═══════════════════════════════════════════════════════════════════════════════════════\n");
        log.error(errorLog.toString(), error);
    }

    private String formatJson(String json) {
        try {
            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            Object obj = mapper.readValue(json, Object.class);
            return mapper.writerWithDefaultPrettyPrinter().writeValueAsString(obj);
        }
        catch (Exception e) {
            return json;
        }
    }

    private String getStatusText(int statusCode) {
        switch (statusCode) {
            case 200:
                return "OK";
            case 201:
                return "Created";
            case 400:
                return "Bad Request";
            case 401:
                return "Unauthorized";
            case 403:
                return "Forbidden";
            case 404:
                return "Not Found";
            case 429:
                return "Too Many Requests";
            case 500:
                return "Internal Server Error";
            case 502:
                return "Bad Gateway";
            case 503:
                return "Service Unavailable";
            default:
                return "";
        }
    }

    /**
     * Sanitize base64 content in request body for logging Replaces long base64 strings
     * with truncated preview to reduce log size
     */
    private String sanitizeBase64Content(String body) {
        if (body == null || body.isEmpty()) {
            return body;
        }

        String sanitized = body;

        // Replace base64 data URLs (e.g., data:image/jpeg;base64,...)
        Matcher dataUrlMatcher = BASE64_DATA_URL_PATTERN.matcher(sanitized);
        sanitized = dataUrlMatcher.replaceAll(match -> {
            String prefix = match.group(1); // "data:image/jpeg;base64,"
            String base64Data = match.group(2); // The actual base64 string
            String suffix = match.group(3); // Closing quote

            String preview = base64Data.length() > BASE64_PREVIEW_LENGTH
                    ? base64Data.substring(0, BASE64_PREVIEW_LENGTH) + "..." : base64Data;

            return prefix + preview + " <base64 data: " + base64Data.length() + " chars>" + suffix;
        });

        // Replace base64 field values (e.g., "fieldName": "base64string...")
        Matcher fieldMatcher = BASE64_FIELD_PATTERN.matcher(sanitized);
        sanitized = fieldMatcher.replaceAll(match -> {
            String prefix = match.group(1); // "fieldName": "
            String base64Data = match.group(2); // The actual base64 string
            String suffix = match.group(3); // Closing quote

            String preview = base64Data.length() > BASE64_PREVIEW_LENGTH
                    ? base64Data.substring(0, BASE64_PREVIEW_LENGTH) + "..." : base64Data;

            return prefix + preview + " <base64 data: " + base64Data.length() + " chars>" + suffix;
        });

        return sanitized;
    }

}

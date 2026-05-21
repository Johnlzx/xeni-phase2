package com.cosxai.legalcase.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Filter to add necessary HTTP headers for SSE (Server-Sent Events) endpoints.
 *
 * <p>
 * SSE streams require specific headers to work correctly through proxies:
 * <ul>
 * <li>{@code Cache-Control: no-cache} - Prevents caching of the event stream</li>
 * <li>{@code X-Accel-Buffering: no} - Disables Nginx buffering for real-time
 * streaming</li>
 * <li>{@code Connection: keep-alive} - Ensures persistent connection</li>
 * </ul>
 *
 * <p>
 * This filter applies to paths ending with {@code /stream} or {@code /stream/**}.
 *
 * @author COSX AI Team
 * @since 2.2.0
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SseResponseHeaderFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String path = request.getRequestURI();
        String accept = request.getHeader(HttpHeaders.ACCEPT);

        // Check if this is an SSE request (by path pattern or Accept header)
        boolean isSseRequest = isSsePath(path) || isAcceptingEventStream(accept);

        if (isSseRequest) {
            // Set headers before the response is committed
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-cache, no-store, must-revalidate");
            response.setHeader(HttpHeaders.PRAGMA, "no-cache");
            response.setHeader(HttpHeaders.EXPIRES, "0");
            // Nginx: disable buffering for real-time streaming
            response.setHeader("X-Accel-Buffering", "no");
            // Keep connection alive for SSE
            response.setHeader(HttpHeaders.CONNECTION, "keep-alive");
        }

        filterChain.doFilter(request, response);
    }

    /**
     * Check if the path is an SSE streaming endpoint.
     */
    private boolean isSsePath(String path) {
        if (path == null) {
            return false;
        }
        // Match paths like /cases/{id}/activities/stream,
        // /cases/{id}/conversation/messages/stream
        return path.endsWith("/stream") || path.contains("/stream/");
    }

    /**
     * Check if the Accept header indicates SSE request.
     */
    private boolean isAcceptingEventStream(String accept) {
        return accept != null && accept.contains(MediaType.TEXT_EVENT_STREAM_VALUE);
    }

}

package com.izanami.management_cart_service.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Request-scoped logging / correlation filter.
 *
 * <p>Runs once per HTTP request and is responsible for:
 * <ul>
 *   <li>Assigning (or propagating) a <b>traceId</b> — if the caller sent an
 *       {@code X-Trace-Id} header it is reused, otherwise a new UUID is generated;</li>
 *   <li>Populating the SLF4J {@link MDC} with {@code traceId}, {@code method} and
 *       {@code path}, so every log line emitted during the request carries this
 *       context automatically (see the logging pattern in {@code application.yaml});</li>
 *   <li>Emitting a single <b>request-in</b> and <b>request-out</b> log entry with the
 *       status code and duration in milliseconds;</li>
 *   <li>Echoing the {@code X-Trace-Id} back to the client on the response headers
 *       so the caller can correlate its side too.</li>
 * </ul>
 *
 * <p>This gives operators end-to-end traceability: a single {@code traceId} can be
 * grepped across all log entries produced while handling one HTTP call.
 */
@Slf4j
@Component
public class RequestLoggingFilter extends OncePerRequestFilter implements Ordered {

    /** HTTP header used to propagate a trace id across service boundaries. */
    public static final String TRACE_ID_HEADER = "X-Trace-Id";

    /** MDC key for the trace id. Keep in sync with {@code logging.pattern.console}. */
    public static final String MDC_TRACE_ID = "traceId";

    /** MDC key for the HTTP method. */
    public static final String MDC_METHOD = "method";

    /** MDC key for the request path. */
    public static final String MDC_PATH = "path";

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String traceId = resolveTraceId(request);
        long start = System.currentTimeMillis();

        MDC.put(MDC_TRACE_ID, traceId);
        MDC.put(MDC_METHOD, request.getMethod());
        MDC.put(MDC_PATH, request.getRequestURI());
        response.setHeader(TRACE_ID_HEADER, traceId);

        try {
            log.info("request-in method={} path={} query={}",
                    request.getMethod(),
                    request.getRequestURI(),
                    request.getQueryString() == null ? "" : request.getQueryString());
            filterChain.doFilter(request, response);
        } finally {
            long durationMs = System.currentTimeMillis() - start;
            log.info("request-out method={} path={} status={} durationMs={}",
                    request.getMethod(),
                    request.getRequestURI(),
                    response.getStatus(),
                    durationMs);
            MDC.clear();
        }
    }

    /**
     * Returns the incoming {@code X-Trace-Id} header if present and non-blank,
     * otherwise generates a fresh UUID-based trace id.
     */
    private String resolveTraceId(HttpServletRequest request) {
        String incoming = request.getHeader(TRACE_ID_HEADER);
        if (incoming != null && !incoming.isBlank()) {
            return incoming;
        }
        return UUID.randomUUID().toString();
    }

    @Override
    public int getOrder() {
        // Run before Spring Security / other filters so MDC is populated as early as possible.
        return Ordered.HIGHEST_PRECEDENCE;
    }
}

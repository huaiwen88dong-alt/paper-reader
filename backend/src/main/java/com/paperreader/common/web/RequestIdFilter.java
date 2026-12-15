package com.paperreader.common.web;
import java.io.IOException;
import java.util.UUID;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter extends OncePerRequestFilter {
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(RequestIdFilter.class);
    public static final String ATTRIBUTE = "requestId";
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String id = UUID.randomUUID().toString();
        request.setAttribute(ATTRIBUTE, id);
        response.setHeader("X-Request-Id", id);
        long started = System.nanoTime();
        String errorType = "none";
        try {
            chain.doFilter(request, response);
        } catch (IOException | ServletException | RuntimeException ex) {
            errorType = ex.getClass().getSimpleName();
            throw ex;
        } finally {
            // 记录路由模板而非原始 URL，避免参数或未知路径中的私人内容进入日志。
            Object route = request.getAttribute(org.springframework.web.servlet.HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
            long elapsedMs = java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
            log.info("requestId={} method={} route={} status={} elapsedMs={} errorType={}",
                    id, request.getMethod(), route == null ? "unmatched" : route,
                    "none".equals(errorType) ? response.getStatus() : 500, elapsedMs, errorType);
        }
    }
}

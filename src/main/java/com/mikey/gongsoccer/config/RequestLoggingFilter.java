package com.mikey.gongsoccer.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Writes one INFO line per request once the response is done: method, path, status and time taken.
 * Logs the path only, never the query string, headers, cookies or bodies.
 * Skips CORS preflight (OPTIONS) and static avatar files (/uploads/**).
 * Registered ahead of Spring Security in {@link RequestLoggingConfig}, so refused requests are logged too.
 */
public class RequestLoggingFilter extends OncePerRequestFilter {
    public static final String LOGGER_NAME = "gongsoccer.requests";

    private static final Logger log = LoggerFactory.getLogger(LOGGER_NAME);

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return "OPTIONS".equalsIgnoreCase(request.getMethod())
                || pathOf(request).startsWith("/uploads/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long start = System.nanoTime();
        boolean failed = true;
        try {
            chain.doFilter(request, response);
            failed = false;
        } finally {
            if (log.isInfoEnabled()) {
                int status = response.getStatus();
                // An exception that escapes the chain ends as a 500 unless something already set an error status
                if (failed && status < 400) {
                    status = HttpServletResponse.SC_INTERNAL_SERVER_ERROR;
                }
                long millis = (System.nanoTime() - start) / 1_000_000;
                log.info(String.format("%-6s %-40s %3d %5d ms", request.getMethod(), pathOf(request), status, millis));
            }
        }
    }

    // The path without the query string or the context path
    private static String pathOf(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
            uri = uri.substring(contextPath.length());
        }
        return uri.isEmpty() ? "/" : uri;
    }
}

package com.trippulse.gateway.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

@Component
public class CorrelationIdFilter extends OncePerRequestFilter {

    public static final String HEADER_NAME = "X-Correlation-ID";
    public static final String MDC_KEY = "correlationId";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String correlationId = request.getHeader(HEADER_NAME);
        if (correlationId == null || correlationId.isBlank()) {
            correlationId = UUID.randomUUID().toString();
        } else {
            correlationId = correlationId.trim();
        }
        MDC.put(MDC_KEY, correlationId);
        request.setAttribute(HEADER_NAME, correlationId);
        response.setHeader(HEADER_NAME, correlationId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_KEY);
        }
    }

    public static String resolve(HttpServletRequest request) {
        String id = MDC.get(MDC_KEY);
        if (id != null && !id.isBlank()) {
            return id;
        }
        Object attr = request.getAttribute(HEADER_NAME);
        if (attr instanceof String s && !s.isBlank()) {
            return s;
        }
        String header = request.getHeader(HEADER_NAME);
        return (header != null && !header.isBlank()) ? header.trim() : UUID.randomUUID().toString();
    }
}

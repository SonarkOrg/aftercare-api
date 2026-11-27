package com.aftercare.aftercareapi.config;

import com.aftercare.aftercareapi.Exceptions.UnhandledErrors;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Safety net around the whole filter chain (registered before Spring Security): an {@code Exception} thrown by a
 * filter, which {@code @RestControllerAdvice} never sees, is logged with the same single value-free line and answered
 * with the standard 500 body. {@code Error}s propagate.
 */
public class UnhandledExceptionFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(UnhandledExceptionFilter.class);
    private final ObjectMapper mapper;

    public UnhandledExceptionFilter(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            chain.doFilter(request, response);
        } catch (Exception ex) {
            if (UnhandledErrors.isClientAbort(ex)) {
                log.debug("Client aborted {}", ex.getClass().getName());
                return;
            }
            String ref = UnhandledErrors.logUnhandled(log, ex, request.getMethod(), UnhandledErrors.safePath(request.getRequestURI()));
            if (response.isCommitted()) {
                return;
            }
            response.resetBuffer();
            response.setStatus(500);
            response.setHeader("Cache-Control", "no-store");
            response.setContentType("application/json");
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getOutputStream().write(mapper.writeValueAsBytes(UnhandledErrors.body(ref)));
        }
    }
}

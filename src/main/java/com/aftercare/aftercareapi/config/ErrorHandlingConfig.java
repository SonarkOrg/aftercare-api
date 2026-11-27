package com.aftercare.aftercareapi.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/** Registers {@link UnhandledExceptionFilter} ahead of {@code springSecurityFilterChain}. */
@Configuration
public class ErrorHandlingConfig {

    @Bean
    public FilterRegistrationBean<UnhandledExceptionFilter> unhandledExceptionFilter(ObjectMapper mapper) {
        FilterRegistrationBean<UnhandledExceptionFilter> reg = new FilterRegistrationBean<>(new UnhandledExceptionFilter(mapper));
        reg.setOrder(Ordered.HIGHEST_PRECEDENCE);
        reg.addUrlPatterns("/*");
        return reg;
    }
}

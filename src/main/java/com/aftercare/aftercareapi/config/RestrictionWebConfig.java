package com.aftercare.aftercareapi.config;

import com.aftercare.aftercareapi.config.security.RestrictionInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Registers the art. 7 restriction check (PRIV-A-07) on every staff API route. */
@Configuration
public class RestrictionWebConfig implements WebMvcConfigurer {

    private final RestrictionInterceptor interceptor;

    public RestrictionWebConfig(RestrictionInterceptor interceptor) {
        this.interceptor = interceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(interceptor).addPathPatterns("/api/**").excludePathPatterns("/api/public/**");
    }
}

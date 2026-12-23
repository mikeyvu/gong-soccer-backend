package com.mikey.gongsoccer.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

@Configuration
public class RequestLoggingConfig {
    // Spring Security's filter chain is registered at order -100 (SecurityProperties.DEFAULT_FILTER_ORDER).
    // This runs first, so requests that security refuses with 401 or 403 are logged too.
    public static final int ORDER = Ordered.HIGHEST_PRECEDENCE + 10;

    @Bean
    @ConditionalOnProperty(name = "app.request-logging.enabled", havingValue = "true", matchIfMissing = true)
    public FilterRegistrationBean<RequestLoggingFilter> requestLoggingFilter() {
        FilterRegistrationBean<RequestLoggingFilter> registration = new FilterRegistrationBean<>(new RequestLoggingFilter());
        registration.setName("requestLoggingFilter");
        registration.addUrlPatterns("/*");
        registration.setOrder(ORDER);
        return registration;
    }
}

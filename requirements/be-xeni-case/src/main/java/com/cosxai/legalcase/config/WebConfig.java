package com.cosxai.legalcase.config;

import com.cosxai.core.common.interceptor.ContextsInterceptor;
import com.cosxai.legalcase.interceptor.MemberContextInterceptor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.AsyncSupportConfigurer;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web configuration for static resources and UI routing
 */
@Configuration
@Slf4j
@RequiredArgsConstructor
public class WebConfig implements WebMvcConfigurer {

    private final MemberContextInterceptor memberContextInterceptor;

    private final StreamTimeoutConfig streamTimeoutConfig;

    /**
     * Configure async request timeout for SSE streams. This sets the maximum time a
     * request can stay open for async processing. Note: This must be coordinated with
     * reverse proxy timeouts (Nginx, Cloudflare, etc.)
     */
    @Override
    public void configureAsyncSupport(AsyncSupportConfigurer configurer) {
        // Set async timeout to match stream timeout config (default 15 minutes)
        long timeoutMs = streamTimeoutConfig.getDefaultSeconds() * 1000L;
        configurer.setDefaultTimeout(timeoutMs);
        log.info("Configured async request timeout: {}ms ({}s)", timeoutMs, streamTimeoutConfig.getDefaultSeconds());
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // Add context interceptor first
        registry.addInterceptor(new ContextsInterceptor()).addPathPatterns("/**");

        // Add member context interceptor after basic context is set
        // Exclude static resources and health endpoints
        registry.addInterceptor(memberContextInterceptor)
            .addPathPatterns("/**")
            .excludePathPatterns("/css/**", "/js/**", "/images/**", "/fonts/**", "/health/**", "/actuator/**",
                    "/swagger-ui/**", "/v3/api-docs/**");
    }

    /**
     * Configure static resource handlers Ensures CSS, JS, and other static files are
     * properly served
     */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // Static resources mapping
        registry.addResourceHandler("/css/**").addResourceLocations("classpath:/static/css/").setCachePeriod(3600); // 1
                                                                                                                    // hour
                                                                                                                    // cache

        registry.addResourceHandler("/js/**").addResourceLocations("classpath:/static/js/").setCachePeriod(3600);

        registry.addResourceHandler("/images/**")
            .addResourceLocations("classpath:/static/images/")
            .setCachePeriod(86400); // 24 hours cache for images

        registry.addResourceHandler("/fonts/**").addResourceLocations("classpath:/static/fonts/").setCachePeriod(86400);

        // Fallback for any other static resources
        registry.addResourceHandler("/**").addResourceLocations("classpath:/static/").setCachePeriod(3600);
    }

}
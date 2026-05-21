package com.cosxai.legalcase.config.security;

import com.cosxai.core.common.security.MdcJwtAuthenticationConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.expression.method.DefaultMethodSecurityExpressionHandler;
import org.springframework.security.access.expression.method.MethodSecurityExpressionHandler;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity(prePostEnabled = true, securedEnabled = true)
public class SecurityConfig {

    @Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri}")
    private String jwkSetUri;

    @Value("${AUTH_SERVER}")
    private String issuerUri;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http,
            MdcJwtAuthenticationConverter mdcJwtAuthenticationConverter) throws Exception {
        http.csrf(csrf -> csrf.disable())
            .authorizeHttpRequests(authorize -> authorize
                // Public endpoints
                .requestMatchers("/api/legalcase/v3/api-docs/**", "/api/legalcase/swagger-ui/**", "/webjars/**")
                .permitAll()
                .requestMatchers("/health")
                .permitAll()
                .requestMatchers("/internal/**")
                .permitAll()
                // Admin endpoints - require ADMIN or BIZOPS role
                .requestMatchers("/admin/**", "/api/legalcase/admin/**")
                .hasAnyRole("ADMIN", "BIZOPS")
                // Management pages - require ADMIN role
                .requestMatchers("/ui/**",
                        // Direct access paths
                        "/prompts/**", "/profile-schemas/**",
                        // Gateway proxy paths
                        "/api/legalcase/prompts/**", "/api/legalcase/profile-schemas/**")
                .hasRole("ADMIN")
                // Management related static resources
                // All other requests require USER role
                .anyRequest()
                // .hasRole("USER"))
                .permitAll())
            .exceptionHandling(exceptionHandling -> exceptionHandling
                .authenticationEntryPoint(new ProblemDetailsAuthenticationEntryPoint())
                .accessDeniedHandler(new ProblemDetailsAuthenticationEntryPoint()))
            .oauth2ResourceServer(
                    oauth2 -> oauth2.jwt(jwt -> jwt.jwtAuthenticationConverter(mdcJwtAuthenticationConverter)));

        return http.build();
    }

    @Bean
    public MethodSecurityExpressionHandler methodSecurityExpressionHandler() {
        DefaultMethodSecurityExpressionHandler expressionHandler = new DefaultMethodSecurityExpressionHandler();
        return expressionHandler;
    }

    @Bean
    public JwtDecoder jwtDecoder() {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();

        // Configure validators: timestamp validation and issuer validation
        OAuth2TokenValidator<Jwt> validators = new DelegatingOAuth2TokenValidator<>(new JwtTimestampValidator(),
                new JwtIssuerValidator(issuerUri));

        decoder.setJwtValidator(validators);
        return decoder;
    }

}

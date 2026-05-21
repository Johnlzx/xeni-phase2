package com.cosxai.legalcase.config.jpa;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * JPA configuration for AI repositories that are NOT workspace-scoped. AI provider keys
 * are shared across workspaces (system-level config).
 */
@Configuration
@EnableJpaRepositories(basePackages = "com.cosxai.legalcase.repository.ai")
public class JpaAiRepositoryConfig {

    // Uses default SimpleJpaRepository (no workspace filtering)

}

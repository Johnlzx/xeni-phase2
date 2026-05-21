package com.cosxai.legalcase.config.jpa;

import com.cosxai.legalcase.repository.base.WorkspaceAwareRepositoryImpl;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * JPA configuration for workspace-aware repositories. Configures custom repository base
 * class for automatic workspace filtering.
 */
@Configuration
@EnableJpaRepositories(basePackages = "com.cosxai.legalcase.repository",
        excludeFilters = @ComponentScan.Filter(type = FilterType.REGEX,
                pattern = "com\\.cosxai\\.legalcase\\.repository\\.ai\\..*"),
        repositoryBaseClass = WorkspaceAwareRepositoryImpl.class)
public class JpaWorkspaceConfig {

    // Configuration is handled by annotations

}
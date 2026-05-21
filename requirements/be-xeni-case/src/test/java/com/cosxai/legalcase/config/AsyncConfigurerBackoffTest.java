package com.cosxai.legalcase.config;

import com.cosxai.core.common.config.AsyncAutoConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.task.TaskExecutionAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.scheduling.annotation.AsyncConfigurer;

import static org.assertj.core.api.Assertions.assertThat;

class AsyncConfigurerBackoffTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(TaskExecutionAutoConfiguration.class))
        // Register our AsyncConfigurer as user config so Boot's default AsyncConfigurer
        // backs off.
        .withUserConfiguration(AsyncAutoConfiguration.class);

    @Test
    void context_shouldContainSingleAsyncConfigurer() {
        this.contextRunner.run((context) -> {
            assertThat(context.getBeansOfType(AsyncConfigurer.class)).hasSize(1);
            assertThat(context.containsBean("applicationTaskExecutorAsyncConfigurer")).isFalse();
        });
    }

}

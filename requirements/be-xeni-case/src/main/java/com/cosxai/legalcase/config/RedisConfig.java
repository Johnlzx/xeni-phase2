package com.cosxai.legalcase.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.lettuce.core.ClientOptions;
import io.lettuce.core.SslOptions;
import io.lettuce.core.cluster.ClusterClientOptions;
import io.lettuce.core.cluster.ClusterTopologyRefreshOptions;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisClusterConfiguration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.Collections;

@Slf4j
@Configuration
public class RedisConfig {

    @Value("${spring.data.redis.host:localhost}")
    private String redisHost;

    @Value("${spring.data.redis.port:6379}")
    private int redisPort;

    @Value("${spring.data.redis.password:}")
    private String redisPassword;

    @Value("${spring.data.redis.ssl.enabled:false}")
    private boolean sslEnabled;

    @Value("${spring.data.redis.clusters.enabled:false}")
    private boolean clusterEnabled;

    @Value("${spring.data.redis.clusters.max-redirects:3}")
    private int maxRedirects;

    @Bean
    public LettuceConnectionFactory connectionFactory() {
        if (clusterEnabled) {
            log.info("Configuring Redis in CLUSTER mode at {}:{}", redisHost, redisPort);
            return createClusterConnectionFactory();
        }
        else {
            log.info("Configuring Redis in STANDALONE mode at {}:{}", redisHost, redisPort);
            return createStandaloneConnectionFactory();
        }
    }

    private LettuceConnectionFactory createStandaloneConnectionFactory() {
        RedisStandaloneConfiguration config = new RedisStandaloneConfiguration();
        config.setHostName(redisHost);
        config.setPort(redisPort);

        if (StringUtils.hasText(redisPassword)) {
            config.setPassword(redisPassword);
        }

        LettuceClientConfiguration.LettuceClientConfigurationBuilder clientConfigBuilder = LettuceClientConfiguration
            .builder();

        if (sslEnabled) {
            log.info("Configuring Lettuce with SSL enabled for standalone mode");
            SslOptions sslOptions = SslOptions.builder().jdkSslProvider().build();
            ClientOptions clientOptions = ClientOptions.builder().sslOptions(sslOptions).build();
            clientConfigBuilder.useSsl().and().clientOptions(clientOptions);
        }

        return new LettuceConnectionFactory(config, clientConfigBuilder.build());
    }

    private LettuceConnectionFactory createClusterConnectionFactory() {
        // Use the same host:port for cluster configuration
        String clusterNode = redisHost + ":" + redisPort;
        RedisClusterConfiguration clusterConfig = new RedisClusterConfiguration(Collections.singletonList(clusterNode));
        clusterConfig.setMaxRedirects(maxRedirects);

        if (StringUtils.hasText(redisPassword)) {
            clusterConfig.setPassword(redisPassword);
        }

        // Configure client builder
        LettuceClientConfiguration.LettuceClientConfigurationBuilder clientConfigBuilder = LettuceClientConfiguration
            .builder();

        // Configure cluster-specific options
        ClusterTopologyRefreshOptions topologyRefreshOptions = ClusterTopologyRefreshOptions.builder()
            .enablePeriodicRefresh(Duration.ofMinutes(10))
            .enableAllAdaptiveRefreshTriggers()
            .build();

        ClusterClientOptions.Builder clusterOptionsBuilder = ClusterClientOptions.builder()
            .topologyRefreshOptions(topologyRefreshOptions);

        if (sslEnabled) {
            // Disable endpoint identification for Azure Redis cluster
            // Azure Redis resolves to IPs, but SSL cert only has hostnames
            SslOptions sslOptions = SslOptions.builder().jdkSslProvider().build();

            clusterOptionsBuilder.sslOptions(sslOptions);

            // Enable SSL in client configuration but disable verification
            clientConfigBuilder.useSsl().disablePeerVerification();

            log.info("SSL enabled for cluster mode with peer verification disabled for Azure compatibility");
        }

        clientConfigBuilder.clientOptions(clusterOptionsBuilder.build());

        return new LettuceConnectionFactory(clusterConfig, clientConfigBuilder.build());
    }

    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory connectionFactory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);

        // Create serializer
        ObjectMapper objectMapper = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .activateDefaultTyping(BasicPolymorphicTypeValidator.builder().allowIfSubType(Object.class).build(),
                    ObjectMapper.DefaultTyping.NON_FINAL)
            .build();
        GenericJackson2JsonRedisSerializer serializer = new GenericJackson2JsonRedisSerializer(objectMapper);

        // Set serializers
        template.setKeySerializer(new StringRedisSerializer());
        template.setValueSerializer(serializer);
        template.setHashKeySerializer(new StringRedisSerializer());
        template.setHashValueSerializer(serializer);

        return template;
    }

}

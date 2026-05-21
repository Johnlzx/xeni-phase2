package com.cosxai.legalcase.config;

import lombok.extern.slf4j.Slf4j;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.data.redis.RedisProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.ObjectUtils;

@Configuration
@Slf4j
public class RedissonConfig {

    @Value("${spring.data.redis.clusters.enabled:false}")
    private boolean clusterEnabled;

    @Bean
    public RedissonClient redissonClient(RedisProperties redisProperties) {
        boolean sslEnabled = redisProperties.getSsl().isEnabled();
        String protocol = sslEnabled ? "rediss://" : "redis://";

        Config config = new Config();

        if (clusterEnabled) {
            log.info("Configuring Redisson in CLUSTER mode at {}:{}", redisProperties.getHost(),
                    redisProperties.getPort());
            configureClusterMode(config, redisProperties, protocol);
        }
        else {
            log.info("Configuring Redisson in STANDALONE mode at {}:{}", redisProperties.getHost(),
                    redisProperties.getPort());
            configureStandaloneMode(config, redisProperties, protocol);
        }

        return Redisson.create(config);
    }

    private void configureStandaloneMode(Config config, RedisProperties redisProperties, String protocol) {
        String address = protocol + redisProperties.getHost() + ":" + redisProperties.getPort();
        boolean sslEnabled = redisProperties.getSsl().isEnabled();

        log.debug("Standalone address: {}, SSL enabled: {}", address, sslEnabled);

        config.useSingleServer().setAddress(address).setSslEnableEndpointIdentification(sslEnabled);

        if (!ObjectUtils.isEmpty(redisProperties.getPassword())) {
            config.useSingleServer().setPassword(redisProperties.getPassword());
            log.debug("Redis password configured");
        }
    }

    private void configureClusterMode(Config config, RedisProperties redisProperties, String protocol) {
        boolean sslEnabled = redisProperties.getSsl().isEnabled();

        // Use the same host:port for cluster configuration
        String address = protocol + redisProperties.getHost() + ":" + redisProperties.getPort();

        log.debug("Cluster address: {}, SSL enabled: {}", address, sslEnabled);

        config.useClusterServers()
            .addNodeAddress(address)
            .setSslEnableEndpointIdentification(sslEnabled)
            .setScanInterval(2000); // 2 seconds for cluster topology refresh

        if (!ObjectUtils.isEmpty(redisProperties.getPassword())) {
            config.useClusterServers().setPassword(redisProperties.getPassword());
            log.debug("Redis cluster password configured");
        }

        log.info("Redisson cluster configured at {}, SSL: {}", address, sslEnabled);
    }

}
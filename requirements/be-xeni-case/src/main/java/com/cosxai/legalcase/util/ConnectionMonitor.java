package com.cosxai.legalcase.util;

import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;

/**
 * Monitor database connection pool health and detect potential leaks
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ConnectionMonitor implements HealthIndicator {

    private final DataSource dataSource;

    @Override
    public Health health() {
        try {
            if (dataSource instanceof HikariDataSource hikariDataSource) {
                HikariPoolMXBean poolBean = hikariDataSource.getHikariPoolMXBean();

                int totalConnections = poolBean.getTotalConnections();
                int activeConnections = poolBean.getActiveConnections();
                int idleConnections = poolBean.getIdleConnections();
                int threadsAwaitingConnection = poolBean.getThreadsAwaitingConnection();

                Health.Builder builder = Health.up()
                    .withDetail("total_connections", totalConnections)
                    .withDetail("active_connections", activeConnections)
                    .withDetail("idle_connections", idleConnections)
                    .withDetail("threads_awaiting", threadsAwaitingConnection)
                    .withDetail("pool_name", hikariDataSource.getPoolName());

                // Check for potential issues
                if (threadsAwaitingConnection > 0) {
                    builder.withDetail("warning", "Threads are waiting for connections");
                }

                double utilizationRate = (double) activeConnections / totalConnections;
                if (utilizationRate > 0.8) {
                    builder.withDetail("warning",
                            "High connection utilization: " + String.format("%.2f%%", utilizationRate * 100));
                }

                return builder.build();
            }

            return Health.up().withDetail("type", "Non-HikariCP DataSource").build();
        }
        catch (Exception e) {
            return Health.down().withException(e).build();
        }
    }

    /**
     * Log connection pool status every minute for monitoring
     */
    @Scheduled(fixedRate = 60000) // Every minute
    public void logConnectionStatus() {
        if (dataSource instanceof HikariDataSource hikariDataSource) {
            try {
                HikariPoolMXBean poolBean = hikariDataSource.getHikariPoolMXBean();

                int total = poolBean.getTotalConnections();
                int active = poolBean.getActiveConnections();
                int idle = poolBean.getIdleConnections();
                int waiting = poolBean.getThreadsAwaitingConnection();

                log.debug("Connection Pool Status - Total: {}, Active: {}, Idle: {}, Waiting: {}", total, active, idle,
                        waiting);

                // Alert on potential issues
                if (waiting > 0) {
                    log.warn("⚠️ {} threads are waiting for database connections! Potential connection leak detected.",
                            waiting);
                }

                double utilizationRate = total > 0 ? (double) active / total : 0;
                if (utilizationRate > 0.8) {
                    log.warn("⚠️ High connection utilization: {:.2f}% ({}/{})", utilizationRate * 100, active, total);
                }

            }
            catch (Exception e) {
                log.error("Error monitoring connection pool", e);
            }
        }
    }

}
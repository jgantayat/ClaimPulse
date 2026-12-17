package com.claimpulse.user.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * The single PostgreSQL container for all repository tests.
 *
 * <p>Because it's a Spring bean, its lifecycle follows the test application context:
 * started once when the context is created, stopped when the context is closed at the
 * end of the run. Spring caches the context, so every test class that uses
 * {@link PostgresJpaSlice} shares this one container.
 *
 * <p>proxyBeanMethods = false: no CGLIB subclass for this config; it has one bean
 * and nothing calls postgres() twice.
 */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresContainerConfig {

    /** Same major version as the dev container (Day 1) and, later, prod. */
    static final DockerImageName POSTGRES_IMAGE = DockerImageName.parse("postgres:17-alpine");

    /**
     * @ServiceConnection: Spring Boot asks this container for its JDBC URL, username and
     * password and builds the DataSource from them. They beat anything in spring.datasource.*.
     * Testcontainers 2.x: the class is org.testcontainers.postgresql.PostgreSQLContainer
     * (not generic any more; 1.x had containers.PostgreSQLContainer<?>).
     */
    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer(POSTGRES_IMAGE);
    }
}

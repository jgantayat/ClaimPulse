package com.claimpulse.sandbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import org.junit.jupiter.api.Test;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class TestcontainersSmokeTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(DockerImageName.parse("postgres:17-alpine"));

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:8.8-alpine"))
                                            .withExposedPorts(6379);

    @Test
    void postgresAnswersOnARandomPort() throws Exception {
        // Port 5432 inside the test container is mapped to a random free port on localhost.
        System.out.println("Test Postgres JDBC URL: " + POSTGRES.getJdbcUrl());

        try (Connection connection = DriverManager.getConnection(
                     POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("show server_version")) {

            assertTrue(rs.next(), "query returned no row");
            String version = rs.getString(1);
            assertTrue(version.startsWith("17"), "expected PostgreSQL 17, got " + version);
        }
    }

    @Test
    void redisAnswersPing() throws Exception {
        // execInContainer runs a command INSIDE the container, like `docker exec`.
        ExecResult result = REDIS.execInContainer("redis-cli", "ping");

        assertEquals(0, result.getExitCode(), "redis-cli failed: " + result.getStderr());
        assertEquals("PONG", result.getStdout().strip());
        System.out.println("Test Redis mapped to " + REDIS.getHost() + ":" + REDIS.getMappedPort(6379));
    }
}

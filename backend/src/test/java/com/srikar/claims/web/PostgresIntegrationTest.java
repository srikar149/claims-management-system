package com.srikar.claims.web;

import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDate;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;

/**
 * Runs the real Flyway migrations and a claim workflow against PostgreSQL 16 in Docker (Testcontainers),
 * the same database engine used in production. Skipped automatically when Docker is not available.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class PostgresIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void migrationsAndClaimWorkflowWorkOnPostgres() {
        RestAssured.port = port;

        Integer applied = jdbc.queryForObject(
                "select count(*) from flyway_schema_history where success = true", Integer.class);
        assertThat(applied).isGreaterThanOrEqualTo(1);
        assertThat(jdbc.queryForObject("select version()", String.class)).contains("PostgreSQL");

        String token = given().contentType(ContentType.JSON)
                .body(Map.of("username", "customer1", "password", "Password123!"))
                .post("/api/auth/login").then().statusCode(200).extract().path("accessToken");

        given().auth().oauth2(token).contentType(ContentType.JSON)
                .body(Map.of("policyNumber", "POL-482913", "type", "HOME",
                        "description", "Burst pipe flooded the basement",
                        "amountClaimed", 8400.00, "incidentDate", LocalDate.now().minusDays(1).toString()))
                .post("/api/claims")
                .then().statusCode(201).body("status", equalTo("SUBMITTED"));

        given().auth().oauth2(token).get("/api/claims")
                .then().statusCode(200).body("totalElements", equalTo(1));
    }
}

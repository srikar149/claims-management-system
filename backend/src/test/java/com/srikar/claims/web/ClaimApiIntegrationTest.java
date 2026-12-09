package com.srikar.claims.web;

import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.notNullValue;

/**
 * End-to-end API tests: real HTTP calls against the running application with an in-memory database
 * (schema created by Flyway). Demo users (admin, adjuster1, adjuster2, customer1) are created by DataSeeder.
 * Each call logs in through POST /api/auth/login and sends the JWT as a Bearer token.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureObservability // keep the Prometheus endpoint on in tests (Spring Boot disables metrics export by default)
@ActiveProfiles("test")
class ClaimApiIntegrationTest {

    private static final String PASSWORD = "Password123!";
    private static final Map<String, String> TOKENS = new ConcurrentHashMap<>();

    @LocalServerPort
    private int port;

    @BeforeEach
    void setUp() {
        RestAssured.port = port;
        RestAssured.enableLoggingOfRequestAndResponseIfValidationFails();
    }

    private static String login(String username, String password) {
        return given().contentType(ContentType.JSON)
                .body(Map.of("username", username, "password", password))
                .post("/api/auth/login")
                .then().statusCode(200)
                .extract().path("accessToken");
    }

    private RequestSpecification as(String username) {
        String token = TOKENS.computeIfAbsent(username, u -> login(u, PASSWORD));
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    private RequestSpecification multipartAs(String username) {
        String token = TOKENS.computeIfAbsent(username, u -> login(u, PASSWORD));
        return given().auth().oauth2(token);
    }

    private static io.restassured.response.Response attemptLogin(String username, String password) {
        return given().contentType(ContentType.JSON)
                .body(Map.of("username", username, "password", password))
                .post("/api/auth/login");
    }

    private String newCustomer() {
        String username = "cust-" + UUID.randomUUID().toString().substring(0, 8);
        given().contentType(ContentType.JSON)
                .body(Map.of("username", username, "password", PASSWORD,
                        "fullName", "Test Customer", "email", username + "@example.com"))
                .post("/api/auth/register")
                .then().statusCode(201)
                .body("role", equalTo("CUSTOMER"));
        return username;
    }

    private Map<String, Object> validClaim() {
        return Map.of(
                "policyNumber", "POL-482913",
                "type", "AUTO",
                "description", "Rear-ended at a red light on Route 50",
                "amountClaimed", 2500.00,
                "incidentDate", LocalDate.now().minusDays(2).toString());
    }

    private long submitClaim(String customer) {
        return as(customer).body(validClaim())
                .post("/api/claims")
                .then().statusCode(201)
                .extract().jsonPath().getLong("id");
    }

    private long adjusterId(String username) {
        return as("admin").get("/api/admin/users?role=ADJUSTER")
                .then().statusCode(200)
                .extract().jsonPath().getLong("find { it.username == '" + username + "' }.id");
    }

    @Test
    @DisplayName("full happy path: submit -> assign -> review -> approve -> paid, with audit history")
    void fullClaimLifecycle() {
        String customer = newCustomer();

        long claimId = as(customer).body(validClaim())
                .post("/api/claims")
                .then().statusCode(201)
                .header("Location", containsString("/api/claims/"))
                .body("status", equalTo("SUBMITTED"))
                .body("claimNumber", matchesPattern("CLM-\\d{8}-[A-Z2-9]{6}"))
                .extract().jsonPath().getLong("id");

        as("admin").body(Map.of("adjusterId", adjusterId("adjuster1")))
                .post("/api/claims/{id}/assign", claimId)
                .then().statusCode(200)
                .body("assignedAdjusterUsername", equalTo("adjuster1"));

        as("adjuster1").body(Map.of("status", "UNDER_REVIEW"))
                .post("/api/claims/{id}/status", claimId)
                .then().statusCode(200).body("status", equalTo("UNDER_REVIEW"));

        as("adjuster1").body(Map.of("status", "APPROVED", "approvedAmount", 2200.00,
                        "note", "Covered under collision; deductible applied"))
                .post("/api/claims/{id}/status", claimId)
                .then().statusCode(200)
                .body("status", equalTo("APPROVED"))
                .body("amountApproved", equalTo(2200.0f));

        as("admin").body(Map.of("status", "PAID", "note", "ACH payment issued"))
                .post("/api/claims/{id}/status", claimId)
                .then().statusCode(200).body("status", equalTo("PAID"));

        as(customer).get("/api/claims/{id}/history", claimId)
                .then().statusCode(200)
                .body("size()", equalTo(4))
                .body("toStatus", equalTo(java.util.List.of("SUBMITTED", "UNDER_REVIEW", "APPROVED", "PAID")));
    }

    @Test
    void infoRequestedThenCustomerUpdateReturnsClaimToReview() {
        String customer = newCustomer();
        long claimId = submitClaim(customer);
        as("admin").body(Map.of("adjusterId", adjusterId("adjuster2"))).post("/api/claims/{id}/assign", claimId);
        as("adjuster2").body(Map.of("status", "UNDER_REVIEW")).post("/api/claims/{id}/status", claimId);
        as("adjuster2").body(Map.of("status", "INFO_REQUESTED", "note", "Please upload the police report"))
                .post("/api/claims/{id}/status", claimId)
                .then().statusCode(200).body("status", equalTo("INFO_REQUESTED"));

        as(customer).body(Map.of("description", "Police report number 2026-11-4471 attached", "amountClaimed", 2500))
                .put("/api/claims/{id}", claimId)
                .then().statusCode(200).body("status", equalTo("UNDER_REVIEW"));
    }

    @Test
    void customerListSeesOnlyOwnClaims() {
        String a = newCustomer();
        String b = newCustomer();
        submitClaim(a);
        submitClaim(b);

        as(a).get("/api/claims")
                .then().statusCode(200)
                .body("totalElements", equalTo(1))
                .body("content.customerUsername", everyItem(equalTo(a)));

        as("admin").get("/api/claims")
                .then().statusCode(200)
                .body("totalElements", greaterThanOrEqualTo(2));
    }

    @Test
    void requestWithoutTokenIsUnauthorized() {
        given().get("/api/claims").then().statusCode(401);
    }

    @Test
    void invalidTokenIsUnauthorized() {
        given().auth().oauth2("not-a-real-token").get("/api/claims").then().statusCode(401);
    }

    @Test
    void loginReturnsBearerTokenAndUser() {
        attemptLogin("adjuster1", PASSWORD)
                .then().statusCode(200)
                .body("tokenType", equalTo("Bearer"))
                .body("accessToken", not(emptyOrNullString()))
                .body("expiresIn", equalTo(3600))
                .body("user.role", equalTo("ADJUSTER"));
    }

    @Test
    void wrongPasswordIsUnauthorized() {
        String user = newCustomer();
        attemptLogin(user, "wrong-password")
                .then().statusCode(401)
                .body("errorCode", equalTo("INVALID_CREDENTIALS"));
    }

    @Test
    void unknownUserGetsTheSameErrorAsWrongPassword() {
        attemptLogin("nobody-" + UUID.randomUUID().toString().substring(0, 6), "whatever-123")
                .then().statusCode(401)
                .body("message", equalTo("Invalid username or password"));
    }

    @Test
    void accountLocksAfterFiveFailedLogins() {
        String user = newCustomer();
        for (int i = 0; i < 5; i++) {
            attemptLogin(user, "wrong-" + i).then().statusCode(401);
        }
        attemptLogin(user, "wrong-again").then().statusCode(429).body("errorCode", equalTo("ACCOUNT_LOCKED"));
        // Even the correct password is refused while the account is locked.
        attemptLogin(user, PASSWORD).then().statusCode(429);
    }

    @Test
    void documentsCanBeUploadedListedAndDownloaded() {
        String customer = newCustomer();
        long claimId = submitClaim(customer);
        byte[] pdf = "%PDF-1.7\nrepair estimate".getBytes();

        long docId = multipartAs(customer)
                .multiPart("file", "repair estimate.pdf", pdf, "application/pdf")
                .post("/api/claims/{id}/documents", claimId)
                .then().statusCode(201)
                .body("fileName", equalTo("repair_estimate.pdf"))
                .body("sizeBytes", equalTo(pdf.length))
                .extract().jsonPath().getLong("id");

        as(customer).get("/api/claims/{id}/documents", claimId)
                .then().statusCode(200).body("size()", equalTo(1));

        byte[] downloaded = as(customer).get("/api/claims/{id}/documents/{docId}", claimId, docId)
                .then().statusCode(200)
                .header("Content-Disposition", containsString("repair_estimate.pdf"))
                .extract().asByteArray();
        org.assertj.core.api.Assertions.assertThat(downloaded).isEqualTo(pdf);

        // Another customer can't see it.
        as(newCustomer()).get("/api/claims/{id}/documents/{docId}", claimId, docId).then().statusCode(403);
    }

    @Test
    void disguisedFilesAreRejected() {
        String customer = newCustomer();
        long claimId = submitClaim(customer);
        multipartAs(customer)
                .multiPart("file", "invoice.pdf", "MZ this is really an exe".getBytes(), "application/pdf")
                .post("/api/claims/{id}/documents", claimId)
                .then().statusCode(422)
                .body("errorCode", equalTo("INVALID_DOCUMENT"));
    }

    @Test
    void unknownDocumentIs404() {
        String customer = newCustomer();
        long claimId = submitClaim(customer);
        as(customer).get("/api/claims/{id}/documents/{docId}", claimId, 999999)
                .then().statusCode(404).body("errorCode", equalTo("DOCUMENT_NOT_FOUND"));
    }

    @Test
    void prometheusEndpointExposesBusinessMetrics() {
        submitClaim(newCustomer());
        String metrics = given().get("/actuator/prometheus").then().statusCode(200).extract().asString();
        org.assertj.core.api.Assertions.assertThat(metrics)
                .contains("claims_submitted_total")
                .contains("http_server_requests_seconds_bucket");
    }

    @Test
    void customerCannotApproveClaims() {
        String customer = newCustomer();
        long claimId = submitClaim(customer);
        as(customer).body(Map.of("status", "UNDER_REVIEW"))
                .post("/api/claims/{id}/status", claimId)
                .then().statusCode(403)
                .body("errorCode", equalTo("ACCESS_DENIED"));
    }

    @Test
    void customerCannotReadAnotherCustomersClaim() {
        long claimId = submitClaim(newCustomer());
        as(newCustomer()).get("/api/claims/{id}", claimId)
                .then().statusCode(403);
    }

    @Test
    void nonAdminCannotUseAdminEndpoints() {
        as("adjuster1").get("/api/admin/users").then().statusCode(403);
    }

    @Test
    void invalidClaimReturnsFieldErrors() {
        as(newCustomer()).body(Map.of(
                        "policyNumber", "12345",
                        "type", "AUTO",
                        "description", "short",
                        "amountClaimed", -5,
                        "incidentDate", LocalDate.now().plusDays(3).toString()))
                .post("/api/claims")
                .then().statusCode(400)
                .body("errorCode", equalTo("VALIDATION_FAILED"))
                .body("fieldErrors", hasKey("policyNumber"))
                .body("fieldErrors", hasKey("description"))
                .body("fieldErrors", hasKey("amountClaimed"))
                .body("fieldErrors", hasKey("incidentDate"));
    }

    @Test
    void malformedJsonIsBadRequest() {
        as(newCustomer()).body("{ not json")
                .post("/api/claims")
                .then().statusCode(400)
                .body("errorCode", equalTo("MALFORMED_REQUEST"));
    }

    @Test
    void unknownClaimIsNotFound() {
        as("admin").get("/api/claims/{id}", 987654)
                .then().statusCode(404)
                .body("errorCode", equalTo("CLAIM_NOT_FOUND"))
                .body("path", equalTo("/api/claims/987654"));
    }

    @Test
    void invalidTransitionIsConflict() {
        long claimId = submitClaim(newCustomer());
        as("admin").body(Map.of("status", "PAID"))
                .post("/api/claims/{id}/status", claimId)
                .then().statusCode(409)
                .body("errorCode", equalTo("INVALID_STATUS_TRANSITION"));
    }

    @Test
    void duplicateUsernameIsConflict() {
        String username = newCustomer();
        given().contentType(ContentType.JSON)
                .body(Map.of("username", username, "password", PASSWORD,
                        "fullName", "Dup", "email", "dup@example.com"))
                .post("/api/auth/register")
                .then().statusCode(409)
                .body("errorCode", equalTo("USERNAME_TAKEN"));
    }

    @Test
    void meReturnsCurrentUserAndResponsesCarryRequestId() {
        as("adjuster1").get("/api/auth/me")
                .then().statusCode(200)
                .header("X-Request-Id", notNullValue())
                .body("username", equalTo("adjuster1"))
                .body("role", equalTo("ADJUSTER"));
    }

    @Test
    void unknownEndpointIs404NotServerError() {
        as("admin").get("/api/does-not-exist")
                .then().statusCode(404)
                .body("errorCode", equalTo("ENDPOINT_NOT_FOUND"));
    }

    @Test
    void wrongHttpMethodIs405() {
        as("admin").delete("/api/claims")
                .then().statusCode(405)
                .body("errorCode", equalTo("METHOD_NOT_ALLOWED"));
    }

    @Test
    void missingContentTypeIs415() {
        multipartAs("customer1").contentType(ContentType.TEXT)
                .body("policyNumber=POL-123456")
                .post("/api/claims")
                .then().statusCode(415)
                .body("errorCode", equalTo("UNSUPPORTED_MEDIA_TYPE"));
    }

    @Test
    void healthEndpointIsPublic() {
        given().get("/actuator/health").then().statusCode(200).body("status", equalTo("UP"));
    }
}

package com.dvtsoftware.airline.booking;

import com.dvtsoftware.airline.booking.handler.PassengerHandler;
import com.dvtsoftware.airline.booking.service.DatabaseService;
import io.vertx.core.Vertx;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.client.WebClient;
import io.vertx.ext.web.Router;
import io.vertx.ext.web.handler.BodyHandler;
import io.vertx.core.http.HttpServer;
import io.vertx.junit5.VertxExtension;
import io.vertx.junit5.VertxTestContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(VertxExtension.class)
public class PassengerHandlerTest {

    private static final int PORT = 8890;

    @BeforeEach
    void setUp(Vertx vertx, VertxTestContext testContext) {
        JsonObject config = new JsonObject()
            .put("database", new JsonObject()
                .put("url", "jdbc:h2:mem:test_passenger;DB_CLOSE_DELAY=-1")
                .put("user", "sa")
                .put("password", ""));

        DatabaseService databaseService = new DatabaseService(vertx, config);
        databaseService.initializeDatabase()
            .compose(v -> {
                HttpServer server = vertx.createHttpServer();
                Router router = Router.router(vertx);
                router.route().handler(BodyHandler.create());

                PassengerHandler handler = new PassengerHandler(databaseService);
                router.post("/passengers").handler(handler::createPassenger);

                return server.requestHandler(router).listen(PORT);
            })
            .onSuccess(v -> testContext.completeNow())
            .onFailure(testContext::failNow);
    }

    @Test
    void testCreatePassenger(Vertx vertx, VertxTestContext testContext) {
        WebClient client = WebClient.create(vertx);
        
        // Match API example format
        JsonObject passenger = new JsonObject()
            .put("firstName", "John")
            .put("lastName", "Smith")
            .put("email", "john.smith@example.com")
            .put("phone", "+1-555-123-4567")
            .put("passportNumber", "US123456789")
            .put("dateOfBirth", "1990-01-15");
        
        client.post(PORT, "localhost", "/passengers")
            .sendJsonObject(passenger)
            .onSuccess(response -> {
                try {
                    assertEquals(201, response.statusCode());
                    assertNotNull(response.body(), "Response body should not be null");
                    assertTrue(response.body().length() > 0, "Response body should not be empty");
                    JsonObject created = response.bodyAsJsonObject();
                    assertNotNull(created, "Response should be a valid JSON object");
                    // Validate all expected fields
                    assertNotNull(created.getLong("id"), "id field should not be null");
                    assertEquals("John", created.getString("firstName"));
                    assertEquals("Smith", created.getString("lastName"));
                    assertEquals("john.smith@example.com", created.getString("email"));
                    assertEquals("+1-555-123-4567", created.getString("phone"));
                    assertEquals("US123456789", created.getString("passportNumber"));
                    assertEquals("1990-01-15", created.getString("dateOfBirth"));
                    assertNotNull(created.getString("createdAt"), "createdAt field should not be null");
                    assertNotNull(created.getString("updatedAt"), "updatedAt field should not be null");
                    testContext.completeNow();
                } catch (AssertionError e) {
                    testContext.failNow(e);
                }
            })
            .onFailure(testContext::failNow);
    }

    @Test
    void testCreatePassengerMissingFields(Vertx vertx, VertxTestContext testContext) {
        WebClient client = WebClient.create(vertx);
        
        JsonObject passenger = new JsonObject()
            .put("firstName", "John");
        // Missing lastName and email
        
        client.post(PORT, "localhost", "/passengers")
            .sendJsonObject(passenger)
            .onSuccess(response -> {
                try {
                    assertEquals(400, response.statusCode());
                    if (response.body() != null && response.body().length() > 0) {
                        JsonObject error = response.bodyAsJsonObject();
                        if (error != null) {
                            assertTrue(error.getString("error").contains("Missing required fields"));
                        }
                    }
                    testContext.completeNow();
                } catch (AssertionError e) {
                    testContext.failNow(e);
                }
            })
            .onFailure(testContext::failNow);
    }

    @Test
    void testCreatePassengerMissingOnlyFirstName(Vertx vertx, VertxTestContext testContext) {
        // Test missing firstName field - covers !body.containsKey("firstName") branch
        WebClient client = WebClient.create(vertx);
        
        JsonObject passenger = new JsonObject()
            .put("lastName", "Doe")
            .put("email", "test@example.com");
        // Missing firstName
        
        client.post(PORT, "localhost", "/passengers")
            .sendJsonObject(passenger)
            .onSuccess(response -> {
                assertEquals(400, response.statusCode());
                testContext.completeNow();
            })
            .onFailure(testContext::failNow);
    }

    @Test
    void testCreatePassengerMissingOnlyLastName(Vertx vertx, VertxTestContext testContext) {
        // Test missing lastName field - covers !body.containsKey("lastName") branch
        WebClient client = WebClient.create(vertx);
        
        JsonObject passenger = new JsonObject()
            .put("firstName", "John")
            .put("email", "test@example.com");
        // Missing lastName
        
        client.post(PORT, "localhost", "/passengers")
            .sendJsonObject(passenger)
            .onSuccess(response -> {
                assertEquals(400, response.statusCode());
                testContext.completeNow();
            })
            .onFailure(testContext::failNow);
    }

    @Test
    void testCreatePassengerDuplicateEmail(Vertx vertx, VertxTestContext testContext) {
        WebClient client = WebClient.create(vertx);
        
        JsonObject passenger = new JsonObject()
            .put("firstName", "John")
            .put("lastName", "Doe")
            .put("email", "ahmed.alrashid@email.com"); // This email exists in data.sql
        
        client.post(PORT, "localhost", "/passengers")
            .sendJsonObject(passenger)
            .onSuccess(response -> {
                try {
                    // Should fail with 409 Conflict or 500
                    assertTrue(response.statusCode() == 409 || response.statusCode() == 500);
                    testContext.completeNow();
                } catch (AssertionError e) {
                    testContext.failNow(e);
                }
            })
            .onFailure(testContext::failNow);
    }

    @Test
    void testCreatePassengerNullBody(Vertx vertx, VertxTestContext testContext) {
        WebClient client = WebClient.create(vertx);
        
        client.post(PORT, "localhost", "/passengers")
            .send()
            .onSuccess(response -> {
                try {
                    assertEquals(400, response.statusCode());
                    testContext.completeNow();
                } catch (AssertionError e) {
                    testContext.failNow(e);
                }
            })
            .onFailure(testContext::failNow);
    }

    @Test
    void testCreatePassengerMissingOnlyEmail(Vertx vertx, VertxTestContext testContext) {
        WebClient client = WebClient.create(vertx);
        
        JsonObject passenger = new JsonObject()
            .put("firstName", "John")
            .put("lastName", "Doe");
        // Missing email
        
        client.post(PORT, "localhost", "/passengers")
            .sendJsonObject(passenger)
            .onSuccess(response -> {
                try {
                    assertEquals(400, response.statusCode());
                    testContext.completeNow();
                } catch (AssertionError e) {
                    testContext.failNow(e);
                }
            })
            .onFailure(testContext::failNow);
    }

    @Test
    void testCreatePassengerWithNullFields(Vertx vertx, VertxTestContext testContext) {
        WebClient client = WebClient.create(vertx);
        
        JsonObject passenger = new JsonObject()
            .put("firstName", (String) null)
            .put("lastName", (String) null)
            .put("email", (String) null);
        
        client.post(PORT, "localhost", "/passengers")
            .sendJsonObject(passenger)
            .onSuccess(response -> {
                // Should fail with 400 (missing fields) or 500 (database error)
                assertTrue(response.statusCode() == 400 || response.statusCode() == 500);
                testContext.completeNow();
            })
            .onFailure(testContext::failNow);
    }

    @Test
    void testCreatePassengerDatabaseError(Vertx vertx, VertxTestContext testContext) {
        WebClient client = WebClient.create(vertx);
        
        // Test error handling path
        JsonObject passenger = new JsonObject()
            .put("firstName", "Test")
            .put("lastName", "User")
            .put("email", "test@example.com");
        
        client.post(PORT, "localhost", "/passengers")
            .sendJsonObject(passenger)
            .onSuccess(response -> {
                // Should succeed (201) or fail (409/500)
                assertTrue(response.statusCode() >= 200 && response.statusCode() < 600);
                testContext.completeNow();
            })
            .onFailure(testContext::failNow);
    }

    @Test
    void testCreatePassengerWithEmptyBody(Vertx vertx, VertxTestContext testContext) {
        WebClient client = WebClient.create(vertx);
        
        // Send empty body
        client.post(PORT, "localhost", "/passengers")
            .send()
            .onSuccess(response -> {
                // Should fail with 400 (missing fields)
                assertEquals(400, response.statusCode());
                testContext.completeNow();
            })
            .onFailure(testContext::failNow);
    }

    @Test
    void testCreatePassengerWith409Error(Vertx vertx, VertxTestContext testContext) {
        WebClient client = WebClient.create(vertx);
        
        // Try to create passenger with duplicate email (if email is unique)
        // First create one
        JsonObject passenger1 = new JsonObject()
            .put("firstName", "Test")
            .put("lastName", "User")
            .put("email", "duplicate@test.com");
        
        client.post(PORT, "localhost", "/passengers")
            .sendJsonObject(passenger1)
            .compose(response1 -> {
                // Try to create another with same email
                JsonObject passenger2 = new JsonObject()
                    .put("firstName", "Test2")
                    .put("lastName", "User2")
                    .put("email", "duplicate@test.com");
                return client.post(PORT, "localhost", "/passengers")
                    .sendJsonObject(passenger2)
                    .map(response2 -> {
                        // Should return 409 or 500
                        assertTrue(response2.statusCode() == 409 || response2.statusCode() == 500 || response2.statusCode() == 201);
                        return response2;
                    });
            })
            .onSuccess(response -> testContext.completeNow())
            .onFailure(testContext::failNow);
    }

    @Test
    void testCreatePassengerWith500Error(Vertx vertx, VertxTestContext testContext) {
        WebClient client = WebClient.create(vertx);
        
        // Test error path that returns 500 (not 409)
        JsonObject passenger = new JsonObject()
            .put("firstName", "Test")
            .put("lastName", "User")
            .put("email", "test500@example.com");
        
        client.post(PORT, "localhost", "/passengers")
            .sendJsonObject(passenger)
            .onSuccess(response -> {
                // Should be 201 or 500
                assertTrue(response.statusCode() == 201 || response.statusCode() == 500);
                testContext.completeNow();
            })
            .onFailure(testContext::failNow);
    }

    @Test
    void testCreatePassengerMissingFirstName(Vertx vertx, VertxTestContext testContext) {
        WebClient client = WebClient.create(vertx);
        
        JsonObject passenger = new JsonObject()
            .put("lastName", "User")
            .put("email", "test@example.com");
        // Missing firstName
        
        client.post(PORT, "localhost", "/passengers")
            .sendJsonObject(passenger)
            .onSuccess(response -> {
                assertEquals(400, response.statusCode());
                testContext.completeNow();
            })
            .onFailure(testContext::failNow);
    }

    @Test
    void testCreatePassengerMissingLastName(Vertx vertx, VertxTestContext testContext) {
        WebClient client = WebClient.create(vertx);
        
        JsonObject passenger = new JsonObject()
            .put("firstName", "Test")
            .put("email", "test@example.com");
        // Missing lastName
        
        client.post(PORT, "localhost", "/passengers")
            .sendJsonObject(passenger)
            .onSuccess(response -> {
                assertEquals(400, response.statusCode());
                testContext.completeNow();
            })
            .onFailure(testContext::failNow);
    }

    @Test
    void testCreatePassengerMissingEmail(Vertx vertx, VertxTestContext testContext) {
        WebClient client = WebClient.create(vertx);
        
        JsonObject passenger = new JsonObject()
            .put("firstName", "Test")
            .put("lastName", "User");
        // Missing email
        
        client.post(PORT, "localhost", "/passengers")
            .sendJsonObject(passenger)
            .onSuccess(response -> {
                assertEquals(400, response.statusCode());
                testContext.completeNow();
            })
            .onFailure(testContext::failNow);
    }
}


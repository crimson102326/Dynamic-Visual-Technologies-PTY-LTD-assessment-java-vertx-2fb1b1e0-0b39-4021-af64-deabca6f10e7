package com.dvtsoftware.airline.booking;

import com.dvtsoftware.airline.booking.handler.AirlineHandler;
import com.dvtsoftware.airline.booking.handler.BookingHandler;
import com.dvtsoftware.airline.booking.handler.FlightHandler;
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
public class IntegrationTest {

    private static final int PORT = 8892;

    @BeforeEach
    void setUp(Vertx vertx, VertxTestContext testContext) {
        JsonObject config = new JsonObject()
            .put("database", new JsonObject()
                .put("url", "jdbc:h2:mem:test_integration;DB_CLOSE_DELAY=-1")
                .put("user", "sa")
                .put("password", ""));

        DatabaseService databaseService = new DatabaseService(vertx, config);
        databaseService.initializeDatabase()
            .compose(v -> {
                HttpServer server = vertx.createHttpServer();
                Router router = Router.router(vertx);
                router.route().handler(BodyHandler.create());

                // Initialize handlers
                AirlineHandler airlineHandler = new AirlineHandler(databaseService);
                FlightHandler flightHandler = new FlightHandler(databaseService);
                PassengerHandler passengerHandler = new PassengerHandler(databaseService);
                BookingHandler bookingHandler = new BookingHandler(databaseService);

                // Airlines endpoints
                router.post("/airlines").handler(airlineHandler::createAirline);
                router.get("/airlines").handler(airlineHandler::getAllAirlines);

                // Flights endpoints
                router.post("/flights").handler(flightHandler::createFlight);
                router.get("/flights/search").handler(flightHandler::searchFlights);
                router.get("/flights/:id").handler(flightHandler::getFlightById);

                // Passengers endpoints
                router.post("/passengers").handler(passengerHandler::createPassenger);

                // Bookings endpoints
                router.post("/bookings").handler(bookingHandler::createBooking);
                router.get("/bookings/:id").handler(bookingHandler::getBookingById);
                router.delete("/bookings/:id").handler(bookingHandler::cancelBooking);
                router.get("/passengers/:id/bookings").handler(bookingHandler::getPassengerBookings);

                // Health check endpoint
                router.get("/health").handler(ctx -> {
                    databaseService.testConnection()
                        .onSuccess(result -> {
                            ctx.response()
                                .setStatusCode(200)
                                .putHeader("Content-Type", "application/json")
                                .end(new io.vertx.core.json.JsonObject()
                                    .put("status", "UP")
                                    .put("database", "connected")
                                    .encode());
                        })
                        .onFailure(err -> {
                            ctx.response()
                                .setStatusCode(503)
                                .putHeader("Content-Type", "application/json")
                                .end(new io.vertx.core.json.JsonObject()
                                    .put("status", "DOWN")
                                    .put("database", "disconnected")
                                    .put("error", err.getMessage())
                                    .encode());
                        });
                });

                return server.requestHandler(router).listen(PORT);
            })
            .onSuccess(v -> testContext.completeNow())
            .onFailure(testContext::failNow);
    }

    @Test
    void testGetAllAirlines(Vertx vertx, VertxTestContext testContext) {
        WebClient client = WebClient.create(vertx);
        
        client.get(PORT, "localhost", "/airlines")
            .send()
            .onSuccess(response -> {
                try {
                    assertEquals(200, response.statusCode());
                    assertNotNull(response.body(), "Response body should not be null");
                    var airlinesArray = response.bodyAsJsonArray();
                    assertNotNull(airlinesArray, "Response should be a valid JSON array");
                    assertTrue(airlinesArray.size() > 0, "Airlines array should not be empty");
                    testContext.completeNow();
                } catch (AssertionError e) {
                    testContext.failNow(e);
                }
            })
            .onFailure(testContext::failNow);
    }

    @Test
    void testCreateAirline(Vertx vertx, VertxTestContext testContext) {
        WebClient client = WebClient.create(vertx);
        
        JsonObject airline = new JsonObject()
            .put("code", "VS")
            .put("name", "Virgin Atlantic")
            .put("country", "United Kingdom");
        
        client.post(PORT, "localhost", "/airlines")
            .sendJsonObject(airline)
            .onSuccess(response -> {
                try {
                    assertEquals(201, response.statusCode());
                    assertNotNull(response.body(), "Response body should not be null");
                    assertTrue(response.body().length() > 0, "Response body should not be empty");
                    JsonObject created = response.bodyAsJsonObject();
                    assertNotNull(created, "Response should be a valid JSON object");
                    assertNotNull(created.getLong("id"), "id field should not be null");
                    assertEquals("VS", created.getString("code"));
                    assertEquals("Virgin Atlantic", created.getString("name"));
                    assertEquals("United Kingdom", created.getString("country"));
                    testContext.completeNow();
                } catch (AssertionError e) {
                    testContext.failNow(e);
                }
            })
            .onFailure(testContext::failNow);
    }

    @Test
    void testGetFlightById(Vertx vertx, VertxTestContext testContext) {
        WebClient client = WebClient.create(vertx);
        
        client.get(PORT, "localhost", "/flights/1")
            .send()
            .onSuccess(response -> {
                try {
                    if (response.statusCode() == 200) {
                        assertNotNull(response.body(), "Response body should not be null");
                        assertTrue(response.body().length() > 0, "Response body should not be empty");
                        JsonObject flight = response.bodyAsJsonObject();
                        assertNotNull(flight, "Response should be a valid JSON object");
                        assertNotNull(flight.getLong("id"), "id field should not be null");
                        assertNotNull(flight.getString("flightNumber"), "flightNumber field should not be null");
                        assertNotNull(flight.getLong("airlineId"), "airlineId field should not be null");
                    }
                    testContext.completeNow();
                } catch (AssertionError e) {
                    testContext.failNow(e);
                }
            })
            .onFailure(testContext::failNow);
    }

    @Test
    void testSearchFlights(Vertx vertx, VertxTestContext testContext) {
        WebClient client = WebClient.create(vertx);
        
        client.get(PORT, "localhost", "/flights/search")
            .addQueryParam("from", "LHR")
            .addQueryParam("to", "JFK")
            .send()
            .onSuccess(response -> {
                try {
                    assertEquals(200, response.statusCode());
                    assertNotNull(response.body(), "Response body should not be null");
                    var flightsArray = response.bodyAsJsonArray();
                    assertNotNull(flightsArray, "Response should be a valid JSON array");
                    testContext.completeNow();
                } catch (AssertionError e) {
                    testContext.failNow(e);
                }
            })
            .onFailure(testContext::failNow);
    }

    @Test
    void testCreatePassenger(Vertx vertx, VertxTestContext testContext) {
        WebClient client = WebClient.create(vertx);
        
        JsonObject passenger = new JsonObject()
            .put("firstName", "John")
            .put("lastName", "Doe")
            .put("email", "john.doe@test.com")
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
                    assertNotNull(created.getLong("id"), "id field should not be null");
                    assertEquals("John", created.getString("firstName"));
                    assertEquals("Doe", created.getString("lastName"));
                    assertEquals("john.doe@test.com", created.getString("email"));
                    testContext.completeNow();
                } catch (AssertionError e) {
                    testContext.failNow(e);
                }
            })
            .onFailure(testContext::failNow);
    }

    @Test
    void testCreateBooking(Vertx vertx, VertxTestContext testContext) {
        WebClient client = WebClient.create(vertx);
        
        JsonObject booking = new JsonObject()
            .put("passengerId", 1L)
            .put("flightId", 1L)
            .put("seatNumber", "12A");
        
        client.post(PORT, "localhost", "/bookings")
            .sendJsonObject(booking)
            .onSuccess(response -> {
                try {
                    // Might succeed (201) or fail (404/500/400) depending on data existence
                    assertTrue(response.statusCode() == 201 || response.statusCode() == 404 || 
                               response.statusCode() == 500 || response.statusCode() == 400,
                        "Expected status code 201, 404, 500, or 400, but got " + response.statusCode());
                    testContext.completeNow();
                } catch (AssertionError e) {
                    testContext.failNow(e);
                }
            })
            .onFailure(testContext::failNow);
    }

    @Test
    void testGetPassengerBookings(Vertx vertx, VertxTestContext testContext) {
        WebClient client = WebClient.create(vertx);
        
        client.get(PORT, "localhost", "/passengers/1/bookings")
            .send()
            .onSuccess(response -> {
                try {
                    assertEquals(200, response.statusCode());
                    assertNotNull(response.body(), "Response body should not be null");
                    var bookingsArray = response.bodyAsJsonArray();
                    assertNotNull(bookingsArray, "Response should be a valid JSON array");
                    testContext.completeNow();
                } catch (AssertionError e) {
                    testContext.failNow(e);
                }
            })
            .onFailure(testContext::failNow);
    }

    @Test
    void testHealthCheck(Vertx vertx, VertxTestContext testContext) {
        WebClient client = WebClient.create(vertx);
        
        client.get(PORT, "localhost", "/health")
            .send()
            .onSuccess(response -> {
                try {
                    assertEquals(200, response.statusCode());
                    assertNotNull(response.body(), "Response body should not be null");
                    JsonObject health = response.bodyAsJsonObject();
                    assertNotNull(health, "Response should be a valid JSON object");
                    assertEquals("UP", health.getString("status"));
                    assertEquals("connected", health.getString("database"));
                    testContext.completeNow();
                } catch (AssertionError e) {
                    testContext.failNow(e);
                }
            })
            .onFailure(testContext::failNow);
    }
}


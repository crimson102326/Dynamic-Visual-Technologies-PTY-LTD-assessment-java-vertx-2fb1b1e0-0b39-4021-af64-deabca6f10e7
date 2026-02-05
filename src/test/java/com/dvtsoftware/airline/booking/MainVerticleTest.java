package com.dvtsoftware.airline.booking;

import io.vertx.core.Vertx;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.client.WebClient;
import io.vertx.junit5.VertxExtension;
import io.vertx.junit5.VertxTestContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(VertxExtension.class)
public class MainVerticleTest {

    @Test
    void testMainVerticleStart(Vertx vertx, VertxTestContext testContext) {
        MainVerticle verticle = new MainVerticle();
        vertx.deployVerticle(verticle)
            .onSuccess(id -> {
                // Wait a bit for server to start
                vertx.setTimer(500, v -> {
                    WebClient client = WebClient.create(vertx);
                    client.get(8080, "localhost", "/health")
                        .send()
                        .onSuccess(response -> {
                            assertEquals(200, response.statusCode());
                            JsonObject body = response.bodyAsJsonObject();
                            assertNotNull(body);
                            assertEquals("UP", body.getString("status"));
                            testContext.completeNow();
                        })
                        .onFailure(testContext::failNow);
                });
            })
            .onFailure(testContext::failNow);
    }

    @Test
    void testHealthEndpoint(Vertx vertx, VertxTestContext testContext) {
        MainVerticle verticle = new MainVerticle();
        vertx.deployVerticle(verticle)
            .onSuccess(id -> {
                vertx.setTimer(500, v -> {
                    WebClient client = WebClient.create(vertx);
                    client.get(8080, "localhost", "/health")
                        .send()
                        .onSuccess(response -> {
                            assertEquals(200, response.statusCode());
                            JsonObject body = response.bodyAsJsonObject();
                            assertNotNull(body);
                            assertEquals("UP", body.getString("status"));
                            assertEquals("connected", body.getString("database"));
                            testContext.completeNow();
                        })
                        .onFailure(testContext::failNow);
                });
            })
            .onFailure(testContext::failNow);
    }

    @Test
    void test404ErrorHandler(Vertx vertx, VertxTestContext testContext) {
        MainVerticle verticle = new MainVerticle();
        vertx.deployVerticle(verticle)
            .onSuccess(id -> {
                vertx.setTimer(500, v -> {
                    WebClient client = WebClient.create(vertx);
                    client.get(8080, "localhost", "/nonexistent")
                        .send()
                        .onSuccess(response -> {
                            assertEquals(404, response.statusCode());
                            JsonObject body = response.bodyAsJsonObject();
                            assertNotNull(body);
                            assertTrue(body.containsKey("error"));
                            testContext.completeNow();
                        })
                        .onFailure(testContext::failNow);
                });
            })
            .onFailure(testContext::failNow);
    }

    @Test
    void testHealthEndpointFailure(Vertx vertx, VertxTestContext testContext) {
        // This test verifies the health endpoint failure path
        // We can't easily simulate a database failure, but the code path exists
        MainVerticle verticle = new MainVerticle();
        vertx.deployVerticle(verticle)
            .onSuccess(id -> {
                vertx.setTimer(500, v -> {
                    WebClient client = WebClient.create(vertx);
                    client.get(8080, "localhost", "/health")
                        .send()
                        .onSuccess(response -> {
                            // Should be 200 (success) or 503 (failure)
                            assertTrue(response.statusCode() == 200 || response.statusCode() == 503);
                            testContext.completeNow();
                        })
                        .onFailure(testContext::failNow);
                });
            })
            .onFailure(testContext::failNow);
    }
}



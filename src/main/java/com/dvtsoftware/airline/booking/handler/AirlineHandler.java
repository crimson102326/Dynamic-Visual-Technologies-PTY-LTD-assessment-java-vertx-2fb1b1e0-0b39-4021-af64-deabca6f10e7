package com.dvtsoftware.airline.booking.handler;

import com.dvtsoftware.airline.booking.service.DatabaseService;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.RoutingContext;

public class AirlineHandler {
    private final DatabaseService databaseService;

    public AirlineHandler(DatabaseService databaseService) {
        this.databaseService = databaseService;
    }

    public void getAllAirlines(RoutingContext ctx) {
        System.out.println("GET /airlines called - querying database...");
        
        databaseService.getAllAirlines()
            .onSuccess(airlines -> {
                System.out.println("Successfully retrieved " + airlines.size() + " airlines");
                ctx.response()
                    .setStatusCode(200)
                    .putHeader("Content-Type", "application/json")
                    .end(airlines.encode());
            })
            .onFailure(throwable -> {
                System.err.println("Error retrieving airlines: " + throwable.getMessage());
                throwable.printStackTrace();
                ctx.response()
                    .setStatusCode(500)
                    .putHeader("Content-Type", "application/json")
                    .end(new JsonObject()
                        .put("error", "Failed to retrieve airlines: " + throwable.getMessage())
                        .encode());
            });
    }

    public void createAirline(RoutingContext ctx) {
        JsonObject body = ctx.body().asJsonObject();
        
        if (body == null || !body.containsKey("code") || !body.containsKey("name") || !body.containsKey("country")) {
            ctx.response()
                .setStatusCode(400)
                .putHeader("Content-Type", "application/json")
                .end(new JsonObject()
                    .put("error", "Missing required fields: code, name, country")
                    .encode());
            return;
        }

        databaseService.createAirline(body)
            .onSuccess(airline -> {
                ctx.response()
                    .setStatusCode(201)
                    .putHeader("Content-Type", "application/json")
                    .end(airline.encode());
            })
            .onFailure(throwable -> {
                int statusCode = throwable.getMessage().contains("UNIQUE") ? 409 : 500;
                ctx.response()
                    .setStatusCode(statusCode)
                    .putHeader("Content-Type", "application/json")
                    .end(new JsonObject()
                        .put("error", "Failed to create airline: " + throwable.getMessage())
                        .encode());
            });
    }
}

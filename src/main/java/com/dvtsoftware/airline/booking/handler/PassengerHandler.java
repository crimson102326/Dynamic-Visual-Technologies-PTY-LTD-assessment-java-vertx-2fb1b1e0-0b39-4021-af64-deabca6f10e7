package com.dvtsoftware.airline.booking.handler;

import com.dvtsoftware.airline.booking.service.DatabaseService;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.RoutingContext;

public class PassengerHandler {
    private final DatabaseService databaseService;

    public PassengerHandler(DatabaseService databaseService) {
        this.databaseService = databaseService;
    }

    public void createPassenger(RoutingContext ctx) {
        JsonObject body = ctx.body().asJsonObject();
        
        if (body == null || !body.containsKey("firstName") || !body.containsKey("lastName") || 
            !body.containsKey("email")) {
            ctx.response()
                .setStatusCode(400)
                .putHeader("Content-Type", "application/json")
                .end(new JsonObject()
                    .put("error", "Missing required fields: firstName, lastName, email")
                    .encode());
            return;
        }

        databaseService.createPassenger(body)
            .onSuccess(passenger -> {
                ctx.response()
                    .setStatusCode(201)
                    .putHeader("Content-Type", "application/json")
                    .end(passenger.encode());
            })
            .onFailure(throwable -> {
                int statusCode = throwable.getMessage().contains("UNIQUE") ? 409 : 500;
                ctx.response()
                    .setStatusCode(statusCode)
                    .putHeader("Content-Type", "application/json")
                    .end(new JsonObject()
                        .put("error", "Failed to create passenger: " + throwable.getMessage())
                        .encode());
            });
    }
}

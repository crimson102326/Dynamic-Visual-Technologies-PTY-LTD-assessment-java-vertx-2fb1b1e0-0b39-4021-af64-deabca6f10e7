package com.dvtsoftware.airline.booking.handler;

import com.dvtsoftware.airline.booking.service.DatabaseService;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.RoutingContext;

public class FlightHandler {
    private final DatabaseService databaseService;

    public FlightHandler(DatabaseService databaseService) {
        this.databaseService = databaseService;
    }

    public void createFlight(RoutingContext ctx) {
        JsonObject body = ctx.body().asJsonObject();
        
        if (body == null || !body.containsKey("flightNumber") || !body.containsKey("airlineId") ||
            !body.containsKey("departureAirport") || !body.containsKey("arrivalAirport") ||
            !body.containsKey("departureTime") || !body.containsKey("arrivalTime") ||
            !body.containsKey("totalSeats") || !body.containsKey("price")) {
            ctx.response()
                .setStatusCode(400)
                .putHeader("Content-Type", "application/json")
                .end(new JsonObject()
                    .put("error", "Missing required fields")
                    .encode());
            return;
        }

        if (!body.containsKey("availableSeats")) {
            body.put("availableSeats", body.getInteger("totalSeats"));
        }
        if (!body.containsKey("status")) {
            body.put("status", "SCHEDULED");
        }

        databaseService.createFlight(body)
            .onSuccess(flight -> {
                ctx.response()
                    .setStatusCode(201)
                    .putHeader("Content-Type", "application/json")
                    .end(flight.encode());
            })
            .onFailure(throwable -> {
                int statusCode = throwable.getMessage().contains("not found") ? 404 : 500;
                ctx.response()
                    .setStatusCode(statusCode)
                    .putHeader("Content-Type", "application/json")
                    .end(new JsonObject()
                        .put("error", "Failed to create flight: " + throwable.getMessage())
                        .encode());
            });
    }

    public void getFlightById(RoutingContext ctx) {
        String idParam = ctx.pathParam("id");
        try {
            Long id = Long.parseLong(idParam);
            databaseService.getFlightById(id)
                .onSuccess(flight -> {
                    ctx.response()
                        .setStatusCode(200)
                        .putHeader("Content-Type", "application/json")
                        .end(flight.encode());
                })
                .onFailure(throwable -> {
                    int statusCode = throwable.getMessage().contains("not found") ? 404 : 500;
                    ctx.response()
                        .setStatusCode(statusCode)
                        .putHeader("Content-Type", "application/json")
                        .end(new JsonObject()
                            .put("error", throwable.getMessage())
                            .encode());
                });
        } catch (NumberFormatException e) {
            ctx.response()
                .setStatusCode(400)
                .putHeader("Content-Type", "application/json")
                .end(new JsonObject()
                    .put("error", "Invalid flight ID format")
                    .encode());
        }
    }

    public void searchFlights(RoutingContext ctx) {
        String from = ctx.queryParams().get("from");
        String to = ctx.queryParams().get("to");

        if (from == null || to == null) {
            ctx.response()
                .setStatusCode(400)
                .putHeader("Content-Type", "application/json")
                .end(new JsonObject()
                    .put("error", "Missing required query parameters: from, to")
                    .encode());
            return;
        }

        databaseService.searchFlights(from, to)
            .onSuccess(flights -> {
                ctx.response()
                    .setStatusCode(200)
                    .putHeader("Content-Type", "application/json")
                    .end(flights.encode());
            })
            .onFailure(throwable -> {
                ctx.response()
                    .setStatusCode(500)
                    .putHeader("Content-Type", "application/json")
                    .end(new JsonObject()
                        .put("error", "Failed to search flights: " + throwable.getMessage())
                        .encode());
            });
    }
}

package com.dvtsoftware.airline.booking.handler;

import com.dvtsoftware.airline.booking.service.DatabaseService;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.RoutingContext;

public class BookingHandler {
    private final DatabaseService databaseService;

    public BookingHandler(DatabaseService databaseService) {
        this.databaseService = databaseService;
    }

    public void createBooking(RoutingContext ctx) {
        JsonObject body = ctx.body().asJsonObject();
        
        if (body == null || !body.containsKey("passengerId") || !body.containsKey("flightId") || !body.containsKey("seatNumber")) {
            ctx.response()
                .setStatusCode(400)
                .putHeader("Content-Type", "application/json")
                .end(new JsonObject()
                    .put("error", "Missing required fields: passengerId, flightId, seatNumber")
                    .encode());
            return;
        }

        databaseService.createBooking(body)
            .onSuccess(booking -> {
                ctx.response()
                    .setStatusCode(201)
                    .putHeader("Content-Type", "application/json")
                    .end(booking.encode());
            })
            .onFailure(throwable -> {
                int statusCode = 500;
                if (throwable.getMessage().contains("not found")) {
                    statusCode = 404;
                } else if (throwable.getMessage().contains("No available seats")) {
                    statusCode = 400;
                }
                ctx.response()
                    .setStatusCode(statusCode)
                    .putHeader("Content-Type", "application/json")
                    .end(new JsonObject()
                        .put("error", throwable.getMessage())
                        .encode());
            });
    }

    public void getBookingById(RoutingContext ctx) {
        String idParam = ctx.pathParam("id");
        try {
            Long id = Long.parseLong(idParam);
            databaseService.getBookingById(id)
                .onSuccess(booking -> {
                    ctx.response()
                        .setStatusCode(200)
                        .putHeader("Content-Type", "application/json")
                        .end(booking.encode());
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
                    .put("error", "Invalid booking ID format")
                    .encode());
        }
    }

    public void cancelBooking(RoutingContext ctx) {
        String idParam = ctx.pathParam("id");
        try {
            Long id = Long.parseLong(idParam);
            databaseService.cancelBooking(id)
                .onSuccess(v -> {
                    ctx.response()
                        .setStatusCode(200)
                        .putHeader("Content-Type", "application/json")
                        .end(new JsonObject()
                            .put("message", "Booking cancelled successfully")
                            .encode());
                })
                .onFailure(throwable -> {
                    int statusCode;
                    String message = throwable.getMessage();
                    if (message != null && message.contains("not found")) {
                        statusCode = 404;
                    } else if (message != null && message.contains("already cancelled")) {
                        statusCode = 400;
                    } else {
                        statusCode = 500;
                    }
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
                    .put("error", "Invalid booking ID format")
                    .encode());
        }
    }

    public void getPassengerBookings(RoutingContext ctx) {
        String idParam = ctx.pathParam("id");
        try {
            Long passengerId = Long.parseLong(idParam);
            databaseService.getPassengerBookings(passengerId)
                .onSuccess(bookings -> {
                    ctx.response()
                        .setStatusCode(200)
                        .putHeader("Content-Type", "application/json")
                        .end(bookings.encode());
                })
                .onFailure(throwable -> {
                    ctx.response()
                        .setStatusCode(500)
                        .putHeader("Content-Type", "application/json")
                        .end(new JsonObject()
                            .put("error", "Failed to retrieve bookings: " + throwable.getMessage())
                            .encode());
                });
        } catch (NumberFormatException e) {
            ctx.response()
                .setStatusCode(400)
                .putHeader("Content-Type", "application/json")
                .end(new JsonObject()
                    .put("error", "Invalid passenger ID format")
                    .encode());
        }
    }
}

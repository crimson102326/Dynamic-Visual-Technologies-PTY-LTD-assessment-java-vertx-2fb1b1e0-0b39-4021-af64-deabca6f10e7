package com.dvtsoftware.airline.booking;

import com.dvtsoftware.airline.booking.handler.AirlineHandler;
import com.dvtsoftware.airline.booking.handler.BookingHandler;
import com.dvtsoftware.airline.booking.handler.FlightHandler;
import com.dvtsoftware.airline.booking.handler.PassengerHandler;
import com.dvtsoftware.airline.booking.service.DatabaseService;
import io.vertx.core.AbstractVerticle;
import io.vertx.core.Promise;
import io.vertx.core.Vertx;
import io.vertx.core.http.HttpServer;
import io.vertx.ext.web.Router;
import io.vertx.ext.web.handler.BodyHandler;
import io.vertx.core.json.JsonObject;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public class MainVerticle extends AbstractVerticle {

    public static void main(String[] args) {
        Vertx.vertx().deployVerticle(new MainVerticle());
    }

    @Override
    public void start(Promise<Void> startPromise) throws Exception {
        vertx.executeBlocking(() -> {
            try {
                InputStream is = getClass().getClassLoader().getResourceAsStream("application.json");
                if (is == null) {
                    throw new RuntimeException("application.json not found in classpath");
                }
                String jsonContent = new String(is.readAllBytes(), StandardCharsets.UTF_8);
                return new JsonObject(jsonContent);
            } catch (Exception e) {
                throw new RuntimeException("Failed to load application.json: " + e.getMessage(), e);
            }
        }, false)
            .compose(config -> {
                System.out.println("Configuration loaded successfully");
                System.out.println("Config keys: " + config.fieldNames());
                
                if (config.getJsonObject("database") == null) {
                    System.err.println("ERROR: Database configuration not found in application.json");
                    System.err.println("Available keys: " + config.fieldNames());
                    return io.vertx.core.Future.failedFuture("Database configuration not found");
                }
                
                System.out.println("Database URL: " + config.getJsonObject("database").getString("url"));
                
                System.out.println("Creating DatabaseService...");
                DatabaseService databaseService = new DatabaseService(vertx, config);
                
                System.out.println("Initializing database...");
                return databaseService.initializeDatabase()
                    .map(v -> {
                        System.out.println("Database initialization completed, starting server...");
                        return databaseService;
                    });
            })
            .compose(databaseService -> {
                HttpServer server = vertx.createHttpServer();
                Router router = Router.router(vertx);

                router.route().handler(BodyHandler.create());

                AirlineHandler airlineHandler = new AirlineHandler(databaseService);
                FlightHandler flightHandler = new FlightHandler(databaseService);
                PassengerHandler passengerHandler = new PassengerHandler(databaseService);
                BookingHandler bookingHandler = new BookingHandler(databaseService);

                router.get("/health").handler(ctx -> {
                    databaseService.testConnection()
                        .onSuccess(v -> {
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

                router.post("/airlines").handler(airlineHandler::createAirline);
                router.get("/airlines").handler(airlineHandler::getAllAirlines);

                router.post("/flights").handler(flightHandler::createFlight);
                router.get("/flights/search").handler(flightHandler::searchFlights);
                router.get("/flights/:id").handler(flightHandler::getFlightById);

                router.post("/passengers").handler(passengerHandler::createPassenger);

                router.post("/bookings").handler(bookingHandler::createBooking);
                router.get("/bookings/:id").handler(bookingHandler::getBookingById);
                router.delete("/bookings/:id").handler(bookingHandler::cancelBooking);
                router.get("/passengers/:id/bookings").handler(bookingHandler::getPassengerBookings);

                router.errorHandler(404, ctx -> {
                    ctx.response()
                        .setStatusCode(404)
                        .putHeader("Content-Type", "application/json")
                        .end(new JsonObject().put("error", "Not Found").encode());
                });

                return server.requestHandler(router)
                    .listen(8080)
                    .onSuccess(v -> {
                        System.out.println("Server started on port 8080");
                    });
            })
            .onSuccess(v -> {
                System.out.println("Application started successfully!");
                startPromise.complete();
            })
            .onFailure(err -> {
                System.err.println("Failed to start application: " + err.getMessage());
                err.printStackTrace();
                startPromise.fail(err);
            });
    }
}
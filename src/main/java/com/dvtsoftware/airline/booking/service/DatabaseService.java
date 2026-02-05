package com.dvtsoftware.airline.booking.service;

import io.vertx.core.Future;
import io.vertx.core.Promise;
import io.vertx.core.Vertx;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.jdbcclient.JDBCConnectOptions;
import io.vertx.jdbcclient.JDBCPool;
import io.vertx.sqlclient.Pool;
import io.vertx.sqlclient.PoolOptions;
import io.vertx.sqlclient.Row;

import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import io.vertx.sqlclient.Tuple;

public class DatabaseService {
    private final Pool pool;
    private final Vertx vertx;

    public DatabaseService(Vertx vertx, JsonObject config) {
        this.vertx = vertx;
        JsonObject dbConfig = config.getJsonObject("database");
        
        if (dbConfig == null) {
            throw new RuntimeException("Database configuration not found. Config keys: " + config.fieldNames());
        }
        
        String dbUrl = dbConfig.getString("url");
        String dbUser = dbConfig.getString("user");
        
        System.out.println("Connecting to database: " + dbUrl);
        System.out.println("Database user: " + dbUser);
        
        JDBCConnectOptions connectOptions = new JDBCConnectOptions()
            .setJdbcUrl(dbUrl)
            .setUser(dbUser)
            .setPassword(dbConfig.getString("password", ""));

        PoolOptions poolOptions = new PoolOptions().setMaxSize(5);
        this.pool = JDBCPool.pool(vertx, connectOptions, poolOptions);
        
        System.out.println("Database pool created successfully");
    }

    public Future<Void> initializeDatabase() {
        System.out.println("Initializing database...");
        return testConnection()
            .compose(v -> {
                System.out.println("Database connection test successful");
                return loadAndExecuteScript("schema.sql");
            })
            .compose(v -> {
                System.out.println("Schema loaded successfully");
                return loadAndExecuteScript("data.sql");
            })
            .onSuccess(v -> System.out.println("Database initialized successfully"))
            .onFailure(err -> {
                System.err.println("Database initialization failed: " + err.getMessage());
                err.printStackTrace();
            });
    }
    
    public Future<Void> testConnection() {
        System.out.println("Testing database connection...");
        return pool.query("SELECT 1").execute()
            .map(v -> {
                System.out.println("Database connection test passed");
                return null;
            });
    }

    private Future<Void> loadAndExecuteScript(String scriptName) {
        Promise<Void> promise = Promise.promise();
        
        vertx.executeBlocking(() -> {
            try {
                InputStream is = getClass().getClassLoader().getResourceAsStream(scriptName);
                if (is == null) {
                    throw new RuntimeException("Script not found: " + scriptName);
                }
                return new String(is.readAllBytes(), StandardCharsets.UTF_8);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }, false)
        .onSuccess(sql -> {
            List<String> statements = parseSqlStatements(sql);
            System.out.println("Parsed " + statements.size() + " SQL statements from " + scriptName);
            executeStatementsSequentially(statements, 0, promise);
        })
        .onFailure(promise::fail);
        
        return promise.future();
    }

    private List<String> parseSqlStatements(String sql) {
        List<String> statements = new ArrayList<>();
        StringBuilder currentStatement = new StringBuilder();
        
        String[] lines = sql.split("\n");
        for (String line : lines) {
            String trimmedLine = line.trim();
            
            if (trimmedLine.isEmpty()) {
                continue;
            }
            
            if (trimmedLine.startsWith("--")) {
                continue;
            }
            
            int commentIndex = trimmedLine.indexOf("--");
            if (commentIndex >= 0) {
                trimmedLine = trimmedLine.substring(0, commentIndex).trim();
                if (trimmedLine.isEmpty()) {
                    continue;
                }
            }
            
            currentStatement.append(trimmedLine).append(" ");
            
            if (trimmedLine.endsWith(";")) {
                String statement = currentStatement.toString().trim();
                statement = statement.replaceAll(";\\s*$", "").trim();
                if (!statement.isEmpty()) {
                    statements.add(statement);
                }
                currentStatement.setLength(0);
            }
        }
        
        String statement = currentStatement.toString().trim();
        if (!statement.isEmpty()) {
            statements.add(statement);
        }
        
        return statements;
    }

    private void executeStatementsSequentially(List<String> statements, int index, Promise<Void> promise) {
        if (index >= statements.size()) {
            promise.complete();
            return;
        }

        String statement = statements.get(index).trim();
        if (statement.isEmpty()) {
            executeStatementsSequentially(statements, index + 1, promise);
            return;
        }

        String logStatement = statement.length() > 100 ? statement.substring(0, 100) + "..." : statement;
        System.out.println("Executing statement " + (index + 1) + "/" + statements.size() + ": " + logStatement);

        pool.query(statement).execute()
            .onSuccess(v -> {
                executeStatementsSequentially(statements, index + 1, promise);
            })
            .onFailure(err -> {
                System.err.println("Failed to execute statement " + (index + 1) + ": " + logStatement);
                System.err.println("Error: " + err.getMessage());
                promise.fail("Error executing statement at index " + index + ": " + err.getMessage());
            });
    }

    public Future<JsonArray> getAllAirlines() {
        System.out.println("Executing query: SELECT * FROM airlines ORDER BY id");
        return pool.query("SELECT * FROM airlines ORDER BY id")
            .execute()
            .map(rows -> {
                System.out.println("Query returned " + rows.size() + " rows");
                JsonArray airlines = new JsonArray();
                for (Row row : rows) {
                    airlines.add(rowToJsonObject(row));
                }
                return airlines;
            })
            .onFailure(err -> {
                System.err.println("Query failed: " + err.getMessage());
                err.printStackTrace();
            });
    }

    public Future<JsonObject> createAirline(JsonObject airline) {
        return pool.preparedQuery("INSERT INTO airlines (code, name, country) VALUES (?, ?, ?)")
            .execute(Tuple.of(
                airline.getString("code"),
                airline.getString("name"),
                airline.getString("country")))
            .compose(rows -> {
                return pool.preparedQuery("SELECT * FROM airlines WHERE code = ?")
                    .execute(Tuple.of(airline.getString("code")))
                    .map(resultRows -> {
                        if (resultRows.size() == 0) {
                            throw new RuntimeException("Failed to retrieve created airline");
                        }
                        return rowToJsonObject(resultRows.iterator().next());
                    });
            });
    }

    public Future<JsonObject> createFlight(JsonObject flight) {
        return pool.preparedQuery(
            "INSERT INTO flights (flight_number, airline_id, departure_airport, arrival_airport, " +
            "departure_time, arrival_time, available_seats, total_seats, price, status) " +
            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")
            .execute(Tuple.of(
                flight.getString("flightNumber"),
                flight.getLong("airlineId"),
                flight.getString("departureAirport"),
                flight.getString("arrivalAirport"),
                flight.getString("departureTime"),
                flight.getString("arrivalTime"),
                flight.getInteger("availableSeats", flight.getInteger("totalSeats")),
                flight.getInteger("totalSeats"),
                new BigDecimal(flight.getNumber("price").toString()),
                flight.getString("status", "SCHEDULED")))
            .compose(rows -> {
                return pool.preparedQuery("SELECT * FROM flights WHERE flight_number = ? AND departure_time = ?")
                    .execute(Tuple.of(flight.getString("flightNumber"), flight.getString("departureTime")))
                    .map(resultRows -> {
                        if (resultRows.size() == 0) {
                            throw new RuntimeException("Failed to retrieve created flight");
                        }
                        return rowToJsonObject(resultRows.iterator().next());
                    });
            });
    }

    public Future<JsonObject> getFlightById(Long id) {
        return pool.preparedQuery("SELECT * FROM flights WHERE id = ?")
            .execute(Tuple.of(id))
            .map(rows -> {
                if (rows.size() == 0) {
                    throw new RuntimeException("Flight not found");
                }
                return rowToJsonObject(rows.iterator().next());
            });
    }

    public Future<JsonArray> searchFlights(String from, String to) {
        return pool.preparedQuery(
            "SELECT * FROM flights WHERE departure_airport = ? AND arrival_airport = ? AND status = 'SCHEDULED'")
            .execute(Tuple.of(from, to))
            .map(rows -> {
                JsonArray flights = new JsonArray();
                for (Row row : rows) {
                    flights.add(rowToJsonObject(row));
                }
                return flights;
            });
    }

    public Future<JsonObject> createPassenger(JsonObject passenger) {
        return pool.preparedQuery(
            "INSERT INTO passengers (first_name, last_name, email, phone, passport_number, date_of_birth) " +
            "VALUES (?, ?, ?, ?, ?, ?)")
            .execute(Tuple.of(
                passenger.getString("firstName"),
                passenger.getString("lastName"),
                passenger.getString("email"),
                passenger.getString("phone"),
                passenger.getString("passportNumber"),
                passenger.getString("dateOfBirth")))
            .compose(rows -> {
                return pool.preparedQuery("SELECT * FROM passengers WHERE email = ?")
                    .execute(Tuple.of(passenger.getString("email")))
                    .map(resultRows -> {
                        if (resultRows.size() == 0) {
                            throw new RuntimeException("Failed to retrieve created passenger");
                        }
                        return rowToJsonObject(resultRows.iterator().next());
                    });
            });
    }

    public Future<JsonObject> createBooking(JsonObject booking) {
        return getFlightById(booking.getLong("flightId"))
            .compose(flight -> {
                Integer availableSeats = flight.getInteger("availableSeats");
                if (availableSeats == null || availableSeats <= 0) {
                    return Future.failedFuture("No available seats on this flight");
                }
                
                BigDecimal price = new BigDecimal(flight.getNumber("price").toString());
                String timestamp = String.valueOf(System.currentTimeMillis());
                String bookingRef = "BK" + timestamp.substring(Math.max(0, timestamp.length() - 8));
                
                return pool.preparedQuery(
                    "INSERT INTO bookings (booking_reference, passenger_id, flight_id, seat_number, status, total_amount) " +
                    "VALUES (?, ?, ?, ?, ?, ?)")
                    .execute(Tuple.of(
                        bookingRef,
                        booking.getLong("passengerId"),
                        booking.getLong("flightId"),
                        booking.getString("seatNumber"),
                        "CONFIRMED",
                        price))
                    .compose(rows -> {
                        return pool.preparedQuery("SELECT * FROM bookings WHERE booking_reference = ?")
                            .execute(Tuple.of(bookingRef))
                            .compose(resultRows -> {
                                if (resultRows.size() == 0) {
                                    return Future.failedFuture("Failed to retrieve created booking");
                                }
                                JsonObject bookingObj = rowToJsonObject(resultRows.iterator().next());
                                
                                return pool.preparedQuery("UPDATE flights SET available_seats = available_seats - 1 WHERE id = ?")
                                    .execute(Tuple.of(booking.getLong("flightId")))
                                    .map(v -> bookingObj);
                            });
                    });
            });
    }

    public Future<JsonObject> getBookingById(Long id) {
        return pool.preparedQuery("SELECT * FROM bookings WHERE id = ?")
            .execute(Tuple.of(id))
            .map(rows -> {
                if (rows.size() == 0) {
                    throw new RuntimeException("Booking not found");
                }
                return rowToJsonObject(rows.iterator().next());
            });
    }

    public Future<Void> cancelBooking(Long id) {
        return getBookingById(id)
            .compose(booking -> {
                Long flightId = booking.getLong("flightId");
                String status = booking.getString("status");
                
                if ("CANCELLED".equals(status)) {
                    return Future.failedFuture("Booking is already cancelled");
                }
                
                return pool.preparedQuery("UPDATE bookings SET status = 'CANCELLED' WHERE id = ?")
                    .execute(Tuple.of(id))
                    .compose(v -> pool.preparedQuery("UPDATE flights SET available_seats = available_seats + 1 WHERE id = ?")
                        .execute(Tuple.of(flightId))
                        .mapEmpty());
            });
    }

    public Future<JsonArray> getPassengerBookings(Long passengerId) {
        return pool.preparedQuery("SELECT * FROM bookings WHERE passenger_id = ? ORDER BY booking_date DESC")
            .execute(Tuple.of(passengerId))
            .map(rows -> {
                JsonArray bookings = new JsonArray();
                for (Row row : rows) {
                    bookings.add(rowToJsonObject(row));
                }
                return bookings;
            });
    }

    private JsonObject rowToJsonObject(Row row) {
        JsonObject json = new JsonObject();
        for (int i = 0; i < row.size(); i++) {
            String columnName = row.getColumnName(i);
            Object value = row.getValue(i);
            
            String normalizedColumnName = columnName.toLowerCase();
            
            if (value != null) {
                if (value instanceof java.time.LocalDateTime) {
                    value = value.toString();
                } else if (value instanceof java.time.LocalDate) {
                    value = value.toString();
                }
            }
            
            json.put(convertSnakeCaseToCamelCase(normalizedColumnName), value);
        }
        return json;
    }

    private String convertSnakeCaseToCamelCase(String snakeCase) {
        if (snakeCase == null || snakeCase.isEmpty()) {
            return snakeCase;
        }
        String[] parts = snakeCase.split("_");
        StringBuilder camelCase = new StringBuilder(parts[0].toLowerCase());
        for (int i = 1; i < parts.length; i++) {
            if (parts[i].length() > 0) {
                camelCase.append(parts[i].substring(0, 1).toUpperCase())
                         .append(parts[i].substring(1).toLowerCase());
            }
        }
        return camelCase.toString();
    }

    public void close() {
        pool.close();
    }

    public io.vertx.sqlclient.Pool getPool() {
        return pool;
    }
}

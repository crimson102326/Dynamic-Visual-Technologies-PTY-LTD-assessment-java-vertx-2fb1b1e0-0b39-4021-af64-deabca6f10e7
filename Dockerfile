# Dockerfile for Airline Booking System
# Multi-stage build for optimized container size

# Stage 1: Build the application
FROM maven:3.9-eclipse-temurin-21 AS build

WORKDIR /app

# Copy pom.xml and download dependencies (layer caching optimization)
COPY pom.xml .
RUN mvn dependency:go-offline -B

# Copy source code and build the application
COPY src ./src
RUN mvn clean package -DskipTests

# Stage 2: Runtime image
FROM eclipse-temurin:21-jre-alpine

# Set working directory
WORKDIR /app

# Install wget for health check
RUN apk add --no-cache wget

# Create a non-root user for security
RUN addgroup -S vertx && adduser -S vertx -G vertx

# Copy the fat JAR from build stage
COPY --from=build /app/target/airline-booking-assessment-1.0.0-SNAPSHOT.jar app.jar

# Change ownership to non-root user
RUN chown vertx:vertx app.jar

# Switch to non-root user
USER vertx

# Expose port
EXPOSE 8080

# Health check
HEALTHCHECK --interval=30s --timeout=3s --start-period=40s --retries=3 \
  CMD wget --no-verbose --tries=1 --spider http://localhost:8080/health || exit 1

# Run the application
ENTRYPOINT ["java", "-jar", "app.jar"]
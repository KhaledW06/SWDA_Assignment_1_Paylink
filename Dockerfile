# Stage 1: build the JAR inside Docker, so a clean clone needs only Docker.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /build
COPY src/paylink-api/ ./
RUN chmod +x mvnw && ./mvnw -B -q package -DskipTests

# Stage 2: small runtime image.
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/target/paylink-api-*.jar app.jar
# Flyway applies these at startup (FLYWAY_LOCATIONS=filesystem:/app/migrations)
COPY migrations /app/migrations
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

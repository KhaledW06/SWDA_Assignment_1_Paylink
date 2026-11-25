FROM eclipse-temurin:21-jdk AS build
WORKDIR /app/src/paylink-api

COPY src/paylink-api/.mvn .mvn
COPY src/paylink-api/mvnw src/paylink-api/pom.xml ./
RUN ./mvnw dependency:go-offline -B

COPY src/paylink-api/src ./src
RUN ./mvnw package -DskipTests -B

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/src/paylink-api/target/*.jar app.jar

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
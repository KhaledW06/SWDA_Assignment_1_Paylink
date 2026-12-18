# Single-file Java program: the JDK compiles and runs it directly.
FROM eclipse-temurin:21-jdk
WORKDIR /app
COPY MockBillers.java .
EXPOSE 9000
ENTRYPOINT ["java", "MockBillers.java"]

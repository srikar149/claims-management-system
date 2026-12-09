# ---- build stage
FROM maven:3.10.0-eclipse-temurin-27 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q package -DskipTests

# ---- runtime stage
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 1001 appuser && mkdir -p /app/logs /app/data/documents && chown -R appuser /app/logs /app/data
COPY --from=build /app/target/claims-management-system-2.1.0.jar app.jar
USER appuser
EXPOSE 8080
ENV LOG_DIR=/app/logs
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

# --- build stage: compile with Maven (the runtime image has no JDK or Maven) ---
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -q dependency:go-offline          # cached unless pom.xml changes
COPY src ./src
RUN mvn -q package -DskipTests

# --- runtime stage: small JRE-only image ---
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /src/target/activities-api.jar app.jar
RUN useradd --create-home --uid 10001 appuser
USER appuser
EXPOSE 8080
# Respect container memory limits (important in Kubernetes).
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]

# syntax=docker/dockerfile:1
# Stage 1: build the jar. Only the poms and the sources are copied, never the whole folder.
# Tests run in CI against PostgreSQL 16, not here.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml ./
COPY onboarding-domain/pom.xml onboarding-domain/
COPY onboarding-app/pom.xml onboarding-app/
COPY onboarding-domain/src onboarding-domain/src
COPY onboarding-app/src onboarding-app/src
RUN --mount=type=cache,target=/root/.m2 mvn -q -B -ntp -DskipTests package

# Stage 2: a JRE and one jar. User "app", no secret, no source code.
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --no-create-home app
COPY --from=build /src/onboarding-app/target/onboarding-app-*.jar app.jar
USER app
# The host sets PORT (server.port: ${PORT:8080}). 8080 is only the default on a laptop.
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

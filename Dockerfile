# syntax=docker/dockerfile:1
# Stage 1: build the jar with the Maven Wrapper. Tests run in CI against PostgreSQL, not here.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN --mount=type=cache,target=/root/.m2 ./mvnw -q -B dependency:go-offline
COPY src src
RUN --mount=type=cache,target=/root/.m2 ./mvnw -q -B -DskipTests package

# Stage 2: only the JRE and the jar. Runs as a non-root user.
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --no-create-home onboarding
COPY --from=build /src/target/onboarding-*.jar app.jar
USER onboarding
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

# syntax=docker/dockerfile:1
FROM maven:3.9-eclipse-temurin-21 AS construction
WORKDIR /app
COPY pom.xml .
COPY src/main src/main
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre
RUN useradd --system --create-home erp
WORKDIR /app
COPY --from=construction /app/target/erp-*.jar app.jar
USER erp
EXPOSE 8087
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70", "-Duser.timezone=Africa/Douala", "-jar", "app.jar"]

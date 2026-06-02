# ── Build stage ──
FROM eclipse-temurin:17-jdk-alpine AS build
WORKDIR /app

COPY pom.xml .
COPY src ./src

# Download dependencies first (layer caching)
RUN apk add --no-cache maven && mvn dependency:go-offline -q

# Build fat JAR
RUN mvn package -DskipTests -q

# ── Run stage ──
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

COPY --from=build /app/target/chatnow-4.0.0.jar app.jar

EXPOSE 8080
ENV PORT=8080

ENTRYPOINT ["java", "-jar", "app.jar"]
